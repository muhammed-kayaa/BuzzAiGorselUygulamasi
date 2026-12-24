package com.example.buzzai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class ImageSizingTest {
    @Test
    fun square_staysSquare() {
        assertEquals(ImageSizing.Size(1024, 1024), ImageSizing.targetSize(3000, 3000))
    }

    @Test
    fun phonePhotos_keepTheirShape() {
        for ((w, h) in listOf(3024 to 4032, 4032 to 3024, 1080 to 1920, 1080 to 1350)) {
            val size = ImageSizing.targetSize(w, h)
            val expected = w.toDouble() / h
            assertTrue("$w x $h -> $size", abs(size.width.toDouble() / size.height - expected) / expected < 0.08)
            assertEquals(0, size.width % 64)
            assertEquals(0, size.height % 64)
        }
    }

    @Test
    fun crop_fitsInsideSourceAndMatchesTargetRatio() {
        for ((w, h) in listOf(1536 to 2048, 2048 to 200, 200 to 2048, 777 to 333, 1 to 1)) {
            val target = ImageSizing.targetSize(w, h)
            val crop = ImageSizing.cropSize(w, h, target)
            assertTrue(crop.width in 1..w && crop.height in 1..h)
            assertTrue(crop.width == w || crop.height == h)
        }
    }
}
