---
name: ajans-stili
description: Stratejik Ajans'ın görsel stiliyle yeni referans tasarım (afiş, ürün görseli, arka plan) üretir. Kullanıcı "benim stilimde", "ajans stilinde" tasarım, vitrin için yeni afiş veya bir ürün için sahne istediğinde kullan.
---

# Ajans stili

`ornekler/` klasöründeki üç görsel ajansın kendi işidir. Her işe önce onlara bakarak başla. Yalnızca stil örneğidirler: üzerlerindeki markaları kopyalama, yayınlama.

## Stilin kuralları

1. **Ürün tam ortada, tam önden.** Karenin yüksekliğinin yarısı kadar. Eğik açı ve yandan çekim yok.
2. **Etrafında tek bir imkânsız olay.** Havada uçan çilekler, bardağın kanatları, çatı katında neon şehir. Olay ürünün kendisinden doğar (tat, his, kullanıldığı an). İki fikri aynı karede birleştirme.
3. **Tek renkli dünya.** Zemin, duvar ve ışık aynı ton ailesinden; ürün ya aynı ailede ya da tam karşısında. En fazla bir vurgu rengi.
4. **Işık yukarıdan gelir.** Sahne ışığı gibi, kenarlarda ürünü zeminden ayıran ince bir parlaklık.
5. **Derinlik.** Öne doğru gelen bulanık bir iki nesne, net ürün, yumuşak arka plan. Havada damla, toz veya kıvılcım.
6. **Görselin içinde yazı ve marka yok.** Yazı, fiyat ve logoyu işletme uygulamada ekler. Alt ve üst şeritte yazıya yetecek sakinlik kalsın.
7. **4:5, 1080×1350.**

## Yeni tasarım

1. Sektörü ve ürünü belirle, bir cümleyle olayı yaz ("kahve çekirdekleri bardağın etrafında fırtına oluyor"). Var olan sahnelerin rengini ve olayını tekrarlama.
2. `sahne.py` içine yeni bir sahne fonksiyonu ekle ve `SCENES` sözlüğüne yaz. Ürün modelleri (`cup`, `jar`, `speaker`, `perfume`), ışık (`light`, `beam`), fon (`backdrop`) ve dağıtma (`scatter`) hazır.
3. Taslağı çiz, bak, düzelt. En sık çıkan hatalar: sahnenin karanlık kalması, nesnelerin ürünün önünü kapatması, ürünün fona karışması.
4. Beğenince tam boy ve ürünsüz halini çiz.

```bash
python3 -m venv blender && blender/bin/pip install bpy   # bpy hangi Python sürümünü istiyorsa onunla
blender/bin/python sahne.py cilek taslak.png --taslak    # ~20 saniye
blender/bin/python sahne.py cilek cilek.png              # 3-5 dakika
blender/bin/python sahne.py cilek cilek_bos.png --urunsuz
```

Hazır sahneler: `cilek`, `kanat`, `neon`, `bulut`, `kahve`, `ipek`.

## Uygulamaya koyma

- **Panelden:** tam boy görsel ve ürünsüz hali `/admin` sayfasına yüklenir; ad, sektör ve sahne tarifi yazılır. Uygulama güncellemesi gerekmez.
- **Uygulamanın içine:** `app/src/main/res/drawable-nodpi/vitrin_<ad>.jpg` ve ürünsüz hali `app/src/main/res/raw/arka_<ad>.jpg`, sonra `Concept.kt` içine bir satır. Bunlar yalnızca panelde yayınlanmış tasarım yokken görünür.
- Sahne tarifi İngilizcedir, yalnızca ortamı ve ışığı anlatır. **Ürünün adı yazılmaz**; yazılırsa yapay zeka işletmenin ürününü ona benzetir.
