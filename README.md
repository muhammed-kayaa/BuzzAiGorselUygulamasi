# 🚀 BuzzAI: Yapay Zeka Destekli Yaratıcı Ajans Uygulaması

BuzzAI, sıradan ürün veya portre fotoğraflarını saniyeler içinde yüksek kaliteli, profesyonel stüdyo konseptlerine dönüştüren yapay zeka tabanlı bir Android mobil uygulamasıdır.

## 🎯 Proje Amacı
İşletmelerin ve bireylerin pahalı fotoğraf çekimlerine ihtiyaç duymadan, mobil cihazları üzerinden yaratıcı ajans kalitesinde içerik üretebilmesini sağlamak.

## ✨ Temel Özellikler
* **Renkli Afiş Vitrini:** Tasarımlar yana kaydırılır, bütün sayfa ortadaki afişin rengini alır (`PageColors`).
* **Referans Tasarım Kütüphanesi:** Ajansın panelden yüklediği tasarımlar sektöre göre listelenir; işletme seçip kendi ürünüyle uyarlar.
* **Tek Seferde Bitmiş Tasarım:** İşletme fotoğrafını, yazısını ve fiyatını baştan girer; ürünü, yazısı ve logosu yerleşmiş tasarımı alır. Yazıyı sonradan değiştirmek kredi harcamaz.
* **Tasarıma Özel Yazı Stili:** Yazının yeri, hizası, yazı tipi ve rengi her tasarım için panelden seçilir.
* **Hareketli Video:** Tasarım 5, 8 veya 12 saniyelik sessiz MP4 olur; yazılar sırayla belirir. Telefonda üretilir, kredi harcamaz.
* **İşletme Bilgilerim:** Logo, ad, telefon, Instagram ve marka rengi bir kez girilir, tasarımlara kendiliğinden eklenir.
* **Ürünü Koruyan Üretim:** Yalnızca arka plan ve ışık değişir (Stability AI Replace Background & Relight).
* **Stüdyo Ayarları:** Kare, gönderi ve hikâye boyutları, değişim gücü ve kendi açıklamanı yazma.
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

## 🎨 Arayüz
Yazı tipi: Bricolage Grotesque (OFL, `app/src/main/assets/bricolage_grotesque_OFL.txt`).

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
