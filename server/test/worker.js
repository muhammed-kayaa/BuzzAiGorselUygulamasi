// Sunucuyu test için bellekte başlatır
import { readdir, readFile } from "node:fs/promises";
import { fileURLToPath } from "node:url";
import { convertV4MiniflareOptions, Miniflare } from "miniflare";

const root = new URL("../", import.meta.url);

export async function startWorker({ bindings, ...options }) {
  const files = (await readdir(new URL("src/", root))).sort((a) => (a === "index.js" ? -1 : 1)); // giriş dosyası ilk olmalı
  const mf = new Miniflare(convertV4MiniflareOptions({
    modulesRoot: fileURLToPath(new URL("src/", root)),
    modules: files.map((name) => ({ type: "ESModule", path: fileURLToPath(new URL(`src/${name}`, root)) })),
    compatibilityDate: "2026-01-01",
    d1Databases: ["DB"],
    kvNamespaces: ["IMAGES"],
    bindings,
    ...options,
  }));

  const db = await mf.getD1Database("DB");
  const migrations = new URL("migrations/", root);
  for (const name of (await readdir(migrations)).sort()) {
    const sql = await readFile(new URL(name, migrations), "utf8");
    for (const statement of sql.replace(/^\s*--.*$/gm, "").split(";")) {
      if (statement.trim()) await db.prepare(statement).run();
    }
  }
  return mf;
}
