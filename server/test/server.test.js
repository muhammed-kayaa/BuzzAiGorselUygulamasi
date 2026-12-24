import { after, before, beforeEach, test } from "node:test";
import assert from "node:assert/strict";
import { Response } from "miniflare";
import { startWorker } from "./worker.js";

const KEY = "sk-secret-test";
const PASSWORD = "çok gizli parola";
const JPEG = new Uint8Array([0xff, 0xd8, 0xff, 9, 9]);
const PNG = new Uint8Array([0x89, 0x50, 0x4e, 0x47, 1, 2, 3]);
let mf, calls, reply;

before(async () => {
  mf = await startWorker({
    bindings: {
      DAILY_CREDITS: "3", GLOBAL_DAILY_LIMIT: "5", NEW_DEVICES_PER_IP: "4",
      STABILITY_URL: "https://stability.test", STABILITY_API_KEY: KEY, ADMIN_PASSWORD: PASSWORD,
    },
    outboundService: async (request) => {
      const call = { path: new URL(request.url).pathname, auth: request.headers.get("Authorization") };
      if (request.method === "POST") call.form = await request.formData();
      calls.push(call);
      return reply(call);
    },
  });
});
after(() => mf.dispose());

beforeEach(async () => {
  calls = [];
  reply = () => new Response(PNG);
  const db = await mf.getD1Database("DB");
  for (const table of ["jobs", "users", "counters", "designs", "design_uses"]) await db.prepare(`DELETE FROM ${table}`).run();
});

async function call(path, token, { method = "GET", body, password } = {}) {
  // Node'un FormData'sı Miniflare'ınkinden farklıdır; önce standart biçimde kodlanır
  const encoded = body && new globalThis.Response(body);
  const headers = { ...(encoded && { "Content-Type": encoded.headers.get("Content-Type") }) };
  if (password) headers["X-Admin-Password"] = encodeURIComponent(password);
  if (token) headers.Authorization = `Bearer ${token}`;
  return mf.dispatchFetch(`https://buzz.test${path}`, { method, headers, body: encoded && await encoded.arrayBuffer() });
}
const register = (n = 1) =>
  call("/v1/register", null, { method: "POST", body: JSON.stringify({ device: String(n).padStart(64, "0") }) });
const tokenOf = async (n) => (await (await register(n)).json()).token;
const remaining = async (token) => (await (await call("/v1/credits", token)).json()).remaining;

function generate(token, overrides = {}) {
  const body = new FormData();
  const fields = { mode: "restyle", prompt: "anime", change_level: "30", ...overrides };
  for (const [k, v] of Object.entries(fields)) body.append(k, v);
  if (!("image" in overrides)) body.append("image", new Blob([PNG]), "image.jpg");
  return call("/v1/generations", token, { method: "POST", body });
}

test("restyle: anahtarı ekler, görseli döner, krediyi düşer", async () => {
  const token = await tokenOf(1);
  const res = await generate(token);
  assert.equal(res.status, 200);
  assert.deepEqual(new Uint8Array(await res.arrayBuffer()), PNG);
  assert.equal(res.headers.get("X-Credits-Remaining"), "2");
  assert.equal(calls[0].path, "/v2beta/stable-image/generate/sd3");
  assert.equal(calls[0].auth, `Bearer ${KEY}`);
  assert.equal(calls[0].form.get("strength"), "0.45");
});

test("background: iş açar, bekletir, sonucu verir", async () => {
  const token = await tokenOf(1);
  reply = () => Response.json({ id: "up1" });
  const res = await generate(token, { mode: "background" });
  assert.equal(res.status, 202);
  const { id } = await res.json();
  assert.equal(calls[0].form.get("preserve_original_subject"), "0.85");

  for (const status of [202, 500, 429]) {
    reply = () => new Response("{}", { status });
    assert.equal((await call(`/v1/generations/${id}`, token)).status, 202);
  }
  reply = () => new Response(PNG);
  assert.equal((await call(`/v1/generations/${id}`, token)).status, 200);
  assert.equal(calls.at(-1).path, "/v2beta/results/up1");
  assert.equal(await remaining(token), 2);

  assert.equal((await call(`/v1/generations/${id}`, await tokenOf(2))).status, 404, "başkasının işi görünmez");
});

test("background: kesin hatada kredi yalnızca bir kez geri verilir", async () => {
  const token = await tokenOf(1);
  await generate(token);
  reply = () => Response.json({ id: "up1" });
  const { id } = await (await generate(token, { mode: "background" })).json();
  assert.equal(await remaining(token), 1);
  reply = () => new Response('{"name":"content_moderation"}', { status: 403 });
  const res = await call(`/v1/generations/${id}`, token);
  assert.equal(res.status, 403);
  assert.equal((await res.json()).error, "moderation");
  await call(`/v1/generations/${id}`, token);
  assert.equal(await remaining(token), 2);
});

test("Stability hatasında kredi iade edilir, ayrıntı sızmaz", async () => {
  const token = await tokenOf(1);
  reply = () => new Response("invalid key sk-xyz", { status: 401 });
  const res = await generate(token);
  assert.equal(res.status, 502);
  assert.deepEqual(await res.json(), { error: "upstream_error" });
  assert.equal(await remaining(token), 3);
});

test("aynı anda gelen istekler kredi sınırını aşamaz", async () => {
  const token = await tokenOf(1);
  const statuses = (await Promise.all(Array.from({ length: 8 }, () => generate(token)))).map((r) => r.status).sort();
  assert.deepEqual(statuses, [200, 200, 200, 402, 402, 402, 402, 402]);
  assert.equal(calls.length, 3);
});

test("yeniden kayıt krediyi yenilemez, eski anahtar geçersiz olur", async () => {
  const old = await tokenOf(1);
  await generate(old);
  const fresh = await tokenOf(1);
  assert.equal(await remaining(fresh), 2);
  assert.equal((await call("/v1/credits", old)).status, 401);
});

test("kredi ertesi gün yenilenir", async () => {
  const token = await tokenOf(1);
  await generate(token);
  await (await mf.getD1Database("DB")).prepare("UPDATE users SET day = '2020-01-01', used = 3").run();
  assert.equal(await remaining(token), 3);
  assert.equal((await generate(token)).status, 200);
  assert.equal(await remaining(token), 2);
});

test("günlük toplam sınır faturayı korur", async () => {
  const [a, b] = [await tokenOf(1), await tokenOf(2)];
  for (const t of [a, a, a, b, b]) assert.equal((await generate(t)).status, 200);
  const res = await generate(b);
  assert.equal(res.status, 503);
  assert.equal((await res.json()).error, "daily_limit");
  assert.equal(await remaining(b), 1);
  assert.equal(calls.length, 5);
});

test("bir adresten sınırsız yeni cihaz açılamaz", async () => {
  for (let i = 1; i <= 4; i++) assert.equal((await register(i)).status, 200);
  assert.equal((await register(5)).status, 429);
  assert.equal((await register(1)).status, 200, "kayıtlı cihaz engellenmez");
});

test("geçersiz istekler Stability'ye ulaşmaz", async () => {
  const token = await tokenOf(1);
  assert.equal((await generate(null)).status, 401);
  for (const bad of [{ mode: "x" }, { prompt: " " }, { prompt: "a".repeat(1001) }, { change_level: "101" }, { change_level: "abc" }, { image: "text" }]) {
    assert.equal((await generate(token, bad)).status, 400, JSON.stringify(bad).slice(0, 40));
  }
  assert.equal((await call("/v1/generations", token, { method: "POST", body: "x" })).status, 400);
  assert.equal((await call("/v1/register", null, { method: "POST", body: '{"device":"kisa"}' })).status, 400);
  assert.equal((await call("/yok")).status, 404);
  assert.equal(calls.length, 0);
  assert.equal(await remaining(token), 3);
});

function addDesign(overrides = {}, password = PASSWORD) {
  const body = new FormData();
  const fields = { title: "Çilekli Yaz", sector: "Kafe", prompt: "pink flowers", max_businesses: "", published: "true", ...overrides };
  for (const [k, v] of Object.entries(fields)) body.append(k, v);
  if (!("image" in overrides)) body.append("image", new Blob([JPEG]), "a.jpg");
  return call("/v1/admin/designs", null, { method: "POST", body, password });
}
const designs = async (token) => (await (await call("/v1/designs", token)).json()).designs;

test("panelden eklenen tasarım uygulamada görünür ve üretimde referans olur", async () => {
  const token = await tokenOf(1);
  const { id } = await (await addDesign({ background: new Blob([new Uint8Array([0xff, 0xd8, 0xff, 7])]) })).json();
  const [design] = await designs(token);
  assert.deepEqual({ ...design, image: "" }, { id, title: "Çilekli Yaz", sector: "Kafe", image: "", available: true,
    text: { position: "bottom", align: "left", font: "strong", tone: "light" } });
  const image = await call(design.image);
  assert.equal(image.headers.get("Content-Type"), "image/jpeg");
  assert.deepEqual(new Uint8Array(await image.arrayBuffer()), JPEG);

  reply = () => Response.json({ id: "up1" });
  const res = await generate(token, { mode: "background", design_id: id, prompt: "" });
  assert.equal(res.status, 202);
  assert.equal(calls[0].form.get("background_prompt"), "pink flowers");
  const sent = new Uint8Array(await calls[0].form.get("background_reference").arrayBuffer());
  assert.deepEqual(sent, new Uint8Array([0xff, 0xd8, 0xff, 7]), "ürünsüz arka plan gönderilir");
});

test("açıklamasız tasarımda boş açıklama gönderilmez", async () => {
  const token = await tokenOf(1);
  const { id } = await (await addDesign({ prompt: "" })).json();
  reply = () => Response.json({ id: "up1" });
  assert.equal((await generate(token, { mode: "background", design_id: id, prompt: "" })).status, 202);
  assert.equal(calls[0].form.has("background_prompt"), false);
  assert.equal(calls[0].form.has("background_reference"), true);
});

test("kontenjan başarılı üretimle dolar; kullanan işletme devam edebilir", async () => {
  const [a, b] = [await tokenOf(1), await tokenOf(2)];
  const { id } = await (await addDesign({ max_businesses: "1" })).json();
  const useIt = async (token) => {
    reply = () => Response.json({ id: "up1" });
    const res = await generate(token, { mode: "background", design_id: id });
    if (res.status !== 202) return res;
    reply = () => new Response(PNG);
    return call(`/v1/generations/${(await res.json()).id}`, token);
  };
  assert.equal((await designs(b))[0].available, true);
  assert.equal((await useIt(a)).status, 200);
  assert.equal((await designs(a))[0].available, true);
  assert.equal((await designs(b))[0].available, false);
  const refused = await useIt(b);
  assert.equal(refused.status, 409);
  assert.equal((await refused.json()).error, "design_full");
  assert.equal(await remaining(b), 3, "kredi harcanmaz");
  assert.equal((await useIt(a)).status, 200);
});

test("gizlenen ve silinen tasarım kullanılamaz", async () => {
  const token = await tokenOf(1);
  const { id } = await (await addDesign()).json();
  const { image } = (await designs(token))[0];
  const change = (method, body) => call(`/v1/admin/designs/${id}`, null, { method, body: body && JSON.stringify(body), password: PASSWORD });
  assert.equal((await change("PATCH", { published: false })).status, 200);
  assert.deepEqual(await designs(token), []);
  assert.equal((await generate(token, { mode: "background", design_id: id })).status, 404);
  assert.equal((await change("PATCH", { published: true, title: "Yeni" })).status, 200);
  assert.equal((await designs(token))[0].title, "Yeni");
  assert.equal((await change("DELETE")).status, 200);
  assert.deepEqual(await designs(token), []);
  assert.equal((await call(image)).status, 404);
});

test("panel parola ister ve deneme sayısını sınırlar", async () => {
  assert.equal((await addDesign({}, undefined)).status, 201);
  assert.equal((await call("/v1/admin/designs")).status, 401);
  assert.equal((await call("/v1/admin/designs", await tokenOf(1))).status, 401, "uygulama kullanıcısı yönetemez");
  for (let i = 0; i < 18; i++) assert.equal((await addDesign({}, "yanlis")).status, 401);
  assert.equal((await addDesign({}, "yanlis")).status, 429);
});

test("panel hatalı bilgiyi kabul etmez", async () => {
  for (const bad of [{ title: " " }, { sector: "" }, { max_businesses: "0" }, { max_businesses: "x" }, { title: "a".repeat(61) },
    { image: "metin" }, { image: new Blob([PNG]) }]) {
    assert.equal((await addDesign(bad)).status, 400, JSON.stringify(bad).slice(0, 40));
  }
});

test("tasarımın yazı stili panelden seçilir ve uygulamaya gider", async () => {
  const token = await tokenOf(1);
  const { id } = await (await addDesign({ text_position: "top", text_align: "center", text_font: "elegant", text_tone: "dark" })).json();
  assert.deepEqual((await designs(token))[0].text, { position: "top", align: "center", font: "elegant", tone: "dark" });
  const change = (body) => call(`/v1/admin/designs/${id}`, null, { method: "PATCH", body: JSON.stringify(body), password: PASSWORD });
  assert.equal((await change({ text_font: "strong" })).status, 200);
  assert.equal((await designs(token))[0].text.font, "strong");
  assert.equal((await change({ text_font: "comic" })).status, 400);
});
