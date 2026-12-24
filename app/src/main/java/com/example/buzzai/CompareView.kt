package com.example.buzzai

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.FrameLayout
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

    /** Çizginin yeri: 0 sol, 1 sağ. */
    var position = 0.5f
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

    private fun update() {
        before?.visibility = if (isComparing) VISIBLE else GONE
        before?.clipBounds = Rect(0, 0, (width * position).toInt(), height)
        invalidate()
    }

    override fun dispatchDraw(canvas: Canvas) {
        super.dispatchDraw(canvas)
        if (!isComparing) return
        val x = width * position
        canvas.drawLine(x, 0f, x, height.toFloat(), linePaint)
        canvas.drawCircle(x, height / 2f, 12 * density, linePaint)

        val margin = 12 * density
        val baseline = height - margin
        canvas.drawText("Önce", margin, baseline, labelPaint)
        canvas.drawText("Sonra", width - margin - labelPaint.measureText("Sonra"), baseline, labelPaint)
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
        position = (x / width).coerceIn(0f, 1f)
        update()
    }
}
