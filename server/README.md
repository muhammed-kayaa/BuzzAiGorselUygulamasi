# BuzzAI sunucusu

Stability AI anahtarını saklar ve günlük krediyi takip eder. Uygulama yapay zekaya doğrudan değil, bu sunucu üzerinden ulaşır. Cloudflare Workers üzerinde çalışır.

## Kurulum (bir kez)

Gerekenler: [Node.js](https://nodejs.org) 22.19 veya üstü ve ücretsiz bir [Cloudflare](https://dash.cloudflare.com/sign-up) hesabı.

1. Bu klasörde paketleri kurun ve hesabınıza giriş yapın:

   ```bash
   cd server
   npm install
   npx wrangler login
   ```

2. Veritabanını oluşturun. Çıkan `database_id` değerini `wrangler.toml` içindeki sıfırların yerine yazın:

   ```bash
   npx wrangler d1 create buzzai
   ```

3. Tabloları kurun ve sunucuyu yayınlayın. Sonunda `https://buzzai-server.<hesabınız>.workers.dev` adresi çıkar:

   ```bash
   npm run migrate
   npm run deploy
   ```

4. Stability anahtarını sunucuya ekleyin. Komut anahtarı sorar; hiçbir dosyaya yazmayın:

   ```bash
   npx wrangler secret put STABILITY_API_KEY
   ```

5. Projenin ana klasöründeki `local.properties` dosyasına sunucu adresini ekleyin:

   ```
   BUZZAI_SERVER_URL=https://buzzai-server.<hesabınız>.workers.dev
   ```

## Ayarlar

`wrangler.toml` içinde değiştirip `npm run deploy` ile yayınlayın:

| Ayar | Ne yapar |
|---|---|
| `DAILY_CREDITS` | Bir cihazın günlük üretim hakkı |
| `GLOBAL_DAILY_LIMIT` | Bütün kullanıcıların günlük toplam üretimi; faturanın üst sınırı |
| `NEW_DEVICES_PER_IP` | Aynı adresten bir günde kaydolabilecek yeni cihaz sayısı |

## Bilgisayarda deneme

`server/.dev.vars` dosyasına `STABILITY_API_KEY=...` yazın (git'e girmez) ve `npm run dev` çalıştırın. Emülatör için `BUZZAI_SERVER_URL=http://10.0.2.2:8787` kullanın.

Testler: `npm test`

## Adresler

| İstek | Açıklama |
|---|---|
| `POST /v1/register` | Cihazı kaydeder, hesap anahtarı ve krediyi döner |
| `GET /v1/credits` | Kalan kredi |
| `POST /v1/generations` | Üretimi başlatır: 200 görsel, 202 iş numarası |
| `GET /v1/generations/{id}` | 202 sürüyor, 200 görsel |

Üretim başarısız olursa kredi iade edilir.
