package com.example.buzzai

import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Görseli ezmeden yapay zekaya uygun boyutu hesaplar. */
object ImageSizing {
    private const val TARGET_PIXELS = 1024.0 * 1024.0
    private const val STEP = 64
    private const val MAX_RATIO = 2.5

    data class Size(val width: Int, val height: Int)

    /** Oranı koruyarak yaklaşık 1 megapiksellik, kenarları 64'ün katı olan boyut. */
    fun targetSize(width: Int, height: Int): Size {
        require(width > 0 && height > 0)
        val ratio = (width.toDouble() / height).coerceIn(1 / MAX_RATIO, MAX_RATIO)
        val targetHeight = sqrt(TARGET_PIXELS / ratio)
        return Size(roundToStep(targetHeight * ratio), roundToStep(targetHeight))
    }

    /** Kaynağın, hedefle aynı orana sahip en büyük parçası (ortadan kırpmak için). */
    fun cropSize(width: Int, height: Int, target: Size): Size {
        val targetRatio = target.width.toDouble() / target.height
        return if (width.toDouble() / height > targetRatio) {
            Size((height * targetRatio).roundToInt().coerceIn(1, width), height)
        } else {
            Size(width, (width / targetRatio).roundToInt().coerceIn(1, height))
        }
    }

    /** Kaynağın tamamının hedefin içine sığan boyutu (kırpmadan). */
    fun fitSize(width: Int, height: Int, target: Size): Size {
        val scale = minOf(target.width.toDouble() / width, target.height.toDouble() / height)
        return Size(
            (width * scale).roundToInt().coerceIn(1, target.width),
            (height * scale).roundToInt().coerceIn(1, target.height)
        )
    }

    private fun roundToStep(value: Double) = (value / STEP).roundToInt() * STEP
}
