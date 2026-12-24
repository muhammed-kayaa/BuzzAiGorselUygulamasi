package com.example.buzzai

import android.graphics.Bitmap
import android.graphics.Canvas
import android.media.MediaCodec
import android.media.MediaCodecInfo.CodecCapabilities
import android.media.MediaFormat
import android.media.MediaMuxer
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLExt
import android.opengl.GLES20
import android.opengl.GLUtils
import android.util.Size
import android.view.Surface
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.min
import kotlin.math.roundToInt

/** Sahneyi telefonun kendi video kodlayıcısıyla sessiz bir MP4 dosyasına yazar. */
class VideoEncoder(private val scene: VideoScene) {

    /** Uzun sürer, arka planda çağrılmalı. [onProgress] 0-100 verir; hata fırlatırsa kayıt durur. */
    fun encode(output: File, onProgress: (Int) -> Unit) {
        val codec = MediaCodec.createEncoderByType(MIME)
        var muxer: MediaMuxer? = null
        var target: FrameTarget? = null
        try {
            val size = chooseSize(codec)
            codec.configure(formatFor(size), null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            target = FrameTarget(codec.createInputSurface(), size)
            codec.start()
            muxer = MediaMuxer(output.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

            val writer = Writer(codec, muxer)
            val bitmap = Bitmap.createBitmap(size.width, size.height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            canvas.scale(size.width / scene.width, size.height / scene.height)

            val frames = (scene.durationMs * FPS / 1000).toInt()
            for (frame in 0 until frames) {
                onProgress(frame * 100 / frames)
                scene.draw(canvas, frame * 1000L / FPS)
                target.show(bitmap, frame * 1_000_000_000L / FPS)
                writer.drain(untilEnd = false)
            }
            codec.signalEndOfInputStream()
            writer.drain(untilEnd = true)
            muxer.stop()
            onProgress(100)
        } finally {
            target?.release()
            runCatching { codec.stop() }
            codec.release()
            runCatching { muxer?.release() }
        }
    }

    /** Instagram için 1080 piksel; telefon desteklemiyorsa 720. */
    private fun chooseSize(codec: MediaCodec): Size {
        val capabilities = codec.codecInfo.getCapabilitiesForType(MIME).videoCapabilities
        for (shortSide in listOf(1080, 720, 480)) {
            val scale = min(shortSide / min(scene.width, scene.height), shortSide * 16 / 9f / maxOf(scene.width, scene.height))
            val size = Size(
                align(scene.width * scale, capabilities.widthAlignment),
                align(scene.height * scale, capabilities.heightAlignment)
            )
            if (capabilities.isSizeSupported(size.width, size.height)) return size
        }
        throw IOException("Bu telefon video kaydını desteklemiyor")
    }

    private fun align(value: Float, alignment: Int): Int {
        val step = maxOf(2, alignment)
        return (value / step).roundToInt() * step
    }

    private fun formatFor(size: Size) = MediaFormat.createVideoFormat(MIME, size.width, size.height).apply {
        setInteger(MediaFormat.KEY_COLOR_FORMAT, CodecCapabilities.COLOR_FormatSurface)
        setInteger(MediaFormat.KEY_BIT_RATE, (size.width * size.height * FPS * BITS_PER_PIXEL).toInt())
        setInteger(MediaFormat.KEY_FRAME_RATE, FPS)
        setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
    }

    /** Kodlanan parçaları dosyaya aktarır. */
    private class Writer(private val codec: MediaCodec, private val muxer: MediaMuxer) {
        private val info = MediaCodec.BufferInfo()
        private var track = -1

        fun drain(untilEnd: Boolean) {
            var idleTurns = 0
            while (true) {
                val index = codec.dequeueOutputBuffer(info, if (untilEnd) WAIT_US else 0)
                when {
                    index == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                        if (!untilEnd) return
                        if (++idleTurns > MAX_IDLE_TURNS) throw IOException("Video tamamlanamadı")
                    }
                    index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        track = muxer.addTrack(codec.outputFormat)
                        muxer.start()
                    }
                    index >= 0 -> {
                        idleTurns = 0
                        // Yapılandırma verisi zaten addTrack ile yazıldı
                        val isConfig = info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0
                        if (info.size > 0 && !isConfig) muxer.writeSampleData(track, codec.getOutputBuffer(index)!!, info)
                        codec.releaseOutputBuffer(index, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
                    }
                }
            }
        }
    }

    /** Bitmap'i, zamanını belirterek kodlayıcının yüzeyine çizer. */
    private class FrameTarget(private val surface: Surface, size: Size) {
        private val display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        private val context: android.opengl.EGLContext
        private val eglSurface: android.opengl.EGLSurface

        init {
            val version = IntArray(2)
            check(EGL14.eglInitialize(display, version, 0, version, 1)) { "EGL başlatılamadı" }
            val configs = arrayOfNulls<EGLConfig>(1)
            val count = IntArray(1)
            val wanted = intArrayOf(
                EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8,
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                EGL_RECORDABLE_ANDROID, 1, EGL14.EGL_NONE
            )
            EGL14.eglChooseConfig(display, wanted, 0, configs, 0, 1, count, 0)
            check(count[0] > 0) { "Uygun ekran ayarı yok" }
            context = EGL14.eglCreateContext(
                display, configs[0], EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0
            )
            eglSurface = EGL14.eglCreateWindowSurface(display, configs[0], surface, intArrayOf(EGL14.EGL_NONE), 0)
            check(EGL14.eglMakeCurrent(display, eglSurface, eglSurface, context)) { "Kayıt yüzeyi açılamadı" }

            GLES20.glViewport(0, 0, size.width, size.height)
            val program = GLES20.glCreateProgram()
            for ((type, code) in listOf(GLES20.GL_VERTEX_SHADER to VERTEX, GLES20.GL_FRAGMENT_SHADER to FRAGMENT)) {
                val shader = GLES20.glCreateShader(type)
                GLES20.glShaderSource(shader, code)
                GLES20.glCompileShader(shader)
                GLES20.glAttachShader(program, shader)
            }
            GLES20.glLinkProgram(program)
            val linked = IntArray(1)
            GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, linked, 0)
            check(linked[0] == GLES20.GL_TRUE) { GLES20.glGetProgramInfoLog(program) }
            GLES20.glUseProgram(program)

            val corners = ByteBuffer.allocateDirect(8 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
            corners.put(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)).position(0)
            val position = GLES20.glGetAttribLocation(program, "position")
            GLES20.glEnableVertexAttribArray(position)
            GLES20.glVertexAttribPointer(position, 2, GLES20.GL_FLOAT, false, 0, corners)

            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, IntArray(1).also { GLES20.glGenTextures(1, it, 0) }[0])
            // Ölçüsü ikinin katı olmayan görseller için bu ayarlar şart
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        }

        fun show(bitmap: Bitmap, timeNs: Long) {
            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bitmap, 0)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
            EGLExt.eglPresentationTimeANDROID(display, eglSurface, timeNs)
            if (!EGL14.eglSwapBuffers(display, eglSurface)) throw IOException("Kare kaydedilemedi")
        }

        fun release() {
            EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            EGL14.eglDestroySurface(display, eglSurface)
            EGL14.eglDestroyContext(display, context)
            EGL14.eglReleaseThread()
            surface.release()
        }
    }

    private companion object {
        const val MIME = MediaFormat.MIMETYPE_VIDEO_AVC
        const val FPS = 30
        const val BITS_PER_PIXEL = 0.13f
        const val WAIT_US = 10_000L
        const val MAX_IDLE_TURNS = 1000
        const val EGL_RECORDABLE_ANDROID = 0x3142

        const val VERTEX = """
            attribute vec2 position;
            varying vec2 point;
            void main() {
                point = vec2(position.x + 1.0, 1.0 - position.y) / 2.0;
                gl_Position = vec4(position, 0.0, 1.0);
            }"""
        const val FRAGMENT = """
            precision mediump float;
            varying highp vec2 point;
            uniform sampler2D image;
            void main() { gl_FragColor = texture2D(image, point); }"""
    }
}
