package com.example.buzzai

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.FrameLayout
import android.widget.ImageView
import kotlin.math.abs

/**
 * Önce/sonra karşılaştırması. İlk çocuk "sonra", ikinci çocuk "önce" görselidir;
 * parmakla kaydırılan çizginin solunda "önce" görünür.
 */
class CompareView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : FrameLayout(context, attrs) {

    /** Kapalıyken sadece "sonra" görünür. */
    var isComparing = false
        set(value) {
            field = value
            update()
        }

    /** Çizginin görseldeki yeri: 0 sol, 1 sağ. Bitmiş tasarımın tamamı görünerek açılır. */
    var position = 0f
        private set

    private val density = resources.displayMetrics.density
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private var downX = 0f
    private var downY = 0f

    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        strokeWidth = 3 * density
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 13 * resources.displayMetrics.density * resources.configuration.fontScale
        setShadowLayer(4 * density, 0f, 0f, Color.BLACK)
    }

    private val before: View? get() = getChildAt(1)

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        update()
    }

    /** Görselin ekranda kapladığı alan; kenarlardaki boşluğa çizgi çekilmez. */
    private fun picture(): RectF {
        val image = getChildAt(0) as? ImageView
        val drawable = image?.drawable ?: return RectF(0f, 0f, width.toFloat(), height.toFloat())
        return RectF(0f, 0f, drawable.intrinsicWidth.toFloat(), drawable.intrinsicHeight.toFloat()).also { image.imageMatrix.mapRect(it) }
    }

    private fun lineX() = picture().let { it.left + it.width() * position }

    private fun update() {
        before?.visibility = if (isComparing) VISIBLE else GONE
        before?.clipBounds = Rect(0, 0, lineX().toInt(), height)
        invalidate()
    }

    override fun dispatchDraw(canvas: Canvas) {
        super.dispatchDraw(canvas)
        if (!isComparing) return
        val picture = picture()
        val x = lineX()
        canvas.drawLine(x, picture.top, x, picture.bottom, linePaint)
        canvas.drawCircle(x, picture.centerY(), 12 * density, linePaint)

        // Yazı, ancak kendi tarafı yeterince açılınca görünür; tasarımın üstünü boşuna kapatmaz
        val margin = 12 * density
        val label = labelPaint.measureText("Önce")
        if (x - picture.left > label + 2 * margin) canvas.drawText("Önce", x - margin - label, picture.bottom - margin, labelPaint)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!isComparing) return super.onTouchEvent(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = abs(event.x - downX)
                // Yatay kaydırmada sayfa kaymasın; dikeyde sayfa normal çalışsın
                if (dx > touchSlop && dx > abs(event.y - downY)) parent.requestDisallowInterceptTouchEvent(true)
                moveTo(event.x)
            }
            MotionEvent.ACTION_UP -> moveTo(event.x)
        }
        return true
    }

    private fun moveTo(x: Float) {
        val picture = picture()
        position = ((x - picture.left) / picture.width()).coerceIn(0f, 1f)
        update()
    }
}
