package com.example.buzzai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ConceptTest {
    @Test
    fun backgroundPrompts_doNotNameAProduct() {
        val products = listOf("product", "beverage", "drink", "speaker", "cream", "perfume", "jar", "cup", "bottle", "water purification", "person")
        for (concept in Concept.entries) {
            for (word in products) assertTrue("${concept.title}: $word", !concept.prompt.contains(word, ignoreCase = true))
        }
    }

    @Test
    fun note_isAddedToPrompt() {
        assertEquals(Concept.NEON.prompt, Concept.NEON.promptWith("  "))
        assertEquals("green leaves. ${Concept.NEON.prompt}", Concept.NEON.promptWith(" green leaves "))
    }

    @Test
    fun savedConcept_isFoundByTitle() {
        assertEquals(Concept.NEON, Concept.fromTitle("Neon gece"))
        assertEquals(Concept.STRAWBERRY, Concept.fromTitle("kaldırılmış konsept"))
    }

    @Test
    fun library_showsConceptsUntilDesignsArrive() {
        assertEquals(Concept.entries.size, LibraryState().posters.size)
        val design = Design("1", "Yaz", "Kafe", "/v1/images/1", true)
        assertEquals(listOf(design), LibraryState(listOf(design)).posters.map { it.design })
    }

    @Test
    fun fitSize_keepsWholePhotoInside() {
        val story = OutputFormat.STORY.size!!
        assertEquals(ImageSizing.Size(768, 768), ImageSizing.fitSize(2000, 2000, story))
        assertEquals(ImageSizing.Size(384, 1344), ImageSizing.fitSize(400, 1400, story))
    }

    @Test
    fun errors_areReadable() {
        assertTrue(ServerSession.errorMessage("no_credits").contains("krediniz bitti"))
        assertTrue(ServerSession.errorMessage(null).isNotBlank())
    }
}
