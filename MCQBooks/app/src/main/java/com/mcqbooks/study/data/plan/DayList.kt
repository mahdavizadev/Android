package com.mcqbooks.study.data.plan

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/** The saved list of one study day. */
data class DayList(
    val day: Long,
    val items: List<PlanItem>,
    val extra: Int = 0,
    val skipped: Set<Long> = emptySet(),
)

/** A key that is unique across books. */
fun planKey(bookId: Long, questionId: String): String = "$bookId:$questionId"

fun PlanItem.reason(): String = when {
    kind == PlanKind.NEW -> "New"
    kind == PlanKind.MISTAKE && wrong >= LEECH_WRONG -> "Leech \u00d7$wrong"
    kind == PlanKind.MISTAKE && wrong > 0 -> "Mistake \u00d7$wrong"
    kind == PlanKind.MISTAKE -> "Guessed"
    kind == PlanKind.STARRED -> "Starred review"
    else -> "Old check"
}

fun encodeDay(list: DayList): String = buildJsonObject {
    put("day", list.day)
    put("extra", list.extra)
    put("skipped", JsonArray(list.skipped.map { JsonPrimitive(it) }))
    putJsonArray("items") {
        list.items.forEach {
            addJsonObject { put("b", it.bookId); put("q", it.questionId); put("k", it.kind.name); put("w", it.wrong) }
        }
    }
}.toString()

/** Null when the text is missing or unusable; the list is then made again. */
fun decodeDay(text: String?): DayList? = runCatching {
    val root = Json.parseToJsonElement(text!!).jsonObject
    fun JsonObject.text(key: String) = getValue(key).jsonPrimitive.content
    DayList(
        day = root.text("day").toLong(),
        extra = root.text("extra").toInt(),
        skipped = root.getValue("skipped").jsonArray.map { it.jsonPrimitive.content.toLong() }.toSet(),
        items = root.getValue("items").jsonArray.map {
            val item = it.jsonObject
            PlanItem(item.text("b").toLong(), item.text("q"), PlanKind.valueOf(item.text("k")), item.text("w").toInt())
        },
    )
}.getOrNull()

private val digits = Regex("\\d+")

/** Book names in the order a person expects: "2 ..." before "10 ...". */
val bookNameOrder: Comparator<String> = Comparator { a, b ->
    fun key(name: String) = digits.replace(name.lowercase()) { it.value.padStart(12, '0') }
    key(a).compareTo(key(b))
}
