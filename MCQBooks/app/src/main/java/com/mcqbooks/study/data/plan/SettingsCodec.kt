package com.mcqbooks.study.data.plan

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/** Books are written as [ref] gives them: the id on this phone, the name in a backup file. */
fun encodeSettings(s: PlanSettings, ref: (Long) -> String?): String = buildJsonObject {
    put("perDay", s.perDay)
    s.finishDay?.let { put("finishDay", it) }
    put("reviewPercent", s.reviewPercent)
    put("mistakes", s.mistakeWeight)
    put("starred", s.starredWeight)
    put("old", s.oldWeight)
    put("booksAtOnce", s.booksAtOnce)
    put("parity", s.parity.name)
    put("starredNewOnly", s.starredNewOnly)
    put("finishChapter", s.finishChapter)
    put("order", s.order.name)
    put("restDays", JsonArray(s.restDays.sorted().map { JsonPrimitive(it) }))
    put("lightDays", JsonArray(s.lightDays.sorted().map { JsonPrimitive(it) }))
    s.examDay?.let { put("examDay", it) }
    putJsonArray("books") {
        s.books.forEach { book ->
            val name = ref(book.bookId) ?: return@forEach
            addJsonObject {
                put("book", name); put("share", book.share); put("on", book.on)
                put("chapters", JsonArray(book.chapters.sorted().map { JsonPrimitive(it) }))
            }
        }
    }
}.toString()

/**
 * [allBooks] are the books on the phone in name order. Saved books keep their order; unknown ones
 * are left out and new ones are added at the end. Missing or broken values take the defaults.
 */
fun decodeSettings(text: String?, allBooks: List<Long>, find: (String) -> Long?): PlanSettings {
    val defaults = PlanSettings(allBooks.map { PlanBook(it) })
    val root = text?.let { runCatching { Json.parseToJsonElement(it) as JsonObject }.getOrNull() } ?: return defaults
    fun JsonObject.text(key: String) = (this[key] as? JsonPrimitive)?.content
    fun int(key: String, default: Int) = root.text(key)?.toIntOrNull() ?: default
    fun numbers(o: JsonObject, key: String) =
        (o[key] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.content?.toIntOrNull() }?.toSet().orEmpty()
    val saved = (root["books"] as? JsonArray).orEmpty().mapNotNull { element ->
        val o = element as? JsonObject ?: return@mapNotNull null
        val id = o.text("book")?.let(find)?.takeIf { it in allBooks } ?: return@mapNotNull null
        PlanBook(id, o.text("share")?.toIntOrNull()?.coerceIn(1, 9) ?: 1, numbers(o, "chapters"), o.text("on") != "false")
    }.distinctBy { it.bookId }
    val known = saved.map { it.bookId }.toSet()
    return PlanSettings(
        books = saved + allBooks.filter { it !in known }.map { PlanBook(it) },
        perDay = int("perDay", defaults.perDay).coerceIn(10, 500),
        finishDay = root.text("finishDay")?.toLongOrNull(),
        reviewPercent = int("reviewPercent", defaults.reviewPercent).coerceIn(0, MAX_REVIEW_PERCENT),
        mistakeWeight = int("mistakes", defaults.mistakeWeight).coerceIn(0, 50),
        starredWeight = int("starred", defaults.starredWeight).coerceIn(0, 50),
        oldWeight = int("old", defaults.oldWeight).coerceIn(0, 50),
        booksAtOnce = int("booksAtOnce", 1).coerceIn(1, 3),
        parity = PlanParity.entries.firstOrNull { it.name == root.text("parity") } ?: PlanParity.ALL,
        starredNewOnly = root.text("starredNewOnly") == "true",
        finishChapter = root.text("finishChapter") == "true",
        order = PlanOrder.entries.firstOrNull { it.name == root.text("order") } ?: PlanOrder.MIXED,
        restDays = numbers(root, "restDays"),
        lightDays = numbers(root, "lightDays"),
        examDay = root.text("examDay")?.toLongOrNull(),
    )
}
