package com.example.buzzai

import androidx.annotation.DrawableRes
import androidx.annotation.RawRes

/**
 * Uygulamanın içinde gelen hazır tasarımlar; ajans panelden tasarım yayınlayana kadar vitrini doldurur.
 * Metinler yalnızca ortamı ve ışığı anlatmalı; ürün adı yazılırsa yapay zeka kullanıcının ürününü ona benzetir.
 */
enum class Concept(
    val title: String,
    val sector: String,
    @param:DrawableRes val poster: Int,
    /** Yapay zekaya örnek olarak gönderilen ürünsüz hali. */
    @param:RawRes val background: Int,
    val prompt: String
) {
    STRAWBERRY(
        "Çilek yağmuru", "Kafe", R.drawable.vitrin_cilek, R.raw.arka_cilek,
        "Fresh strawberries and red droplets floating in mid-air, soft blurred pale pink flower wall, bright warm daylight"
    ),
    WINGS(
        "Kanatlı lezzet", "Kafe", R.drawable.vitrin_kanat, R.raw.arka_kanat,
        "Large glowing white and coral feather wings spread open, warm golden light rays from above, marble floor, floating sparks"
    ),
    COFFEE(
        "Kahve fırtınası", "Kafe", R.drawable.vitrin_kahve, R.raw.arka_kahve,
        "Roasted coffee beans swirling through the air, caramel brown backdrop, warm spotlight, fine dust particles"
    ),
    NEON(
        "Neon gece", "Elektronik", R.drawable.vitrin_neon, R.raw.arka_neon,
        "Gravel rooftop at night, purple neon city skyline behind, spotlight from above, magenta and violet glow"
    ),
    CLOUDS(
        "Bulutların üstünde", "Kozmetik", R.drawable.vitrin_bulut, R.raw.arka_bulut,
        "Soft white clouds in a pastel blue sky, large pale full moon behind, floating pearls, dreamy diffused light"
    ),
    SILK(
        "İpek rüzgârı", "Takı", R.drawable.vitrin_ipek, R.raw.arka_ipek,
        "Emerald green silk fabric flowing in the wind, round green stone pedestal with gold trim, thin golden ring, elegant spotlight"
    );

    /** Kullanıcının kendi açıklaması öne yazılır. */
    fun promptWith(note: String): String = note.trim().let { if (it.isEmpty()) prompt else "$it. $prompt" }

    companion object {
        fun fromTitle(title: String?) = entries.firstOrNull { it.title == title } ?: STRAWBERRY
    }
}

/** Vitrindeki bir afiş: ajansın yayınladığı tasarım veya hazır tasarım. */
data class Poster(
    val title: String,
    val sector: String,
    /** Glide'ın açabildiği adres veya kaynak numarası. */
    val image: Any,
    val available: Boolean = true,
    val design: Design? = null,
    val concept: Concept? = null
) {
    companion object {
        fun of(design: Design) = Poster(design.title, design.sector, design.imageUrl, design.available, design = design)
        fun of(concept: Concept) = Poster(concept.title, concept.sector, concept.poster, concept = concept)
    }
}

/** Çıktı boyutu. ORIGINAL fotoğrafın kendi oranını korur. */
enum class OutputFormat(val size: ImageSizing.Size?) {
    ORIGINAL(null),
    SQUARE(ImageSizing.Size(1024, 1024)),
    PORTRAIT(ImageSizing.Size(1024, 1280)),
    STORY(ImageSizing.Size(768, 1344));

    companion object {
        fun fromName(name: String?) = entries.firstOrNull { it.name == name } ?: ORIGINAL
    }
}
