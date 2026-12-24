// BuzzAI sunucusu: Stability anahtarını saklar, günlük krediyi takip eder, tasarım kütüphanesini sunar.
import { adminPage } from "./admin-page.js";
import { adminRoute, designForGeneration, getImage, listDesigns, recordUse } from "./designs.js";
import { ApiError, countUp, ipKey, json, readForm, sha256, today, toHex } from "./http.js";

const MAX_IMAGE_BYTES = 10 * 1024 * 1024;
const MAX_PROMPT_LENGTH = 1000;

export default {
  async fetch(request, env) {
    try {
      return await route(request, env);
    } catch (e) {
      if (e instanceof ApiError) return json({ error: e.code }, e.status);
      console.error(e);
      return json({ error: "server_error" }, 500);
    }
  },
};

async function route(request, env) {
  const { pathname } = new URL(request.url);
  const endpoint = `${request.method} ${pathname}`;

  if (endpoint === "POST /v1/register") return register(request, env);
  if (endpoint === "GET /v1/credits") {
    const user = await authenticate(request, env);
    return json(creditsOf(user, env));
  }
  if (endpoint === "GET /v1/designs") return listDesigns(await authenticate(request, env), env);
  if (endpoint === "GET /admin") return adminPage();
  if (pathname.startsWith("/v1/admin/")) return adminRoute(request, env, endpoint);

  const image = endpoint.match(/^GET \/v1\/images\/([0-9a-f-]{36})$/);
  if (image) return getImage(env, image[1]);

  if (endpoint === "POST /v1/generations") return createGeneration(request, env);

  const job = endpoint.match(/^GET \/v1\/generations\/([0-9a-f-]{36})$/);
  if (job) return getGeneration(request, env, job[1]);

  throw new ApiError(404, "not_found");
}

// --- Kayıt ve kimlik ---

/** Aynı cihaz yeniden kaydolursa hesabı ve harcanmış kredisi korunur, yeni anahtar verilir. */
async function register(request, env) {
  const { device } = await request.json().catch(() => ({}));
  if (typeof device !== "string" || !/^[0-9a-f]{64}$/.test(device)) throw new ApiError(400, "bad_request");

  const deviceHash = await sha256(device);
  const token = toHex(crypto.getRandomValues(new Uint8Array(32)));
  const tokenHash = await sha256(token);

  let user = await env.DB.prepare("UPDATE users SET token_hash = ? WHERE device_hash = ? RETURNING *")
    .bind(tokenHash, deviceHash).first();

  if (!user) {
    const allowed = await countUp(env, await ipKey(request, env, "ip"), env.NEW_DEVICES_PER_IP);
    if (!allowed) throw new ApiError(429, "too_many_devices");
    await env.DB.prepare("DELETE FROM counters WHERE day < ?").bind(today()).run();

    user = await env.DB.prepare(
      `INSERT INTO users (id, device_hash, token_hash) VALUES (?, ?, ?)
       ON CONFLICT (device_hash) DO UPDATE SET token_hash = excluded.token_hash RETURNING *`
    ).bind(crypto.randomUUID(), deviceHash, tokenHash).first();
  }
  return json({ token, ...creditsOf(user, env) });
}

async function authenticate(request, env) {
  const token = request.headers.get("Authorization")?.match(/^Bearer ([0-9a-f]{64})$/)?.[1];
  const user = token && await env.DB.prepare("SELECT * FROM users WHERE token_hash = ?").bind(await sha256(token)).first();
  if (!user) throw new ApiError(401, "unauthorized");
  return user;
}

// --- Kredi ---

function creditsOf(user, env) {
  const limit = Number(env.DAILY_CREDITS);
  const used = user.day === today() ? user.used : 0;
  return { remaining: Math.max(0, limit - used), limit };
}

/** Krediyi üretimden önce, tek sorguda düşer; aynı anda gelen istekler sınırı aşamaz. */
async function spendCredit(user, env, day) {
  const updated = await env.DB.prepare(
    `UPDATE users SET used = CASE WHEN day = ?1 THEN used + 1 ELSE 1 END, day = ?1
     WHERE id = ?2 AND (day <> ?1 OR used < ?3) RETURNING *`
  ).bind(day, user.id, Number(env.DAILY_CREDITS)).first();
  if (!updated) throw new ApiError(402, "no_credits");

  if (!await countUp(env, "global", env.GLOBAL_DAILY_LIMIT, day)) {
    await refundUser(env, user.id, day);
    throw new ApiError(503, "daily_limit");
  }
  return creditsOf(updated, env);
}

const refundUser = (env, userId, day) =>
  env.DB.prepare("UPDATE users SET used = used - 1 WHERE id = ? AND day = ? AND used > 0").bind(userId, day).run();

async function refund(env, userId, day) {
  await refundUser(env, userId, day);
  await env.DB.prepare("UPDATE counters SET count = count - 1 WHERE key = 'global' AND day = ? AND count > 0").bind(day).run();
}

// --- Üretim ---

async function createGeneration(request, env) {
  const user = await authenticate(request, env);
  if (Number(request.headers.get("Content-Length") ?? 0) > MAX_IMAGE_BYTES) throw new ApiError(413, "image_too_large");
  const input = readInput(await readForm(request));
  const design = input.designId ? await designForGeneration(user, env, input.designId)
    // Uygulamanın içindeki hazır tasarımlar referans görselini kendisi gönderir
    : input.reference ? { id: null, prompt: "", image: input.reference } : null;

  const day = today();
  const credits = await spendCredit(user, env, day);
  try {
    return input.mode === "restyle"
      ? await restyle(env, input, credits)
      : await replaceBackground(env, input, design, credits, user, day);
  } catch (e) {
    await refund(env, user.id, day);
    throw e;
  }
}

function readInput(form) {
  const image = form.get("image");
  const mode = form.get("mode");
  const prompt = form.get("prompt");
  const designId = form.get("design_id");
  const reference = form.get("reference");
  const changeLevel = Number(form.get("change_level") ?? NaN);

  const valid = image instanceof File && image.size > 0
    && (mode === "background" || mode === "restyle")
    && typeof prompt === "string" && prompt.length <= MAX_PROMPT_LENGTH
    // Referans tasarımla üretimde açıklama isteğe bağlıdır
    && (reference === null || (reference instanceof File && reference.size > 0 && mode === "background" && !designId))
    && (designId ? mode === "background" : prompt.trim() !== "")
    && changeLevel >= 0 && changeLevel <= 100;
  if (!valid) throw new ApiError(400, "bad_request");
  if (image.size + (reference?.size ?? 0) > MAX_IMAGE_BYTES) throw new ApiError(413, "image_too_large");
  return { image, mode, prompt: prompt.trim(), designId, reference, change: changeLevel / 100 };
}

/** Fotoğrafı baştan çizer; görsel aynı cevapta döner. */
async function restyle(env, input, credits) {
  const response = await stability(env, "/v2beta/stable-image/generate/sd3", "image/*", {
    image: input.image,
    prompt: input.prompt,
    mode: "image-to-image",
    strength: (0.3 + 0.5 * input.change).toFixed(2),
    output_format: "png",
  });
  if (!response.ok) throw await upstreamError(response);
  return imageResponse(response, credits);
}

/** Ürünü korur, arka planı ve ışığı (varsa referans tasarıma göre) değiştirir; sonuç sonradan sorulur. */
async function replaceBackground(env, input, design, credits, user, day) {
  const prompt = [input.prompt, design?.prompt].filter(Boolean).join(". ");
  const response = await stability(env, "/v2beta/stable-image/edit/replace-background-and-relight", "application/json", {
    subject_image: input.image,
    ...(prompt && { background_prompt: prompt }),
    ...(design && { background_reference: design.image }),
    preserve_original_subject: (1 - 0.5 * input.change).toFixed(2),
    output_format: "png",
  });
  if (!response.ok) throw await upstreamError(response);

  const upstreamId = (await response.json()).id;
  if (!upstreamId) throw new ApiError(502, "upstream_error");
  const id = crypto.randomUUID();
  await env.DB.prepare("INSERT INTO jobs (id, user_id, upstream_id, day, design_id) VALUES (?, ?, ?, ?, ?)")
    .bind(id, user.id, upstreamId, day, design?.id ?? null).run();
  return json({ id, ...credits }, 202);
}

async function getGeneration(request, env, id) {
  const user = await authenticate(request, env);
  const job = await env.DB.prepare("SELECT * FROM jobs WHERE id = ? AND user_id = ?").bind(id, user.id).first();
  if (!job) throw new ApiError(404, "not_found");
  if (job.state === "failed") throw new ApiError(502, "upstream_error");

  const response = await stability(env, `/v2beta/results/${encodeURIComponent(job.upstream_id)}`, "image/*");
  // Geçici sorunlarda iş hâlâ sürüyor sayılır; uygulama tekrar sorar
  if (response.status === 202 || response.status === 429 || response.status >= 500) {
    return json({ id, ...creditsOf(user, env) }, 202);
  }
  if (response.ok) {
    await recordUse(env, job.design_id, user.id);
    return imageResponse(response, creditsOf(user, env));
  }

  // Kesin başarısızlık: krediyi yalnızca bir kez geri ver
  const error = await upstreamError(response);
  const failed = await env.DB.prepare("UPDATE jobs SET state = 'failed' WHERE id = ? AND state = 'pending' RETURNING id").bind(id).first();
  if (failed) await refund(env, user.id, job.day);
  throw error;
}

function stability(env, path, accept, fields) {
  const headers = { Authorization: `Bearer ${env.STABILITY_API_KEY}`, Accept: accept };
  if (!fields) return fetch(env.STABILITY_URL + path, { headers });

  const body = new FormData();
  for (const [name, value] of Object.entries(fields)) body.append(name, value);
  return fetch(env.STABILITY_URL + path, { method: "POST", headers, body });
}

/** Stability'nin ayrıntısı kullanıcıya gösterilmez, sunucu günlüğüne yazılır. */
async function upstreamError(response) {
  const body = (await response.text()).slice(0, 500);
  console.error("Stability", response.status, body);
  if (response.status === 403 && body.includes("moderation")) return new ApiError(403, "moderation");
  if (response.status === 429) return new ApiError(503, "busy");
  return new ApiError(502, "upstream_error");
}

const imageResponse = (upstream, credits) => new Response(upstream.body, {
  headers: {
    "Content-Type": "image/png",
    "Cache-Control": "no-store",
    "X-Credits-Remaining": String(credits.remaining),
  },
});
