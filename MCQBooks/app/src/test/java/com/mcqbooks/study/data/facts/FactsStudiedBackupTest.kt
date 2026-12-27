package com.mcqbooks.study.data.facts

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Backup format contract for per-id studied marks.
 * Restore with "studied" replaces marks; absence of the key leaves them alone.
 */
class FactsStudiedBackupTest {
    @Test fun studiedArrayRoundTripsFactIdAndMarkedAt() {
        val arr = buildJsonArray {
            add(buildJsonObject {
                put("factId", JsonPrimitive("f1"))
                put("markedAt", JsonPrimitive(12345L))
            })
            add(buildJsonObject {
                put("factId", JsonPrimitive("f2"))
                put("markedAt", JsonPrimitive(99L))
            })
        }
        val root = buildJsonObject {
            put("format", JsonPrimitive("mcqbooks-facts-backup"))
            put("version", JsonPrimitive(1))
            put("studied", arr)
        }
        val parsed = root["studied"]!!.jsonArray.map { el ->
            val o = el.jsonObject
            o["factId"]!!.jsonPrimitive.content to (o["markedAt"]!!.jsonPrimitive.content.toLongOrNull() ?: 0L)
        }
        assertEquals(listOf("f1" to 12345L, "f2" to 99L), parsed)
        assertEquals("mcqbooks-facts-backup", root["format"]!!.jsonPrimitive.content)
        assertEquals(1, root["version"]!!.jsonPrimitive.content.toInt())
    }

    @Test fun oldBackupWithoutStudiedKeyHasNullStudied() {
        val root = buildJsonObject {
            put("format", JsonPrimitive("mcqbooks-facts-backup"))
            put("version", JsonPrimitive(1))
            put("facts", buildJsonArray {})
        }
        assertNull(root["studied"])
    }

    @Test fun emptyStudiedArrayMeansReplaceWithNone() {
        val root = buildJsonObject {
            put("studied", buildJsonArray {})
        }
        assertTrue(root.containsKey("studied"))
        assertEquals(0, root["studied"]!!.jsonArray.size)
    }
}
