// Ortak yardımcılar

export class ApiError extends Error {
  constructor(status, code) {
    super(code);
    this.status = status;
    this.code = code;
  }
}

/** Türkiye saatine göre gün (UTC+3): krediler Türkiye'de gece yarısı yenilenir. */
export const today = () => new Date(Date.now() + 3 * 3600 * 1000).toISOString().slice(0, 10);

export const json = (data, status = 200) => Response.json(data, { status, headers: { "Cache-Control": "no-store" } });

export const readForm = (request) => request.formData().catch(() => { throw new ApiError(400, "bad_request"); });

export const toHex = (bytes) => [...bytes].map((b) => b.toString(16).padStart(2, "0")).join("");

export const sha256 = async (text) =>
  toHex(new Uint8Array(await crypto.subtle.digest("SHA-256", new TextEncoder().encode(text))));

/** Sayaç anahtarı; IP adresinin kendisi saklanmaz. */
export const ipKey = async (request, env, prefix) =>
  `${prefix}:${await sha256(`${env.STABILITY_API_KEY}:${request.headers.get("CF-Connecting-IP") ?? "unknown"}`)}`;

/** Sayacı artırır; sınır dolduysa artırmaz ve false döner. */
export async function countUp(env, key, limit, day = today()) {
  const row = await env.DB.prepare(
    `INSERT INTO counters (key, day, count) SELECT ?1, ?2, 1 WHERE ?3 > 0
     ON CONFLICT (key, day) DO UPDATE SET count = count + 1 WHERE count < ?3 RETURNING count`
  ).bind(key, day, Number(limit)).first();
  return row !== null;
}
