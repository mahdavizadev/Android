package com.mcqbooks.study.data.repo

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Text-book manual expected counts are stored in the otherwise-unused pagesJson column. */
fun manualExpectedCountsFromMetadata(text: String): Map<Int, Int?> {
    val root = runCatching { Json.parseToJsonElement(text) as? JsonObject }.getOrNull() ?: return emptyMap()
    val values = root["_manual_expected_counts"] as? JsonObject ?: return emptyMap()
    return values.mapNotNull { (key, value) ->
        val chapter = key.toIntOrNull()?.takeIf { it > 0 } ?: return@mapNotNull null
        val count = if (value is JsonNull) null else (value as? JsonPrimitive)?.content?.toIntOrNull()?.takeIf { it >= 0 }
        if (value !is JsonNull && count == null) null else chapter to count
    }.toMap()
}

fun withManualExpectedCountMetadata(chapter: Int, value: Int?, existing: String = "[]"): String {
    val counts = manualExpectedCountsFromMetadata(existing).toMutableMap()
    counts[chapter] = value?.coerceAtLeast(0)
    return buildJsonObject {
        put("_manual_expected_counts", buildJsonObject {
            counts.toSortedMap().forEach { (number, count) ->
                if (count == null) put(number.toString(), JsonNull) else put(number.toString(), count)
            }
        })
    }.toString()
}
