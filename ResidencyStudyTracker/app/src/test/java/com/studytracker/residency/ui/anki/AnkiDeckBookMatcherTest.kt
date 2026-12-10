package com.studytracker.residency.ui.anki

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AnkiDeckBookMatcherTest {
    @Test
    fun matchesBookNameInsideAnkiHierarchy() {
        assertEquals(
            "Pulmonology",
            AnkiDeckBookMatcher.inferBook(
                "Residency::Pulmonology::Lectures",
                listOf("Pulmonology", "Cardiology")
            )
        )
    }

    @Test
    fun matchesConfiguredAliasToCanonicalBook() {
        assertEquals(
            "Pulmonology",
            AnkiDeckBookMatcher.inferBook(
                "Pulmo::Review",
                listOf("Pulmonology", "Cardiology"),
                mapOf("Pulmo" to "Pulmonology")
            )
        )
    }

    @Test
    fun leavesAmbiguousDeckUnmapped() {
        assertNull(
            AnkiDeckBookMatcher.inferBook(
                "GI and OB",
                listOf("Gastroenterology", "Obstetrics"),
                mapOf("GI" to "Gastroenterology", "OB" to "Obstetrics")
            )
        )
    }

    @Test
    fun rejectsUnknownManualBookAndAcceptsCanonicalOrAlias() {
        val books = listOf("Pulmonology", "Cardiology")
        val aliases = mapOf("Pulmo" to "Pulmonology")
        assertNull(AnkiDeckBookMatcher.resolveBookName("Pulmology", books, aliases))
        assertEquals("Pulmonology", AnkiDeckBookMatcher.resolveBookName("Pulmo", books, aliases))
        assertEquals("Cardiology", AnkiDeckBookMatcher.resolveBookName(" cardiology ", books, aliases))
    }
}
