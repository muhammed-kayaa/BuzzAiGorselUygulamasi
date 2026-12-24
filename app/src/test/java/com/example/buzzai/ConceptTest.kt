package com.example.buzzai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ConceptTest {
    @Test
    fun backgroundPrompts_doNotNameAProduct() {
        val products = listOf("product", "beverage", "strawberry", "coffee", "cup", "bottle", "water purification", "person")
        for (concept in Concept.entries.filter { it.mode == GenerationMode.BACKGROUND }) {
            for (word in products) assertTrue("${concept.title}: $word", !concept.prompt.contains(word, ignoreCase = true))
        }
    }

    @Test
    fun note_isAddedToPrompt() {
        assertEquals(Concept.MARBLE.prompt, Concept.MARBLE.promptWith("  "))
        assertEquals("green leaves. ${Concept.MARBLE.prompt}", Concept.MARBLE.promptWith(" green leaves "))
        assertEquals("green leaves", Concept.FREE.promptWith("green leaves"))
    }

    @Test
    fun savedConcept_isFoundByTitle() {
        assertEquals(Concept.NEON, Concept.fromTitle("Neon Işıklar"))
        assertEquals(Concept.FREE, Concept.fromTitle(null))
    }

    @Test
    fun fitSize_keepsWholePhotoInside() {
        val story = OutputFormat.STORY.size!!
        assertEquals(ImageSizing.Size(768, 768), ImageSizing.fitSize(2000, 2000, story))
        assertEquals(ImageSizing.Size(384, 1344), ImageSizing.fitSize(400, 1400, story))
    }

    @Test
    fun errors_areReadable() {
        assertEquals("Stability hesabında kredi kalmamış.", ImageGenerator.errorMessage(402, "{}"))
        assertTrue(ImageGenerator.errorMessage(403, "content_moderation").contains("güvenlik"))
    }
}
