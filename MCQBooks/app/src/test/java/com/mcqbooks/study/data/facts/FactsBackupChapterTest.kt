package com.mcqbooks.study.data.facts

import com.mcqbooks.study.data.db.FactEntity
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.*
import org.junit.Test

class FactsBackupChapterTest {
    private fun fact() = FactEntity(
        "id-1", "Book", "Topic", 3, "متن", 2, "other", "", "", "", "",
        true, false, null, null, """{"text":"edited"}""", true, 12L, 99L,
    )

    @Test fun backupRoundTripKeepsChapterAndTitle() {
        val original = fact().copy(chapter = 8, chapterTitle = "Respiratory")
        val restored = parseFactFromBackup(factToBackupJson(original))
        assertEquals(8, restored.chapter)
        assertEquals("Respiratory", restored.chapterTitle)
        assertEquals(original.id, restored.id)
        assertEquals(original.overridesJson, restored.overridesJson)
        assertTrue(restored.deleted)
    }

    @Test fun oldBackupWithoutChapterFieldsRestoresToChapterZero() {
        val oldJson = JsonObject(factToBackupJson(fact()).toMutableMap().apply {
            remove("chapter")
            remove("chapterTitle")
        })
        val restored = parseFactFromBackup(oldJson)
        assertEquals(0, restored.chapter)
        assertEquals("", restored.chapterTitle)
    }
}
