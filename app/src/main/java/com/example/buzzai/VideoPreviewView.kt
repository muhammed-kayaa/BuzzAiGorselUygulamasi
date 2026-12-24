package com.example.buzzai

import android.content.Context
import android.graphics.Canvas
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import kotlin.math.min

/** Videoyu kaydetmeden önce canlı oynatır; dokununca baştan başlar. */
class VideoPreviewView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {

    private var startedAt = 0L

    var scene: VideoScene? = null
        set(value) {
            field = value
            restart()
        }

    init {
        setOnClickListener { restart() }
    }

    private fun restart() {
        startedAt = SystemClock.uptimeMillis()
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val scene = scene ?: return
        val time = SystemClock.uptimeMillis() - startedAt
        val scale = min(width / scene.width, height / scene.height)
        canvas.translate((width - scene.width * scale) / 2, (height - scene.height * scale) / 2)
        canvas.scale(scale, scale)
        canvas.clipRect(0f, 0f, scene.width, scene.height)
        scene.draw(canvas, time.coerceAtMost(scene.durationMs))

        if (time >= scene.durationMs + PAUSE_MS) startedAt = SystemClock.uptimeMillis()
        postInvalidateOnAnimation()
    }

    private companion object {
        const val PAUSE_MS = 700L
    }
}
