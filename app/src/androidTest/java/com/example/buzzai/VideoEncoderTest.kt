package com.example.buzzai

import android.graphics.Bitmap
import android.graphics.Color
import android.media.MediaMetadataRetriever
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Gerçek video kodlayıcısı gerektirir, bu yüzden telefonda veya emülatörde çalışır. */
@RunWith(AndroidJUnit4::class)
class VideoEncoderTest {

    @Test
    fun encodesPlayableVideo() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val photo = Bitmap.createBitmap(768, 1344, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
        val renderer = DesignRenderer(photo, null, BrandKit(), DesignSpec(), context)
        val file = File(context.cacheDir, "test.mp4")
        var progress = 0

        VideoEncoder(VideoScene(renderer, Motion.PAN, 1000)).encode(file) { progress = it }

        assertEquals(100, progress)
        val video = MediaMetadataRetriever().apply { setDataSource(file.path) }
        assertTrue(video.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)!!.toInt() in 900..1100)
        val frame = video.getFrameAtTime(500_000)!!
        assertEquals(768f / 1344, frame.width.toFloat() / frame.height, 0.01f)
        val pixel = frame.getPixel(frame.width / 2, frame.height / 2)
        assertTrue("Renk bozuldu", Color.red(pixel) > 200 && Color.green(pixel) < 60 && Color.blue(pixel) < 60)
        file.delete()
    }
}
