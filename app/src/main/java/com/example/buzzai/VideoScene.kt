package com.example.buzzai

import android.graphics.Canvas
import com.example.buzzai.DesignRenderer.Layer.Kind
import kotlin.math.min
import kotlin.math.pow

/** Fotoğrafın video boyunca hareketi. */
enum class Motion { ZOOM_IN, ZOOM_OUT, PAN }

/**
 * Tasarımı hareketlendirir: fotoğraf yavaşça kayar, logo, yazılar ve rozet sırayla belirir.
 * Önizleme ve kayıt aynı kareleri çizer.
 */
class VideoScene(private val renderer: DesignRenderer, private val motion: Motion, val durationMs: Long) {

    val width get() = renderer.width
    val height get() = renderer.height

    fun draw(canvas: Canvas, timeMs: Long) {
        drawPhoto(canvas, (timeMs.toFloat() / durationMs).coerceIn(0f, 1f))

        var texts = 0
        for (layer in renderer.layers) {
            val start = when (layer.kind) {
                Kind.LOGO -> 200L
                Kind.SHADE -> 400L
                Kind.TEXT -> 600L + 250L * texts++
                Kind.BADGE -> 1500L
            }
            val progress = ((timeMs - start).toFloat() / REVEAL_MS).coerceIn(0f, 1f)
            if (progress > 0) drawLayer(canvas, layer, progress)
        }
    }

    private fun drawPhoto(canvas: Canvas, progress: Float) {
        val scale = when (motion) {
            Motion.ZOOM_IN -> 1f + ZOOM * progress
            Motion.ZOOM_OUT -> 1f + ZOOM * (1 - progress)
            Motion.PAN -> 1f + ZOOM
        }
        canvas.save()
        if (motion == Motion.PAN) {
            // Kenarda boşluk kalmadan soldan sağa
            canvas.translate(-width * (scale - 1) * progress, -height * (scale - 1) / 2)
            canvas.scale(scale, scale)
        } else {
            canvas.scale(scale, scale, width / 2, height / 2)
        }
        renderer.drawPhoto(canvas)
        canvas.restore()
    }

    private fun drawLayer(canvas: Canvas, layer: DesignRenderer.Layer, progress: Float) {
        if (progress >= 1f) return layer.draw(canvas)
        val eased = 1 - (1 - progress).pow(3)
        val alpha = (255 * min(1f, progress * 2)).toInt()
        val saved = canvas.saveLayerAlpha(0f, 0f, width, height, alpha)
        when (layer.kind) {
            Kind.TEXT -> canvas.translate(0f, (1 - eased) * height * 0.04f)
            // Rozet hafifçe büyüyüp yerine oturur
            Kind.BADGE -> overshoot(progress).let { canvas.scale(it, it, layer.centerX, layer.centerY) }
            Kind.LOGO, Kind.SHADE -> Unit
        }
        layer.draw(canvas)
        canvas.restoreToCount(saved)
    }

    private fun overshoot(t: Float): Float {
        val p = t - 1
        return 1 + p * p * (2.7f * p + 1.7f)
    }

    companion object {
        private const val REVEAL_MS = 500f
        private const val ZOOM = 0.15f
    }
}
