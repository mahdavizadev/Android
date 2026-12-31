package com.mcqbooks.study.data.session

import com.mcqbooks.study.data.db.QuestionEntity
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive

enum class Parity { ALL, ODD, EVEN }

/** The study sheet's main choices. [FILTERS] is everything under "More filters". */
enum class StudyPick { FILTERS, STARRED, NOT_SEEN, RANDOM }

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
    val pick: StudyPick = StudyPick.FILTERS,
    /** Random picks one question in [divisor] of each chapter's non-starred ones. */
    val divisor: Int = 2,
    /** "More filters" only: leave out what was already answered this round. */
    val skipDone: Boolean = true,
) {
    val chaptersText: String get() = chaptersToText(chapters)

    fun key(): String =
        "c=$chaptersText;p=${parity.name};n=$stride;o=$residue;s=${starredOnly.bit()};u=${unseenOnly.bit()};r=${shuffled.bit()};d=${roundNumber.coerceAtLeast(1)};hf=${starHistoryFilter.name};hr=${starHistoryRound.coerceAtLeast(1)};hs=${starHistorySort.name}" + buildString {
            if (pick != StudyPick.FILTERS) append(";k=${pick.name}")
            if (pick == StudyPick.RANDOM) append(";x=$divisor")
            if (pick == StudyPick.FILTERS && !skipDone) append(";sd=0")
        }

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
                pick = StudyPick.entries.firstOrNull { it.name == values["k"] } ?: StudyPick.FILTERS,
                divisor = (values["x"]?.toIntOrNull() ?: 2).coerceIn(2, 4),
                skipDone = values["sd"] != "0",
            )
        }
    }
}

/** The "All" choice: every question of the selection, also those done this round. */
fun SessionOptions.allQuestions(): SessionOptions = SessionOptions(
    chapters = chapters,
    shuffled = shuffled,
    roundNumber = roundNumber,
    divisor = divisor,
    skipDone = false,
)

val SessionOptions.isAll: Boolean get() = this == allQuestions()

/** [saved] when it is a choice for exactly these chapters, else null. */
fun keptChoice(saved: String?, chapters: Set<Int>): String? =
    saved?.takeIf { SessionOptions.fromKey(it).chapters == chapters }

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

/** How many study sessions this question was answered in. Old rows may only carry the seen flag. */
val QuestionEntity.answeredCount: Int get() = maxOf(seenCount, if (seen) 1 else 0)

private val readingOrder = compareBy<QuestionEntity>({ it.chapter }, { it.number }, { it.position }, { it.questionId })

private fun inChapters(questions: List<QuestionEntity>, chapters: Set<Int>): List<QuestionEntity> =
    questions.filter { !it.removed && (chapters.isEmpty() || it.chapter in chapters) }

/** Starred questions not yet answered this round; once all are done, every starred one again. */
fun starredToStudy(questions: List<QuestionEntity>, chapters: Set<Int>, doneIds: Set<String>): List<QuestionEntity> {
    val starred = inChapters(questions, chapters).filter { it.starred }
    return starred.filter { it.questionId !in doneIds }.ifEmpty { starred }
}

fun notSeenQuestions(questions: List<QuestionEntity>, chapters: Set<Int>): List<QuestionEntity> =
    inChapters(questions, chapters).filter { it.answeredCount == 0 }

fun randomShare(size: Int, divisor: Int): Int = (size + divisor - 1) / divisor

/**
 * Chapter by chapter, one in [divisor] of the non-starred questions (rounded up), always the
 * least answered first and random among equals.
 */
fun randomQuestions(questions: List<QuestionEntity>, chapters: Set<Int>, divisor: Int, random: java.util.Random): List<QuestionEntity> =
    inChapters(questions, chapters)
        .filter { !it.starred }
        .sortedWith(readingOrder)
        .groupBy { it.chapter }
        .flatMap { (_, rows) ->
            rows.shuffled(random).sortedBy { it.answeredCount }.take(randomShare(rows.size, divisor))
        }

/** The question ids of a new session, in study order. The only source of the sheet's counts too. */
fun sessionIds(
    questions: List<QuestionEntity>,
    events: List<com.mcqbooks.study.data.db.StarEventEntity>,
    doneIds: Set<String>,
    options: SessionOptions,
    seed: Long,
): List<String> {
    val random = java.util.Random(seed)
    val picked = when (options.pick) {
        StudyPick.STARRED -> starredToStudy(questions, options.chapters, doneIds)
        StudyPick.NOT_SEEN -> notSeenQuestions(questions, options.chapters)
        StudyPick.RANDOM -> randomQuestions(questions, options.chapters, options.divisor, random)
        StudyPick.FILTERS -> {
            val matching = matchingQuestions(questions, options).map { it.questionId }.toHashSet()
            filterAndSortByStarHistory(questions, events, options.starHistoryFilter, options.starHistoryRound, options.starHistorySort)
                .filter { it.questionId in matching && (!options.skipDone || it.questionId !in doneIds) }
        }
    }
    val ordered = if (options.pick == StudyPick.FILTERS) picked else picked.sortedWith(readingOrder)
    val ids = ordered.map { it.questionId }
    return if (options.shuffled) ids.shuffled(random) else ids
}

data class Coverage(
    val total: Int,
    val neverSeen: Int,
    val starred: Int,
    val starredDone: Int,
    /** Non-starred questions answered 0, 1, 2 and 3 or more times. */
    val nonStarredByCount: List<Int>,
)

fun coverageOf(questions: List<QuestionEntity>, chapters: Set<Int>, doneIds: Set<String>): Coverage {
    val rows = inChapters(questions, chapters)
    val byCount = IntArray(4)
    rows.filter { !it.starred }.forEach { byCount[minOf(it.answeredCount, 3)]++ }
    val starred = rows.filter { it.starred }
    return Coverage(
        total = rows.size,
        neverSeen = rows.count { it.answeredCount == 0 },
        starred = starred.size,
        starredDone = starred.count { it.questionId in doneIds },
        nonStarredByCount = byCount.toList(),
    )
}

fun encodeIds(ids: List<String>): String = JsonArray(ids.map { JsonPrimitive(it) }).toString()

fun decodeIds(text: String): List<String> =
    runCatching { Json.parseToJsonElement(text).jsonArray.map { it.jsonPrimitive.content } }
        .getOrDefault(emptyList())
