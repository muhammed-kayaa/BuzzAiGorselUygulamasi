# 🚀 BuzzAI: Yapay Zeka Destekli Yaratıcı Ajans Uygulaması

BuzzAI, sıradan ürün veya portre fotoğraflarını saniyeler içinde yüksek kaliteli, profesyonel stüdyo konseptlerine dönüştüren yapay zeka tabanlı bir Android mobil uygulamasıdır.

## 🎯 Proje Amacı
İşletmelerin ve bireylerin pahalı fotoğraf çekimlerine ihtiyaç duymadan, mobil cihazları üzerinden yaratıcı ajans kalitesinde (Cyberpunk, Lüks Mermer, Neon vb.) içerik üretebilmesini sağlamak.

## ✨ Temel Özellikler
* **Dinamik AI Konsept Vitrini:** Yatay kaydırılabilir, görsel ağırlıklı keşif arayüzü.
* **Referans Tasarım Kütüphanesi:** Ajansın panelden yüklediği tasarımlar sektöre göre listelenir; işletme seçip kendi ürünüyle uyarlar.
* **Yazı, Fiyat ve Logo:** Kampanya, fiyat, yeni ürün ve sadece logo düzenleri. Telefonda çizilir, kredi harcamaz.
* **Hareketli Video:** Tasarım 5, 8 veya 12 saniyelik sessiz MP4 olur; yazılar sırayla belirir. Telefonda üretilir, kredi harcamaz.
* **İşletme Bilgilerim:** Logo, ad, telefon, Instagram ve marka rengi bir kez girilir, tasarımlara kendiliğinden eklenir.
* **Ürünü Koruyan Üretim:** Ürün konseptlerinde yalnızca arka plan ve ışık değişir (Stability AI Replace Background & Relight).
* **Tarz Dönüşümü:** Cyberpunk ve Anime konseptlerinde fotoğraf baştan çizilir (Stable Diffusion 3, image-to-image).
* **Stüdyo Ayarları:** Kare/Dikey/Story boyutları, değişim gücü ve kendi açıklamanı yazma.
* **Önce/Sonra Karşılaştırması:** Sonuç ekranında kaydırmalı karşılaştırma.
* **Fil Hafızası (SharedPreferences):** Uygulama kapansa bile son kalınan çalışma alanının ve geçmiş verilerin yerel cihazda güvenle saklanması.
* **Gelişmiş UX:** Bildirim yönetimi (NotificationManager), tam boy görsel önizleme, cihaza (Galeri) kaydetme ve diğer platformlarda paylaşma (Intent).

## 🛠 Kullanılan Teknolojiler ve Mimariler
* **Dil:** Kotlin
* **Mimari:** Single Activity - Multiple Fragments (Navigation)
* **Ağ İşlemleri:** Retrofit2, OkHttp
* **Görsel İşleme ve Caching:** Glide
* **Yerel Depolama:** SharedPreferences
* **Sunucu:** Cloudflare Workers, D1
* **Asenkron İşlemler:** Kotlin Coroutines
* **Versiyon Kontrol:** Git & GitHub

## 🔑 Kurulum
Stability AI anahtarı uygulamada değil, `server/` klasöründeki sunucuda durur.

1. [Sunucuyu kurun](server/README.md).
2. Projenin ana klasöründeki `local.properties` dosyasına (git'e eklenmez) sunucu adresini yazın:

```
BUZZAI_SERVER_URL=https://buzzai-server.hesabiniz.workers.dev
```

## 👤 Geliştirici
**Muhammed Kaya**
Manisa Celal Bayar Üniversitesi - Yazılım Mühendisliği Bölümü
(Proje, dönem sonu bitirme / vize ödevi kapsamında geliştirilmiştir.)
