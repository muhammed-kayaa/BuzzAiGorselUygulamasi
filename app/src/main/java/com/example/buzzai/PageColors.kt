package com.example.buzzai

import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Color
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageView
import android.widget.TextView
import androidx.annotation.ColorInt
import androidx.core.graphics.ColorUtils
import androidx.core.view.ViewCompat
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.progressindicator.LinearProgressIndicator
import com.google.android.material.slider.Slider

/**
 * Bir sayfanın iki rengi: açık zemin ve aynı tondan koyu mürekkep.
 * Zemin hep açık, mürekkep hep koyu olduğu için yazı her tasarımda okunur.
 */
data class PageColors(@param:ColorInt val background: Int, @param:ColorInt val ink: Int) {

    /** Zeminin üstündeki hafif yüzey: alanlar, ikincil düğmeler. */
    private val soft get() = ColorUtils.blendARGB(background, Color.WHITE, 0.45f)
    private val faint get() = ColorUtils.setAlphaComponent(ink, 0x33)

    fun blend(other: PageColors, amount: Float) =
        PageColors(ColorUtils.blendARGB(background, other.background, amount), ColorUtils.blendARGB(ink, other.ink, amount))

    /**
     * Sayfadaki her şeyi bu renklere boyar. Etiketler: "soft" ikincil düğme/yüzey, "text" zeminsiz düğme, "tab" alt menü,
     * "icon" simge, "skip" kendi rengi olan bölüm.
     */
    fun paint(view: View) {
        if (view.tag == "skip") return
        when (view) {
            is Chip -> {
                view.chipBackgroundColor = checked(ink, soft)
                view.setTextColor(checked(background, ink))
            }
            is MaterialSwitch -> {
                view.setTextColor(ink)
                view.trackTintList = checked(ink, faint)
                view.thumbTintList = checked(background, ink)
                view.trackDecorationTintList = ColorStateList.valueOf(Color.TRANSPARENT)
            }
            is MaterialButton -> {
                val content = if (view.tag == null) background else ink
                val fill = if (view.tag == null) ink else if (view.tag == "soft") soft else Color.TRANSPARENT
                view.backgroundTintList = enabled(fill, disabled = if (view.tag == null) faint else fill)
                view.setTextColor(enabled(content, disabled = ink))
                view.iconTint = enabled(content, disabled = ink)
                view.rippleColor = ColorStateList.valueOf(ColorUtils.setAlphaComponent(content, 0x33))
            }
            is EditText -> {
                ViewCompat.setBackgroundTintList(view, ColorStateList.valueOf(soft))
                view.setTextColor(ink)
                view.setHintTextColor(ColorUtils.blendARGB(ink, soft, 0.35f))
            }
            is TextView -> {
                view.setTextColor(ink)
                view.compoundDrawableTintList = ColorStateList.valueOf(ink)
                when (view.tag) {
                    "soft" -> ViewCompat.setBackgroundTintList(view, ColorStateList.valueOf(soft))
                    "tab" -> ViewCompat.setBackgroundTintList(view, ColorStateList.valueOf(ink))
                }
            }
            is Slider -> {
                view.trackActiveTintList = ColorStateList.valueOf(ink)
                view.thumbTintList = ColorStateList.valueOf(ink)
                view.trackInactiveTintList = ColorStateList.valueOf(faint)
                view.haloTintList = ColorStateList.valueOf(faint)
            }
            is LinearProgressIndicator -> {
                view.setIndicatorColor(ink)
                view.trackColor = faint
            }
            is ImageView -> if (view.tag == "icon") view.imageTintList = ColorStateList.valueOf(ink)
            is ViewGroup -> {
                if (view.tag == "soft") ViewCompat.setBackgroundTintList(view, ColorStateList.valueOf(soft))
                for (i in 0 until view.childCount) paint(view.getChildAt(i))
            }
        }
    }

    private fun checked(on: Int, off: Int) =
        ColorStateList(arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()), intArrayOf(on, off))

    private fun enabled(color: Int, disabled: Int) =
        ColorStateList(arrayOf(intArrayOf(-android.R.attr.state_enabled), intArrayOf()), intArrayOf(disabled, color))

    companion object {
        val DEFAULT = PageColors(0xFFF3A99C.toInt(), 0xFF3D0D12.toInt())
        private const val BINS = 24

        fun from(bitmap: Bitmap): PageColors {
            val small = Bitmap.createScaledBitmap(bitmap, 24, 30, true)
            val pixels = IntArray(small.width * small.height)
            small.getPixels(pixels, 0, small.width, 0, 0, small.width, small.height)
            return from(pixels)
        }

        fun from(@ColorInt color: Int) = from(intArrayOf(color))

        /** Görselde en çok yer kaplayan canlı tonu bulur. */
        fun from(pixels: IntArray): PageColors {
            val weights = FloatArray(BINS)
            val hsv = FloatArray(3)
            for (pixel in pixels) {
                Color.colorToHSV(pixel, hsv)
                weights[(hsv[0] / 360 * BINS).toInt() % BINS] += hsv[1] * hsv[2]
            }
            val best = weights.indices.maxBy { weights[it] + (weights[(it + 1) % BINS] + weights[(it + BINS - 1) % BINS]) / 2 }
            val vividness = weights.sum() / pixels.size
            // Siyah, beyaz ve gri görseller nötr kalır
            val saturation = if (vividness < 0.05f) 0.08f else (vividness * 1.6f).coerceIn(0.7f, 0.85f)
            return tone((best + 0.5f) * 360 / BINS, saturation)
        }

        private fun tone(hue: Float, saturation: Float): PageColors {
            val background = ColorUtils.HSLToColor(floatArrayOf(hue, saturation, 0.79f))
            return PageColors(background, ColorUtils.HSLToColor(floatArrayOf(hue, saturation.coerceAtMost(0.65f), 0.13f)))
        }
    }
}
