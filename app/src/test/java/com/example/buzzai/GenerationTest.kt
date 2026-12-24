package com.example.buzzai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GenerationTest {
    @Test
    fun fitSize_keepsWholePhotoInside() {
        val story = OutputFormat.STORY.size!!
        assertEquals(ImageSizing.Size(768, 768), ImageSizing.fitSize(2000, 2000, story))
        assertEquals(ImageSizing.Size(384, 1344), ImageSizing.fitSize(400, 1400, story))
    }

    @Test
    fun unknownFormat_fallsBackToPost() {
        assertEquals(OutputFormat.STORY, OutputFormat.fromName("STORY"))
        assertEquals(OutputFormat.PORTRAIT, OutputFormat.fromName(null))
    }

    @Test
    fun errors_areReadable() {
        assertTrue(ServerSession.errorMessage("no_credits").contains("krediniz bitti"))
        assertTrue(ServerSession.errorMessage(null).isNotBlank())
    }
}
