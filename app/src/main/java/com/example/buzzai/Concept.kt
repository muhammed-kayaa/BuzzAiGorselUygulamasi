package com.example.buzzai

/** Üretimin fotoğrafa nasıl davranacağı. */
enum class GenerationMode(val apiName: String, val description: String) {
    /** Fotoğraftaki ürün/kişi kalır, arka plan ve ışık değişir. */
    BACKGROUND("background", "Ürünün korunur, arka plan ve ışık değişir"),
    /** Fotoğrafın tamamı yeni tarzda yeniden çizilir. */
    RESTYLE("restyle", "Fotoğrafın tamamı bu tarzda yeniden çizilir")
}

/**
 * Hazır konseptler. BACKGROUND metinleri yalnızca ortamı ve ışığı anlatmalı;
 * ürün adı yazılırsa yapay zeka kullanıcının ürününü ona benzetir.
 */
enum class Concept(val title: String, val mode: GenerationMode, val prompt: String) {
    FREE(
        "Serbest Üretim", GenerationMode.BACKGROUND,
        "Clean professional photo studio, seamless neutral backdrop, soft diffused commercial lighting"
    ),
    MOTION(
        "Motion Control", GenerationMode.BACKGROUND,
        "Concert stage with streaks of motion-blurred neon light, light haze, energetic atmosphere"
    ),
    CINEMATIC(
        "Cinematic Render", GenerationMode.BACKGROUND,
        "Rainy city street at night, wet asphalt reflections, moody cinematic lighting, shallow depth of field"
    ),
    NEON(
        "Neon Işıklar", GenerationMode.BACKGROUND,
        "Dark room with vibrant pink and purple neon tubes, glossy reflective floor, cyberpunk club atmosphere"
    ),
    MARBLE(
        "Lüks Mermer", GenerationMode.BACKGROUND,
        "Premium white marble surface with subtle grey veins, soft natural window light, luxurious minimal interior"
    ),
    WOOD(
        "Ahşap Zemin", GenerationMode.BACKGROUND,
        "Rustic wooden table, warm sunlight filtering through a window, cozy softly blurred room"
    ),
    SPLASH(
        "Dinamik Sıçrama", GenerationMode.BACKGROUND,
        "Vibrant pink and red backdrop with frozen splashes of water and droplets suspended in the air, bright commercial studio lighting"
    ),
    PODIUM(
        "Fütüristik Podyum", GenerationMode.BACKGROUND,
        "Sleek metallic podium on a futuristic city rooftop at night, glowing neon skyline, high-end commercial lighting"
    ),
    MAGIC(
        "Sihirli Ürün Çekimi", GenerationMode.BACKGROUND,
        "Warm interior with golden light rays, floating glowing feathers and sparkling particles in the air, magical atmosphere"
    ),
    CYBERPUNK(
        "Cyberpunk Avatar", GenerationMode.RESTYLE,
        "Cyberpunk style character portrait, neon pink and blue city lights in the background, futuristic attire, highly detailed"
    ),
    ANIME(
        "Anime Karakter", GenerationMode.RESTYLE,
        "Portrait in anime film style, vibrant colors, beautiful sky background, highly detailed illustration"
    ),
    LINKEDIN(
        "LinkedIn Profil", GenerationMode.BACKGROUND,
        "Bright modern office, softly blurred background, soft professional studio lighting"
    );

    /** Kullanıcının kendi açıklaması öne yazılır; serbest üretimde tek başına yeter. */
    fun promptWith(note: String): String {
        val extra = note.trim()
        return when {
            extra.isEmpty() -> prompt
            this == FREE -> extra
            else -> "$extra. $prompt"
        }
    }

    companion object {
        fun fromTitle(title: String?) = entries.firstOrNull { it.title == title } ?: FREE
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
