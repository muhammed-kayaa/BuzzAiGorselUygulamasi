# BuzzAI sunucusu

Stability AI anahtarını saklar, günlük krediyi takip eder ve ajansın referans tasarımlarını sunar. Uygulama yapay zekaya doğrudan değil, bu sunucu üzerinden ulaşır. Cloudflare Workers üzerinde çalışır.

## Kurulum (bir kez)

Gerekenler: [Node.js](https://nodejs.org) 22.19 veya üstü ve ücretsiz bir [Cloudflare](https://dash.cloudflare.com/sign-up) hesabı.

1. Bu klasörde paketleri kurun ve hesabınıza giriş yapın:

   ```bash
   cd server
   npm install
   npx wrangler login
   ```

2. Veritabanını ve görsel deposunu oluşturun. Çıkan `database_id` ve `id` değerlerini `wrangler.toml` içindeki sıfırların yerine yazın:

   ```bash
   npx wrangler d1 create buzzai
   npx wrangler kv namespace create IMAGES
   ```

3. Tabloları kurun ve sunucuyu yayınlayın. Sonunda `https://buzzai-server.<hesabınız>.workers.dev` adresi çıkar:

   ```bash
   npm run migrate
   npm run deploy
   ```

4. Stability anahtarını ve panel parolasını sunucuya ekleyin. Komutlar değeri sorar; hiçbir dosyaya yazmayın. Panel parolası en az 12 karakter olmalı:

   ```bash
   npx wrangler secret put STABILITY_API_KEY
   npx wrangler secret put ADMIN_PASSWORD
   ```

5. Projenin ana klasöründeki `local.properties` dosyasına sunucu adresini ekleyin:

   ```
   BUZZAI_SERVER_URL=https://buzzai-server.<hesabınız>.workers.dev
   ```

## Tasarım paneli

`https://buzzai-server.<hesabınız>.workers.dev/admin` adresini telefondan veya bilgisayardan açın. Yayınlanan tasarım uygulamada hemen görünür.

- **Vitrin görseli:** İşletmenin uygulamada gördüğü tasarım.
- **Ürünsüz arka plan:** Yapay zekanın örnek aldığı görsel. Eklemezseniz vitrin görseli kullanılır ve oradaki ürün sonuca karışabilir.
- **İşletmenin yazısı:** Uygulama başlığı, fiyatı ve logoyu burada seçilen yere, yazı tipine ve renge göre yerleştirir. Tasarımınızdaki yazıya en yakın olanı seçin.
- **En fazla kaç işletme:** Aynı tasarımın çok yayılmasını önler. Yalnızca başarılı üretimler sayılır.

Yalnızca kullanım hakkı size ait görselleri yükleyin.

## Ayarlar

`wrangler.toml` içinde değiştirip `npm run deploy` ile yayınlayın:

| Ayar | Ne yapar |
|---|---|
| `DAILY_CREDITS` | Bir cihazın günlük üretim hakkı |
| `GLOBAL_DAILY_LIMIT` | Bütün kullanıcıların günlük toplam üretimi; faturanın üst sınırı |
| `NEW_DEVICES_PER_IP` | Aynı adresten bir günde kaydolabilecek yeni cihaz sayısı |

## Bilgisayarda deneme

`server/.dev.vars` dosyasına `STABILITY_API_KEY=...` ve `ADMIN_PASSWORD=...` satırlarını yazın (git'e girmez) ve `npm run dev` çalıştırın. Emülatör için `BUZZAI_SERVER_URL=http://10.0.2.2:8787` kullanın.

Testler: `npm test`

## Adresler

| İstek | Açıklama |
|---|---|
| `POST /v1/register` | Cihazı kaydeder, hesap anahtarı ve krediyi döner |
| `GET /v1/credits` | Kalan kredi |
| `GET /v1/designs` | Yayındaki tasarımlar |
| `POST /v1/generations` | Üretimi başlatır: 200 görsel, 202 iş numarası |
| `GET /v1/generations/{id}` | 202 sürüyor, 200 görsel |

Üretim başarısız olursa kredi iade edilir.
