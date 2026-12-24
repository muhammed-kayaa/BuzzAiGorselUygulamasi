// Ajansın tasarım yüklediği yönetim paneli (/admin)

export function adminPage() {
  const nonce = crypto.randomUUID();
  return new Response(PAGE.replaceAll("__NONCE__", nonce), {
    headers: {
      "Content-Type": "text/html; charset=utf-8",
      "Cache-Control": "no-store",
      "Referrer-Policy": "no-referrer",
      "Content-Security-Policy":
        `default-src 'none'; script-src 'nonce-${nonce}'; style-src 'nonce-${nonce}'; img-src 'self' blob:; ` +
        "connect-src 'self'; form-action 'none'; base-uri 'none'; frame-ancestors 'none'",
    },
  });
}

const PAGE = String.raw`<!DOCTYPE html>
<html lang="tr">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>BuzzAI Tasarım Paneli</title>
<style nonce="__NONCE__">
  * { box-sizing: border-box; }
  [hidden] { display: none !important; }
  body { margin: 0; background: #09090b; color: #fff; font: 16px/1.5 system-ui, sans-serif; }
  main { max-width: 1040px; margin: 0 auto; padding: 24px 16px 64px; }
  h1 { font-size: 24px; margin: 0 0 4px; }
  h2 { font-size: 18px; margin: 40px 0 16px; }
  p { color: #a1a1aa; margin: 0 0 20px; }
  form { background: #141419; border-radius: 16px; padding: 20px; display: grid; gap: 16px; }
  label { display: grid; gap: 6px; font-weight: 600; font-size: 14px; }
  small { color: #a1a1aa; font-weight: 400; }
  fieldset { border: 0; padding: 0; margin: 0; min-width: 0; }
  legend { padding: 0; margin-bottom: 12px; font-weight: 600; font-size: 14px; }
  legend small { display: block; font-weight: 400; }
  input, textarea, select { width: 100%; background: #09090b; color: #fff; border: 1px solid #3a3a48; border-radius: 10px; padding: 12px; font: inherit; }
  input[type=checkbox] { width: 20px; height: 20px; accent-color: #a855f7; }
  .row { display: flex; align-items: center; gap: 10px; }
  .two { display: grid; gap: 16px; grid-template-columns: repeat(auto-fit, minmax(240px, 1fr)); }
  button { background: #9333ea; color: #fff; border: 0; border-radius: 10px; padding: 12px 18px; font: inherit; font-weight: 600; cursor: pointer; }
  button:disabled { opacity: .5; cursor: default; }
  button.quiet { background: #27272f; padding: 8px 12px; font-size: 14px; }
  :focus-visible { outline: 2px solid #c084fc; outline-offset: 2px; }
  #status { position: fixed; left: 50%; bottom: 20px; transform: translateX(-50%); max-width: 90vw; background: #27272f; padding: 12px 18px; border-radius: 10px; }
  #list { display: grid; gap: 16px; grid-template-columns: repeat(auto-fill, minmax(220px, 1fr)); }
  .card { background: #141419; border-radius: 16px; overflow: hidden; }
  .card img { display: block; width: 100%; aspect-ratio: 4 / 5; object-fit: cover; }
  .card div { padding: 12px 14px 14px; display: grid; gap: 6px; }
  .card strong { overflow-wrap: anywhere; }
  .card span { color: #a1a1aa; font-size: 14px; }
  .card .actions { display: flex; flex-wrap: wrap; gap: 8px; padding: 6px 0 0; }
  .draft img { opacity: .45; }
</style>
</head>
<body>
<main>
  <h1>BuzzAI Tasarım Paneli</h1>

  <section id="login">
    <p>Tasarım eklemek için panel parolanı gir.</p>
    <form id="loginForm">
      <label>Parola <input id="password" type="password" autocomplete="current-password" required></label>
      <button>Giriş yap</button>
    </form>
  </section>

  <section id="panel" hidden>
    <p>Yayınladığın tasarım uygulamada hemen görünür.</p>
    <form id="designForm">
      <div class="two">
        <label>Tasarım adı <input name="title" maxlength="60" required placeholder="Örn. Çilekli Yaz"></label>
        <label>Sektör <input name="sector" maxlength="30" required list="sectors" placeholder="Örn. Kafe"></label>
      </div>
      <datalist id="sectors"></datalist>
      <div class="two">
        <label>Vitrin görseli <small>İşletmenin uygulamada göreceği tasarım</small>
          <input name="image" type="file" accept="image/*" required></label>
        <label>Ürünsüz arka plan (isteğe bağlı) <small>Yapay zeka bunu örnek alır. Boşsa vitrin görseli kullanılır.</small>
          <input name="background" type="file" accept="image/*"></label>
      </div>
      <label>Sahne tarifi (isteğe bağlı) <small>Ürünün adını yazma, yalnızca ortamı ve ışığı anlat. İngilizce daha iyi sonuç verir.</small>
        <textarea name="prompt" maxlength="500" rows="2" placeholder="Pink flowers, floating strawberries, soft daylight"></textarea></label>
      <fieldset>
        <legend>İşletmenin yazısı nasıl dursun? <small>Tasarımındaki yazıya en yakın olanı seç. Uygulama yazıyı, fiyatı ve logoyu buna göre yerleştirir.</small></legend>
        <div class="two">
          <label>Yeri <select name="text_position"><option value="bottom">Altta</option><option value="top">Üstte</option></select></label>
          <label>Hizası <select name="text_align"><option value="left">Solda</option><option value="center">Ortada</option></select></label>
          <label>Yazı tipi <select name="text_font"><option value="strong">Kalın ve düz</option><option value="modern">Modern</option><option value="elegant">Zarif, tırnaklı</option></select></label>
          <label>Rengi <select name="text_tone"><option value="light">Beyaz (koyu görsele)</option><option value="dark">Siyah (açık görsele)</option></select></label>
        </div>
      </fieldset>
      <label>En fazla kaç işletme kullanabilir? <small>Boş bırakırsan sınırsız olur.</small>
        <input name="max_businesses" type="number" min="1" step="1" inputmode="numeric"></label>
      <label class="row"><input name="published" type="checkbox" checked> Hemen yayınla</label>
      <button id="save">Tasarımı ekle</button>
    </form>
    <h2>Tasarımların</h2>
    <p id="empty" hidden>Henüz tasarım eklemedin.</p>
    <div id="list"></div>
  </section>
  <div id="status" role="status" hidden></div>
</main>
<script nonce="__NONCE__">
const $ = (id) => document.getElementById(id);
const SECTORS = ["Kafe", "Restoran", "Pastane", "Kuaför", "Butik", "Kozmetik", "Takı", "Elektronik", "Emlak"];
const ERRORS = {
  wrong_password: "Parola yanlış.",
  too_many_attempts: "Çok fazla yanlış deneme yapıldı. Yarın tekrar dene.",
  admin_not_configured: "Panel parolası ayarlanmamış. ADMIN_PASSWORD en az 12 karakter olmalı.",
  bad_image: "Görsel yüklenemedi. Başka bir görsel dene.",
  bad_request: "Bilgilerde bir eksik var, kontrol et.",
};
let password = sessionStorage.getItem("password") || "";
let hideTimer;

function say(text) {
  $("status").textContent = text;
  $("status").hidden = false;
  clearTimeout(hideTimer);
  hideTimer = setTimeout(() => { $("status").hidden = true; }, 5000);
}

async function api(method, path, body) {
  const headers = { "X-Admin-Password": encodeURIComponent(password) };
  if (body && !(body instanceof FormData)) { headers["Content-Type"] = "application/json"; body = JSON.stringify(body); }
  let res;
  try { res = await fetch("/v1/admin/designs" + path, { method, headers, body }); }
  catch { throw new Error("Sunucuya ulaşılamadı."); }
  const data = await res.json().catch(() => ({}));
  if (!res.ok) throw new Error(ERRORS[data.error] || "Bir sorun oluştu, tekrar dene.");
  return data;
}

// Büyük fotoğrafları yüklemeden önce küçültür ve JPEG yapar
async function shrink(file) {
  let bitmap;
  try { bitmap = await createImageBitmap(file); } catch { throw new Error(ERRORS.bad_image); }
  const scale = Math.min(1, 1600 / Math.max(bitmap.width, bitmap.height));
  const canvas = document.createElement("canvas");
  canvas.width = Math.round(bitmap.width * scale);
  canvas.height = Math.round(bitmap.height * scale);
  const context = canvas.getContext("2d");
  context.fillStyle = "#fff";
  context.fillRect(0, 0, canvas.width, canvas.height);
  context.drawImage(bitmap, 0, 0, canvas.width, canvas.height);
  return new Promise((resolve) => canvas.toBlob(resolve, "image/jpeg", 0.88));
}

function button(text, onClick) {
  const b = document.createElement("button");
  b.type = "button"; b.className = "quiet"; b.textContent = text;
  b.addEventListener("click", async () => {
    b.disabled = true;
    try { await onClick(); } catch (e) { say(e.message); }
    b.disabled = false;
  });
  return b;
}

function card(design) {
  const el = document.createElement("article");
  el.className = design.published ? "card" : "card draft";
  const img = document.createElement("img");
  img.src = design.image; img.alt = design.title; img.loading = "lazy";
  const info = document.createElement("div");
  const title = document.createElement("strong");
  title.textContent = design.title;
  const state = document.createElement("span");
  state.textContent = design.sector + " · " + (design.published ? "Yayında" : "Gizli");
  const uses = document.createElement("span");
  uses.textContent = design.businesses + (design.max_businesses ? " / " + design.max_businesses : "") + " işletme kullandı";
  const actions = document.createElement("div");
  actions.className = "actions";
  actions.append(
    button(design.published ? "Gizle" : "Yayınla", async () => {
      await api("PATCH", "/" + design.id, { published: !design.published });
      await load();
    }),
    button("Sil", async () => {
      if (!confirm('"' + design.title + '" kalıcı olarak silinsin mi?')) return;
      await api("DELETE", "/" + design.id);
      await load();
      say("Tasarım silindi.");
    })
  );
  info.append(title, state, uses, actions);
  el.append(img, info);
  return el;
}

async function load() {
  const { designs } = await api("GET", "");
  $("list").replaceChildren(...designs.map(card));
  $("empty").hidden = designs.length > 0;
  $("sectors").replaceChildren(...[...new Set([...SECTORS, ...designs.map((d) => d.sector)])].map((s) => {
    const option = document.createElement("option");
    option.value = s;
    return option;
  }));
  $("login").hidden = true;
  $("panel").hidden = false;
}

$("loginForm").addEventListener("submit", async (event) => {
  event.preventDefault();
  password = $("password").value;
  try {
    await load();
    sessionStorage.setItem("password", password);
  } catch (e) { say(e.message); }
});

$("designForm").addEventListener("submit", async (event) => {
  event.preventDefault();
  const form = event.target;
  $("save").disabled = true;
  $("save").textContent = "Yükleniyor…";
  try {
    const data = new FormData();
    for (const name of ["title", "sector", "prompt", "max_businesses", "text_position", "text_align", "text_font", "text_tone"]) data.append(name, form.elements[name].value);
    data.append("published", String(form.elements.published.checked));
    for (const name of ["image", "background"]) {
      const file = form.elements[name].files[0];
      if (file) data.append(name, await shrink(file), name + ".jpg");
    }
    await api("POST", "", data);
    form.reset();
    await load();
    say("Tasarım eklendi.");
  } catch (e) { say(e.message); }
  $("save").disabled = false;
  $("save").textContent = "Tasarımı ekle";
});

if (password) load().catch(() => { sessionStorage.removeItem("password"); });
</script>
</body>
</html>`;
