package com.example.buzzai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.ColorUtils
import com.google.gson.annotations.SerializedName
import kotlin.math.max
import kotlin.math.min

/** Hazır yazı düzenleri. */
enum class DesignTemplate(val hasText: Boolean, val hasBadge: Boolean = false, val hasPrice: Boolean = false, val tag: String? = null) {
    CAMPAIGN(hasText = true, hasBadge = true),
    PRICE(hasText = true, hasPrice = true),
    NEW_PRODUCT(hasText = true, tag = "YENİ"),
    /** Sadece logo ve iletişim. */
    SIGNATURE(hasText = false)
}

/** Yazının tasarımdaki yeri ve görünüşü. Ajans her tasarım için panelden seçer. */
data class TextStyle(
    @SerializedName("position") val position: String = "bottom",
    @SerializedName("align") val align: String = "left",
    @SerializedName("font") val font: String = "strong",
    @SerializedName("tone") val tone: String = "light"
)

data class DesignSpec(
    val template: DesignTemplate = DesignTemplate.CAMPAIGN,
    val title: String = "",
    val subtitle: String = "",
    val discount: String = "",
    val price: String = "",
    val oldPrice: String = "",
    val style: TextStyle = TextStyle()
) {
    companion object {
        /** "1250" → "1.250 TL"; harf veya simge yazıldıysa olduğu gibi kalır. */
        fun formatPrice(input: String): String {
            val text = input.trim()
            val match = Regex("""(\d+)([.,]\d{1,2})?""").matchEntire(text) ?: return if (text.matches(Regex("""[\d.,]+"""))) "$text TL" else text
            val whole = match.groupValues[1].reversed().chunked(3).joinToString(".").reversed()
            return whole + match.groupValues[2].replace('.', ',') + " TL"
        }

        /** "30" → "%30"; başka bir şey yazıldıysa olduğu gibi kalır. */
        fun formatDiscount(input: String): String {
            val text = input.trim()
            return if (text.matches(Regex("""\d{1,3}"""))) "%$text" else text
        }
    }
}

/**
 * Yazı, fiyat ve logoyu görselin üstüne çizer. Bütün ölçüler görselin boyuna göredir;
 * bu yüzden küçük önizleme ile tam boy çıktı birebir aynı görünür.
 */
class DesignRenderer(
    private val source: Bitmap,
    private val logo: Bitmap?,
    private val brand: BrandKit,
    private val spec: DesignSpec,
    /** Yalnızca "modern" yazı tipi için gerekir. */
    context: Context
) {

    val width = source.width.toFloat()
    val height = source.height.toFloat()
    private val unit = min(width, height) / 100
    private val margin = 6 * unit

    // Story'de üstte profil adı, altta mesaj kutusu görselin üstüne biner
    private val isStory = width / height < 0.65f
    private val top = if (isStory) height * 0.12f else margin
    private val bottom = height - if (isStory) height * 0.14f else margin

    private val textOnTop = spec.style.position == "top"
    private val centered = spec.style.align == "center"
    private val isDarkText = spec.style.tone == "dark"
    private val ink = if (isDarkText) 0xFF171717.toInt() else Color.WHITE
    private val shadeColor = if (isDarkText) 0xB3FFFFFF.toInt() else 0xB3000000.toInt()

    private val titleFont: Typeface
    private val bodyFont: Typeface

    init {
        when (spec.style.font) {
            "modern" -> {
                titleFont = ResourcesCompat.getFont(context, R.font.bricolage_extrabold) ?: BLACK
                bodyFont = ResourcesCompat.getFont(context, R.font.bricolage_medium) ?: MEDIUM
            }
            "elegant" -> {
                titleFont = Typeface.create(Typeface.SERIF, Typeface.BOLD)
                bodyFont = Typeface.SERIF
            }
            else -> {
                titleFont = BLACK
                bodyFont = MEDIUM
            }
        }
    }

    private val onBrand = textColorOn(brand.color)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)

    /** Tasarımın parçası; videoda sırayla belirir. */
    class Layer(val kind: Kind, val centerX: Float, val centerY: Float, val draw: (Canvas) -> Unit) {
        enum class Kind { LOGO, SHADE, TEXT, BADGE }
    }

    /** Alttan üste çizim sırasıyla; yazılar yukarıdan aşağıya. Bir kez ölçülür, her karede yeniden kullanılır. */
    val layers: List<Layer> by lazy {
        buildList {
            addTexts()
            addLogo()
            if (spec.template.hasBadge) addBadge(DesignSpec.formatDiscount(spec.discount))
        }
    }

    fun render(): Bitmap {
        val result = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        drawPhoto(canvas)
        layers.forEach { it.draw(canvas) }
        return result
    }

    fun drawPhoto(canvas: Canvas) = canvas.drawBitmap(source, 0f, 0f, photoPaint)

    private fun MutableList<Layer>.addTexts() {
        val texts = buildList {
            if (spec.template.hasText && spec.title.isNotBlank()) {
                spec.template.tag?.let { add(pill(it, 4.2f, struck = null)) }
                add(text(spec.title, 10f, minSize = 5.5f, maxLines = 3, font = titleFont))
            }
            if (spec.template.hasText && spec.subtitle.isNotBlank()) add(text(spec.subtitle, 4.8f, minSize = 3.8f, maxLines = 2, font = bodyFont))
            if (spec.template.hasPrice && spec.price.isNotBlank()) {
                add(pill(DesignSpec.formatPrice(spec.price), 8f, struck = DesignSpec.formatPrice(spec.oldPrice)))
            }
        }
        val contact = if (brand.contactLine.isEmpty()) emptyList() else listOf(text(brand.contactLine, 3.8f, minSize = 2.6f, maxLines = 1, font = bodyFont))

        if (textOnTop) {
            stack(texts, top)
            stack(contact, bottom - heightOf(contact))
        } else {
            stack(texts + contact, bottom - heightOf(texts + contact))
        }
    }

    private fun heightOf(blocks: List<Block>) = blocks.sumOf { it.height.toDouble() }.toFloat() + BLOCK_GAP * unit * max(0, blocks.size - 1)

    /** Blokları alt alta dizer; arkasına görselin yakın kenarından yayılan gölge koyar. */
    private fun MutableList<Layer>.stack(blocks: List<Block>, start: Float) {
        if (blocks.isEmpty()) return
        val end = start + heightOf(blocks)
        val clear = ColorUtils.setAlphaComponent(shadeColor, 0)
        val shade = Paint()
        val area: RectF
        if (start < height / 2 && textOnTop) {
            area = RectF(0f, 0f, width, min(height, end + 16 * unit))
            shade.shader = LinearGradient(0f, end - 6 * unit, 0f, area.bottom, shadeColor, clear, Shader.TileMode.CLAMP)
        } else {
            area = RectF(0f, max(0f, start - 16 * unit), width, height)
            shade.shader = LinearGradient(0f, area.top, 0f, start + 6 * unit, clear, shadeColor, Shader.TileMode.CLAMP)
        }
        add(Layer(Layer.Kind.SHADE, width / 2, height / 2) { it.drawRect(area, shade) })

        var y = start
        for (block in blocks) {
            val blockTop = y
            add(Layer(Layer.Kind.TEXT, width / 2, blockTop + block.height / 2) { block.draw(it, blockTop) })
            y += block.height + BLOCK_GAP * unit
        }
    }

    /** Yazı üstteyken logo ve indirim rozeti alta iner, iletişim satırının üstünde durur. */
    private fun cornerTop(itemHeight: Float) =
        if (textOnTop) bottom - itemHeight - (if (brand.contactLine.isEmpty()) 0f else 7 * unit) else top

    private fun startX(itemWidth: Float) = if (centered) (width - itemWidth) / 2 else margin

    private class Block(val height: Float, val draw: (Canvas, Float) -> Unit)

    private fun text(value: String, size: Float, minSize: Float, maxLines: Int, font: Typeface): Block {
        val paint = textPaint(size, ink, font)
        val available = (width - 2 * margin).toInt()
        val value = value.trim()
        var layout = layout(value, paint, available, maxLines)
        // Sığmıyorsa veya bir kelime bölünüyorsa yazıyı küçült
        while (paint.textSize > minSize * unit && (layout.lineCount > maxLines || longestWord(value, paint) > available)) {
            paint.textSize -= 0.25f * unit
            layout = layout(value, paint, available, maxLines)
        }
        val fitted = StaticLayout.Builder.obtain(value, 0, value.length, paint, available)
            .setAlignment(if (centered) Layout.Alignment.ALIGN_CENTER else Layout.Alignment.ALIGN_NORMAL)
            .setMaxLines(maxLines).setEllipsize(TextUtils.TruncateAt.END).setIncludePad(false).build()
        return Block(fitted.height.toFloat()) { canvas, y ->
            canvas.save()
            canvas.translate(margin, y)
            fitted.draw(canvas)
            canvas.restore()
        }
    }

    private fun layout(value: String, paint: TextPaint, available: Int, maxLines: Int): Layout =
        StaticLayout.Builder.obtain(value, 0, value.length, paint, available).setIncludePad(false).setMaxLines(maxLines + 1).build()

    private fun longestWord(value: String, paint: TextPaint) = value.split(Regex("\\s+")).maxOf { paint.measureText(it) }

    /** Marka renginde etiket; istenirse yanında üstü çizili eski fiyat. */
    private fun pill(value: String, size: Float, struck: String?): Block {
        val paint = textPaint(size, onBrand, titleFont)
        val oldPaint = textPaint(size * 0.6f, ink, bodyFont).apply { isStrikeThruText = true }
        val padding = size * 0.5f * unit
        val oldWidth = if (struck.isNullOrEmpty()) 0f else oldPaint.measureText(struck) + 3 * unit
        val total = paint.measureText(value) + 2 * padding + oldWidth
        val shrink = min(1f, (width - 2 * margin) / total)
        paint.textSize *= shrink
        oldPaint.textSize *= shrink

        val height = size * 1.6f * unit * shrink
        return Block(height) { canvas, y ->
            val left = startX(total * shrink)
            val box = RectF(left, y, left + paint.measureText(value) + 2 * padding * shrink, y + height)
            fill.color = brand.color
            canvas.drawRoundRect(box, height * 0.3f, height * 0.3f, fill)
            canvas.drawText(value, box.left + padding * shrink, baseline(box.centerY(), paint), paint)
            if (!struck.isNullOrEmpty()) canvas.drawText(struck, box.right + 3 * unit * shrink, baseline(box.centerY(), oldPaint), oldPaint)
        }
    }

    /** Logo her zeminde okunsun diye beyaz kart üstünde; logo yoksa işletme adı yazılır. */
    private fun MutableList<Layer>.addLogo() {
        val padding = 1.8f * unit
        if (logo != null) {
            val scale = min(26 * unit / logo.width, 13 * unit / logo.height)
            val boxWidth = logo.width * scale + 2 * padding
            val boxHeight = logo.height * scale + 2 * padding
            val left = startX(boxWidth)
            val y = cornerTop(boxHeight)
            val box = RectF(left, y, left + boxWidth, y + boxHeight)
            val inner = RectF(box).apply { inset(padding, padding) }
            add(Layer(Layer.Kind.LOGO, box.centerX(), box.centerY()) { canvas ->
                fill.color = 0xF2FFFFFF.toInt()
                canvas.drawRoundRect(box, 2.5f * unit, 2.5f * unit, fill)
                canvas.drawBitmap(logo, null, inner, photoPaint)
            })
        } else if (brand.name.isNotBlank()) {
            val paint = textPaint(4.6f, onBrand, titleFont)
            // Sağdaki indirim rozetine değmesin; ortalıysa iki yandan pay bırakılır
            val available = width - 2 * margin - 2 * padding - if (!spec.template.hasBadge) 0f else if (centered) 60 * unit else 30 * unit
            val name = TextUtils.ellipsize(brand.name.trim(), paint, available, TextUtils.TruncateAt.END).toString()
            val boxWidth = paint.measureText(name) + 2 * padding
            val left = startX(boxWidth)
            val y = cornerTop(8 * unit)
            val box = RectF(left, y, left + boxWidth, y + 8 * unit)
            add(Layer(Layer.Kind.LOGO, box.centerX(), box.centerY()) { canvas ->
                fill.color = brand.color
                canvas.drawRoundRect(box, 2 * unit, 2 * unit, fill)
                canvas.drawText(name, box.left + padding, baseline(box.centerY(), paint), paint)
            })
        }
    }

    private fun MutableList<Layer>.addBadge(value: String) {
        if (value.isEmpty()) return
        val radius = 13 * unit
        val x = width - margin - radius
        val y = cornerTop(2 * radius) + radius
        val paint = textPaint(10f, onBrand, titleFont).apply { textAlign = Paint.Align.CENTER }
        paint.textSize *= min(1f, 1.6f * radius / paint.measureText(value))
        val small = textPaint(3.6f, onBrand, titleFont).apply { textAlign = Paint.Align.CENTER }
        add(Layer(Layer.Kind.BADGE, x, y) { canvas ->
            fill.color = brand.color
            canvas.drawCircle(x, y, radius, fill)
            if (value.startsWith("%")) {
                canvas.drawText(value, x, baseline(y - 2 * unit, paint), paint)
                canvas.drawText("İNDİRİM", x, baseline(y + 5.5f * unit, small), small)
            } else {
                canvas.drawText(value, x, baseline(y, paint), paint)
            }
        })
    }

    private fun textPaint(size: Float, textColor: Int, font: Typeface) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size * unit
        color = textColor
        typeface = font
    }

    private fun baseline(centerY: Float, paint: Paint) = centerY - (paint.ascent() + paint.descent()) / 2

    companion object {
        private val photoPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        private val BLACK = Typeface.create("sans-serif-black", Typeface.NORMAL)
        private val MEDIUM = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        private const val BLOCK_GAP = 2.4f

        /** Zemin üstünde daha okunaklı olan siyah veya beyaz. */
        fun textColorOn(background: Int): Int {
            val solid = ColorUtils.setAlphaComponent(background, 255)
            return if (ColorUtils.calculateContrast(Color.WHITE, solid) >= 3) Color.WHITE else Color.BLACK
        }
    }
}
