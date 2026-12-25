package com.mcqbooks.study.data.facts

import org.junit.Assert.*
import org.junit.Test
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.util.Base64

class FactsImportParserTest {
    private fun record(id: String, text: String = "fact", stars: Int = 2, type: String = "other") =
        """{"id":"$id","book":"Book A","topic":"Topic A","page":3,"text":"$text","stars":$stars,"type":"$type","drugs":"","table":"","row":"","col":"","final70":false,"mine":false}"""
    private fun file(vararg records: String, remove: String = "") =
        """{"format":"mcqbooks-facts","version":1,"facts":[${records.joinToString(",")}]$remove}"""

    @Test fun sampleContainsEightFactsAndOneSixCellTable() {
        val sample = javaClass.getResource("/facts_sample.json")!!.readText()
        val parsed = FactsImportParser.parse(listOf(sample))
        assertEquals(8, parsed.facts.size)
        assertEquals(6, parsed.facts.count { it.table == "SIADH vs CSW" })
        assertEquals(setOf("test-001", "test-002", "test-003", "test-004", "test-005", "test-006", "test-007", "test-008"), parsed.facts.map { it.id }.toSet())
    }

    @Test fun severalFilesAreValidatedTogetherAndRemoveIdsAreCollected() {
        val one = file(record("a"), remove = ",\"remove\":[\"gone\"]")
        val two = file(record("b"))
        val parsed = FactsImportParser.parse(listOf(one, two))
        assertEquals(listOf("a", "b"), parsed.facts.map { it.id })
        assertEquals(setOf("gone"), parsed.removeIds)
    }

    @Test fun invalidLaterFileRejectsTheWholeBatch() {
        val valid = file(record("a"))
        val invalid = file(record("b", stars = 4))
        val error = runCatching { FactsImportParser.parse(listOf(valid, invalid)) }.exceptionOrNull()
        assertTrue(error?.message?.contains("record 1") == true)
    }

    @Test fun duplicateIdsAcrossSelectedFilesAreRejected() {
        val error = runCatching { FactsImportParser.parse(listOf(file(record("same")), file(record("same")))) }.exceptionOrNull()
        assertTrue(error?.message?.contains("duplicate id") == true)
    }

    @Test fun tableCoordinatesMustBeAllPresentOrAllEmpty() {
        val bad = record("a").replace("\"table\":\"\"", "\"table\":\"T\"")
        assertTrue(runCatching { FactsImportParser.parse(listOf(file(bad))) }.isFailure)
    }

    @Test fun imageMustBeBase64Jpeg() {
        val jpeg = Base64.getEncoder().encodeToString(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xD9.toByte()))
        val good = record("a").replace("\"final70\":false", "\"final70\":false,\"image\":\"$jpeg\"")
        assertNotNull(FactsImportParser.parse(listOf(file(good))).facts.single().image)
        val bad = record("b").replace("\"final70\":false", "\"final70\":false,\"image\":\"bm90anBlZw==\"")
        assertTrue(runCatching { FactsImportParser.parse(listOf(file(bad))) }.isFailure)
    }

    @Test fun invalidFieldTypeIdentifiesTheExactRecord() {
        val bad = record("a").replace("\"text\":\"fact\"", "\"text\":[\"not\",\"text\"]")
        val error = runCatching { FactsImportParser.parse(listOf(file(record("ok"), bad))) }.exceptionOrNull()
        assertTrue(error?.message?.contains("File 1, record 2") == true)
    }

    @Test fun requiredBooleansMustBePresentAndBoolean() {
        val missing = record("a").replace(",\"final70\":false", "")
        val error = runCatching { FactsImportParser.parse(listOf(file(missing))) }.exceptionOrNull()
        assertTrue(error?.message?.contains("record 1") == true)
    }

    @Test fun reimportUpdatesSourceButPreservesOverridesAndDeletedState() {
        val imported = ImportedFact("x", "Book", "Topic", 1, "new source", 3, "number", "", "", "", "", false, false, 0, null)
        val old = imported.toEntity(8, 10).copy(text = "old source", overridesJson = "{\"text\":\"my wording\"}", deleted = true)
        val merged = mergeImportedFact(old, imported, 9, 20)
        assertEquals(FactMergeKind.UPDATED, merged.kind)
        assertEquals("new source", merged.fact.text)
        assertEquals("{\"text\":\"my wording\"}", merged.fact.overridesJson)
        assertTrue(merged.fact.deleted)
        assertTrue(merged.keptUserChanges)
    }

    @Test fun reimportNeverOverwritesFactsWrittenByTheUser() {
        val old = ImportedFact("mine-1", "Book", "Topic", 1, "mine", 2, "other", "", "", "", "", false, true, null, null).toEntity(1, 1)
        val incoming = ImportedFact("mine-1", "Book", "Topic", 1, "external", 3, "drug", "x", "", "", "", true, false, null, null)
        val merged = mergeImportedFact(old, incoming, 2, 2)
        assertEquals(FactMergeKind.UNCHANGED, merged.kind)
        assertEquals("mine", merged.fact.text)
    }

    @Test fun importRemoveKeepsFactsWithAnyPersonalOverrideIncludingFinal70() {
        val base = ImportedFact("x", "Book", "Topic", 1, "source", 2, "other", "", "", "", "", false, false, null, null).toEntity(1, 1)
        assertFalse(shouldKeepFactOnImportRemoval(base))
        assertTrue(shouldKeepFactOnImportRemoval(base.copy(overridesJson = """{"final70":true}""")))
        assertTrue(shouldKeepFactOnImportRemoval(base.copy(overridesJson = """{"text":"edited"}""")))
        assertTrue(shouldKeepFactOnImportRemoval(base.copy(mine = true)))
    }

    @Test fun editingOneFieldRemovesEqualToImportedOverridesAndPreservesOtherOverrides() {
        val base = ImportedFact("x", "Book", "Topic", 1, "source", 2, "other", "drug", "", "", "", false, false, null, null).toEntity(1, 1)
        val edited = base.copy(overridesJson = """{"text":"old edit","stars":3,"type":"drug","drugs":"old drug","final70":true}""")
        val json = kotlinx.serialization.json.Json.parseToJsonElement(
            normalizedFactOverrides(edited, "source", 3, "other", "new drug")
        ).jsonObject
        assertFalse(json.containsKey("text"))
        assertEquals(3, json.getValue("stars").jsonPrimitive.content.toInt())
        assertFalse(json.containsKey("type"))
        assertEquals("new drug", json.getValue("drugs").jsonPrimitive.content)
        assertEquals("true", json.getValue("final70").jsonPrimitive.content)
    }

    @Test fun editedFactGetsAChoiceWhenTheFileChangesTextOrFinal70() {
        val imported = ImportedFact("edited-1", "Book", "Topic", 1, "new source text", 2, "other", "", "", "", "", true, false, null, null)
        val mine = imported.toEntity(1, 1).copy(
            overridesJson = """{"text":"my saved wording","final70":false}"""
        )
        val conflict = factsImportConflict(mine, imported)!!
        assertEquals("my saved wording", conflict.mineText)
        assertFalse(conflict.mineFinal70)
        assertEquals("new source text", conflict.fileText)
        assertTrue(conflict.fileFinal70)
        assertFalse(conflict.fileRemoved)
        assertEquals("edited-1", conflict.id)
    }

    @Test fun editedFactListedForRemovalGetsAChoiceAndDefaultsToKeepingMine() {
        val base = ImportedFact("edited-remove", "Book", "Topic", 1, "source", 2, "other", "", "", "", "", false, false, null, null)
            .toEntity(1, 1)
        val mine = base.copy(overridesJson = """{"text":"my wording"}""")
        assertNull(factsImportConflict(base, null))
        val conflict = factsImportConflict(mine, null)!!
        assertEquals("my wording", conflict.mineText)
        assertEquals("remove", conflict.fileText)
        assertTrue(conflict.fileRemoved)
    }


    @Test fun lastTodayReviewRoundTripsAllRangesTopicOrderAndCurrentPosition() {
        val saved = LastFactsReview(
            "Book B", "Topic 2", 10, 20,
            ranges = listOf(LastFactsRange("Book A", 1, 5), LastFactsRange("Book B", 10, 20)),
            topics = listOf(LastFactsTopic("Book A", "Topic 1"), LastFactsTopic("Book B", "Topic 2", 8), LastFactsTopic("Book B", "Topic 3", 9)),
            topicIndex = 1,
            chapter = 8,
        )
        val restored = decodeLastFactsReview(encodeLastFactsReview(saved))!!
        assertEquals(saved, restored)
        assertEquals(saved.topics[restored.topicIndex], LastFactsTopic(restored.book, restored.topic, restored.chapter))
    }

    @Test fun oldTodayReviewPreferencesKeepAllRangesAndTopicOrder() {
        val legacy = """{"ranges":[{"book":"A","from":1,"to":4},{"book":"B","from":8,"to":12}],"topics":[{"book":"A","topic":"One"},{"book":"B","topic":"Two"}],"index":1}"""
        val restored = decodeLastFactsReview(legacy)!!
        assertEquals(listOf(LastFactsRange("A", 1, 4), LastFactsRange("B", 8, 12)), restored.ranges)
        assertEquals(listOf(LastFactsTopic("A", "One"), LastFactsTopic("B", "Two")), restored.topics)
        assertEquals(1, restored.topicIndex)
        assertEquals("B", restored.book)
        assertEquals("Two", restored.topic)
        assertEquals(8, restored.fromPage)
        assertEquals(12, restored.toPage)
    }
    @Test fun chapterFieldsImportAndOldFilesDefaultToChapterZero() {
        val chapterRecord = record("chaptered").replace("\"final70\":false", "\"final70\":false,\"chapter\":8,\"chapterTitle\":\"Respiratory\"")
        val chapter = FactsImportParser.parse(listOf(file(chapterRecord))).facts.single()
        assertEquals(8, chapter.chapter)
        assertEquals("Respiratory", chapter.chapterTitle)

        val legacy = FactsImportParser.parse(listOf(file(record("legacy")))).facts.single()
        assertEquals(0, legacy.chapter)
        assertEquals("", legacy.chapterTitle)
    }

    @Test fun reimportOfSameIdsUpdatesChapterWithoutCreatingNewFactsAndKeepsUserState() {
        val original = ImportedFact("stable-id", "Book", "Topic", 1, "source", 2, "other", "", "", "", "", false, false, null, null)
            .toEntity(4, 10).copy(overridesJson = """{"text":"my edit","final70":true}""", deleted = true)
        val incoming = ImportedFact("stable-id", "Book", "Topic", 1, "updated source", 2, "other", "", "", "", "", false, false, null, null, 8, "Respiratory")
        val merged = mergeImportedFact(original, incoming, 99, 20)
        assertEquals(FactMergeKind.UPDATED, merged.kind)
        assertEquals("stable-id", merged.fact.id)
        assertEquals(4L, merged.fact.sortOrder)
        assertEquals(8, merged.fact.chapter)
        assertEquals("Respiratory", merged.fact.chapterTitle)
        assertEquals("""{"text":"my edit","final70":true}""", merged.fact.overridesJson)
        assertTrue(merged.fact.deleted)
    }

    @Test fun reimportTopicSplitCopiesCompletionToEveryChapterContainingOldIds() {
        val oldOne = ImportedFact("one", "Book", "Topic", 1, "one", 2, "other", "", "", "", "", false, false, null, null).toEntity(1, 1)
        val oldTwo = ImportedFact("two", "Book", "Topic", 2, "two", 2, "other", "", "", "", "", false, false, null, null).toEntity(2, 1)
        val oldFacts = listOf(oldOne, oldTwo).associateBy { it.id }
        val incoming = listOf(
            ImportedFact("one", "Book", "Topic", 1, "one", 2, "other", "", "", "", "", false, false, null, null, 8, "Respiratory"),
            ImportedFact("two", "Book", "Topic", 2, "two", 2, "other", "", "", "", "", false, false, null, null, 9, "Cardiology"),
        )
        assertEquals(setOf(8, 9), importedChaptersForTopic(oldFacts, incoming, "Book", "Topic"))
    }

}
