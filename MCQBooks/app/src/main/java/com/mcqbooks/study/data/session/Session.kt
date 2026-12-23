package com.mcqbooks.study.data.session

import com.mcqbooks.study.data.db.QuestionEntity
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive

enum class Parity { ALL, ODD, EVEN }

data class SessionOptions(
    val chapters: Set<Int> = emptySet(),
    val parity: Parity = Parity.ALL,
    val stride: Int = 1,
    val residue: Int = 0,
    val starredOnly: Boolean = false,
    val unseenOnly: Boolean = false,
    val shuffled: Boolean = false,
    val roundNumber: Int = 1,
    val starHistoryFilter: StarHistoryFilter = StarHistoryFilter.ALL,
    val starHistoryRound: Int = 1,
    val starHistorySort: StarHistorySort = StarHistorySort.BOOK_ORDER,
) {
    val chaptersText: String get() = chaptersToText(chapters)

    fun key(): String =
        "c=$chaptersText;p=${parity.name};n=$stride;o=$residue;s=${starredOnly.bit()};u=${unseenOnly.bit()};r=${shuffled.bit()};d=${roundNumber.coerceAtLeast(1)};hf=${starHistoryFilter.name};hr=${starHistoryRound.coerceAtLeast(1)};hs=${starHistorySort.name}"

    private fun Boolean.bit() = if (this) 1 else 0

    companion object {
        fun fromKey(key: String): SessionOptions {
            val values = key.split(';').associate { it.substringBefore('=') to it.substringAfter('=') }
            val parity = Parity.entries.firstOrNull { it.name == values["p"] } ?: Parity.ALL
            var stride = values["n"]?.toIntOrNull() ?: 1
            var residue = values["o"]?.toIntOrNull() ?: 0
            if (values["n"] == null) {
                when (parity) {
                    Parity.ALL -> { stride = 1; residue = 0 }
                    Parity.ODD -> { stride = 2; residue = 1 }
                    Parity.EVEN -> { stride = 2; residue = 0 }
                }
            }
            if (stride < 1) stride = 1
            if (residue < 0 || residue >= stride) residue = 0
            return SessionOptions(
                chapters = chaptersFromText(values["c"].orEmpty()),
                parity = parity,
                stride = stride,
                residue = residue,
                starredOnly = values["s"] == "1",
                unseenOnly = values["u"] == "1",
                shuffled = values["r"] == "1",
                roundNumber = (values["d"]?.toIntOrNull() ?: 1).coerceAtLeast(1),
                starHistoryFilter = StarHistoryFilter.entries.firstOrNull { it.name == values["hf"] } ?: StarHistoryFilter.ALL,
                starHistoryRound = (values["hr"]?.toIntOrNull() ?: 1).coerceAtLeast(1),
                starHistorySort = StarHistorySort.entries.firstOrNull { it.name == values["hs"] } ?: StarHistorySort.BOOK_ORDER,
            )
        }
    }
}

fun chaptersToText(chapters: Set<Int>): String = chapters.sorted().joinToString(",")

fun chaptersFromText(text: String): Set<Int> =
    text.split(',').mapNotNull { it.toIntOrNull() }.toSet()

fun matchesStride(number: Int, options: SessionOptions): Boolean {
    if (number <= 0) return options.stride == 1
    if (options.stride <= 1) {
        return when (options.parity) {
            Parity.ALL -> true
            Parity.ODD -> number % 2 == 1
            Parity.EVEN -> number % 2 == 0
        }
    }
    val mod = number % options.stride
    return if (options.residue == 0) mod == 0 else mod == options.residue
}

fun matchingQuestions(questions: List<QuestionEntity>, options: SessionOptions): List<QuestionEntity> =
    questions
        .filter { q ->
            !q.removed &&
                (options.chapters.isEmpty() || q.chapter in options.chapters) &&
                matchesStride(q.number, options) &&
                (!options.starredOnly || q.starred) &&
                (!options.unseenOnly || !q.seen)
        }
        .sortedWith(compareBy<QuestionEntity>({ it.chapter }, { it.number }, { it.position }))

fun buildSession(questions: List<QuestionEntity>, options: SessionOptions, seed: Long): List<String> {
    val ids = matchingQuestions(questions, options).map { it.questionId }
    return if (options.shuffled) ids.shuffled(java.util.Random(seed)) else ids
}

fun resumeIndex(ids: List<String>, savedId: String?, savedIndex: Int): Int {
    val found = ids.indexOf(savedId)
    return if (found >= 0) found else savedIndex.coerceIn(0, maxOf(0, ids.size - 1))
}

fun newRound(questions: List<QuestionEntity>, chapters: Set<Int>): List<QuestionEntity> =
    questions
        .filter { it.seen && (chapters.isEmpty() || it.chapter in chapters) }
        .map { it.copy(seen = false) }

fun clearedStars(questions: List<QuestionEntity>, chapters: Set<Int>): List<QuestionEntity> =
    questions
        .filter { it.starred && (chapters.isEmpty() || it.chapter in chapters) }
        .map { it.copy(starred = false) }

data class ChapterStats(val chapter: Int, val total: Int, val starred: Int, val seen: Int)

fun statsOf(chapter: Int, questions: List<QuestionEntity>) = ChapterStats(
    chapter = chapter,
    total = questions.size,
    starred = questions.count { it.starred },
    seen = questions.count { it.seen },
)

fun chapterStats(questions: List<QuestionEntity>): List<ChapterStats> =
    questions.filter { !it.removed }
        .groupBy { it.chapter }
        .map { (chapter, list) -> statsOf(chapter, list) }
        .sortedBy { it.chapter }

fun studyRecommendation(questions: List<QuestionEntity>, stride: Int, chapters: Set<Int> = emptySet()): String? {
    if (stride <= 1) return null
    val pool = questions.filter {
        !it.removed && !it.starred && it.number > 0 &&
            (chapters.isEmpty() || it.chapter in chapters)
    }
    if (pool.size < stride * 2) return null
    data class G(val r: Int, val visits: Int, val size: Int)
    val groups = (0 until stride).map { r ->
        val list = pool.filter { q ->
            val mod = q.number % stride
            if (r == 0) mod == 0 else mod == r
        }
        G(r, list.sumOf { maxOf(it.seenCount, if (it.seen) 1 else 0) }, list.size)
    }.filter { it.size > 0 }
    if (groups.size < 2) return null
    val avg = groups.map { it.visits.toDouble() / it.size }.average()
    val most = groups.maxBy { it.visits.toDouble() / it.size }
    val least = groups.minBy { it.visits.toDouble() / it.size }
    val mostRate = most.visits.toDouble() / most.size
    val leastRate = least.visits.toDouble() / least.size
    if (mostRate < avg * 1.25 || mostRate - leastRate < 0.4) return null
    fun label(r: Int): String = if (stride == 2) {
        if (r == 0) "even (2 of 1:2)" else "odd (1 of 1:2)"
    } else {
        "group ${r + 1} of 1:$stride"
    }
    return "You've studied ${label(most.r)} more than ${label(least.r)}. Next time try ${label(least.r)}."
}

fun encodeIds(ids: List<String>): String = JsonArray(ids.map { JsonPrimitive(it) }).toString()

fun decodeIds(text: String): List<String> =
    runCatching { Json.parseToJsonElement(text).jsonArray.map { it.jsonPrimitive.content } }
        .getOrDefault(emptyList())
