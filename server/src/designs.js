// Referans tasarım kütüphanesi: uygulamaya liste, ajansa yönetim
import { ApiError, countUp, ipKey, json, readForm, sha256, today } from "./http.js";

const MAX_DESIGN_IMAGE_BYTES = 3 * 1024 * 1024;
const MAX_FAILED_LOGINS = 20;

/** Yazı stilinin seçenekleri; ilki varsayılandır. */
const TEXT_STYLE = {
  text_position: ["bottom", "top"],
  text_align: ["left", "center"],
  text_font: ["strong", "modern", "elegant"],
  text_tone: ["light", "dark"],
};

// --- Uygulama ---

export async function listDesigns(user, env) {
  const { results } = await env.DB.prepare(
    `SELECT d.id, d.title, d.sector, d.image_id, d.text_position, d.text_align, d.text_font, d.text_tone,
       d.max_businesses IS NULL
         OR (SELECT COUNT(*) FROM design_uses WHERE design_id = d.id) < d.max_businesses
         OR EXISTS (SELECT 1 FROM design_uses WHERE design_id = d.id AND user_id = ?) AS available
     FROM designs d WHERE d.published = 1 ORDER BY d.created_at DESC, d.rowid DESC`
  ).bind(user.id).all();
  return json({
    designs: results.map((d) => ({
      id: d.id, title: d.title, sector: d.sector, image: `/v1/images/${d.image_id}`, available: d.available === 1,
      text: { position: d.text_position, align: d.text_align, font: d.text_font, tone: d.text_tone },
    })),
  });
}

export async function getImage(env, id) {
  const image = await env.IMAGES.get(id, "stream");
  if (!image) throw new ApiError(404, "not_found");
  // Her yüklemede yeni kimlik verilir, bu yüzden görsel süresiz önbelleğe alınabilir
  return new Response(image, {
    headers: {
      "Content-Type": "image/jpeg",
      "Cache-Control": "public, max-age=31536000, immutable",
      "X-Content-Type-Options": "nosniff",
    },
  });
}

/** Üretimde kullanılacak tasarımı ve arka plan görselini getirir. */
export async function designForGeneration(user, env, id) {
  const design = await env.DB.prepare("SELECT * FROM designs WHERE id = ? AND published = 1").bind(id).first();
  if (!design) throw new ApiError(404, "design_not_found");

  if (design.max_businesses !== null) {
    const { others, mine } = await env.DB.prepare(
      "SELECT COUNT(*) AS others, COALESCE(SUM(user_id = ?2), 0) AS mine FROM design_uses WHERE design_id = ?1"
    ).bind(id, user.id).first();
    if (!mine && others >= design.max_businesses) throw new ApiError(409, "design_full");
  }

  const image = await env.IMAGES.get(design.background_id ?? design.image_id, "arrayBuffer");
  if (!image) throw new ApiError(404, "design_not_found");
  return { id: design.id, prompt: design.prompt, image: new File([image], "reference.jpg", { type: "image/jpeg" }) };
}

/** Yalnızca başarılı üretim kontenjandan yer tutar. */
export async function recordUse(env, designId, userId) {
  if (!designId) return;
  await env.DB.prepare("INSERT OR IGNORE INTO design_uses (design_id, user_id) VALUES (?, ?)").bind(designId, userId).run();
}

// --- Yönetim ---

export async function adminRoute(request, env, endpoint) {
  await requireAdmin(request, env);
  if (endpoint === "GET /v1/admin/designs") return adminList(env);
  if (endpoint === "POST /v1/admin/designs") return createDesign(request, env);

  const match = endpoint.match(/^(PATCH|DELETE) \/v1\/admin\/designs\/([0-9a-f-]{36})$/);
  if (match?.[1] === "PATCH") return updateDesign(request, env, match[2]);
  if (match?.[1] === "DELETE") return deleteDesign(env, match[2]);
  throw new ApiError(404, "not_found");
}

async function requireAdmin(request, env) {
  if ((env.ADMIN_PASSWORD ?? "").length < 12) throw new ApiError(503, "admin_not_configured");

  const key = await ipKey(request, env, "admin");
  const failed = await env.DB.prepare("SELECT count FROM counters WHERE key = ? AND day = ?").bind(key, today()).first("count");
  if (failed >= MAX_FAILED_LOGINS) throw new ApiError(429, "too_many_attempts");

  const given = decodeURIComponent(request.headers.get("X-Admin-Password") ?? "");
  // Özetler karşılaştırılır; süre farkından parola tahmin edilemez
  if (await sha256(given) !== await sha256(env.ADMIN_PASSWORD)) {
    await countUp(env, key, MAX_FAILED_LOGINS);
    throw new ApiError(401, "wrong_password");
  }
}

async function adminList(env) {
  const { results } = await env.DB.prepare(
    `SELECT d.*, (SELECT COUNT(*) FROM design_uses WHERE design_id = d.id) AS businesses
     FROM designs d ORDER BY d.created_at DESC, d.rowid DESC`
  ).all();
  return json({
    designs: results.map((d) => ({
      id: d.id, title: d.title, sector: d.sector, prompt: d.prompt, image: `/v1/images/${d.image_id}`,
      has_background: d.background_id !== null, max_businesses: d.max_businesses,
      published: d.published === 1, businesses: d.businesses,
    })),
  });
}

async function createDesign(request, env) {
  const form = await readForm(request);
  const fields = readFields({
    ...Object.fromEntries(["title", "sector", "prompt", "max_businesses", "published"].map((k) => [k, form.get(k) ?? ""])),
    ...Object.fromEntries(Object.entries(TEXT_STYLE).map(([k, options]) => [k, form.get(k) ?? options[0]])),
  });
  if (!fields.title || !fields.sector) throw new ApiError(400, "bad_request");

  const background = form.get("background");
  const imageId = await saveImage(env, form.get("image"));
  const backgroundId = background instanceof File && background.size > 0 ? await saveImage(env, background) : null;

  const id = crypto.randomUUID();
  await env.DB.prepare(
    `INSERT INTO designs (id, title, sector, prompt, image_id, background_id, max_businesses, published, ${Object.keys(TEXT_STYLE).join(", ")})
     VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)`
  ).bind(id, fields.title, fields.sector, fields.prompt, imageId, backgroundId, fields.max_businesses, fields.published,
    ...Object.keys(TEXT_STYLE).map((k) => fields[k])).run();
  return json({ id }, 201);
}

async function saveImage(env, file) {
  if (!(file instanceof File) || file.size > MAX_DESIGN_IMAGE_BYTES) throw new ApiError(400, "bad_image");
  const data = await file.arrayBuffer();
  const start = new Uint8Array(data.slice(0, 3));
  if (start[0] !== 0xff || start[1] !== 0xd8 || start[2] !== 0xff) throw new ApiError(400, "bad_image");
  const id = crypto.randomUUID();
  await env.IMAGES.put(id, data);
  return id;
}

async function updateDesign(request, env, id) {
  const body = await request.json().catch(() => null);
  if (!body || typeof body !== "object") throw new ApiError(400, "bad_request");
  const fields = readFields(body);
  const names = Object.keys(fields);
  if (names.length === 0 || fields.title === "" || fields.sector === "") throw new ApiError(400, "bad_request");

  // Sütun adları readFields'taki sabit listeden gelir
  const updated = await env.DB.prepare(`UPDATE designs SET ${names.map((n) => `${n} = ?`).join(", ")} WHERE id = ? RETURNING id`)
    .bind(...Object.values(fields), id).first();
  if (!updated) throw new ApiError(404, "not_found");
  return json({ id });
}

async function deleteDesign(env, id) {
  const design = await env.DB.prepare("DELETE FROM designs WHERE id = ? RETURNING *").bind(id).first();
  if (!design) throw new ApiError(404, "not_found");
  await env.DB.prepare("DELETE FROM design_uses WHERE design_id = ?").bind(id).run();
  await env.IMAGES.delete(design.image_id);
  if (design.background_id) await env.IMAGES.delete(design.background_id);
  return json({ id });
}

/** Yalnızca gönderilen alanları okur ve doğrular. */
function readFields(input) {
  const fields = {};
  for (const [name, max] of [["title", 60], ["sector", 30], ["prompt", 500]]) {
    if (input[name] === undefined) continue;
    const value = String(input[name]).trim();
    if (value.length > max) throw new ApiError(400, "bad_request");
    fields[name] = value;
  }
  if (input.max_businesses !== undefined) {
    const empty = input.max_businesses === "" || input.max_businesses === null;
    const value = empty ? null : Number(input.max_businesses);
    if (!empty && !(Number.isInteger(value) && value > 0)) throw new ApiError(400, "bad_request");
    fields.max_businesses = value;
  }
  for (const [name, options] of Object.entries(TEXT_STYLE)) {
    if (input[name] === undefined) continue;
    if (!options.includes(input[name])) throw new ApiError(400, "bad_request");
    fields[name] = input[name];
  }
  if (input.published !== undefined) fields.published = input.published === true || input.published === "true" ? 1 : 0;
  return fields;
}
