package com.example.buzzai

/** Çıktı boyutu. ORIGINAL fotoğrafın kendi oranını korur. */
enum class OutputFormat(val size: ImageSizing.Size?) {
    PORTRAIT(ImageSizing.Size(1024, 1280)),
    STORY(ImageSizing.Size(768, 1344)),
    SQUARE(ImageSizing.Size(1024, 1024)),
    ORIGINAL(null);

    companion object {
        fun fromName(name: String?) = entries.firstOrNull { it.name == name } ?: PORTRAIT
    }
}
