package com.mcqbooks.study.data.plan

import java.time.LocalDate

/** The daily plan rules in plain Kotlin: no Android and no database. Days are study days (see studyDay). */

enum class PlanKind { NEW, MISTAKE, STARRED, OLD }
enum class PlanOrder { MIXED, REVIEW_FIRST, NEW_FIRST }
enum class PlanParity { ALL, ODD, EVEN }

const val MAX_REVIEW_PERCENT = 49
const val LEECH_WRONG = 5
private const val LEARNED_STREAK = 3
private const val LEECH_GAP = 7
private const val EXAM_COPY_CHAPTER = 999
private val STARRED_GAPS = intArrayOf(1, 3, 7, 16, 35)
private val OLD_GAPS = intArrayOf(30, 30, 90)

data class PlanBook(val bookId: Long, val share: Int = 1, val chapters: Set<Int> = emptySet(), val on: Boolean = true)

data class PlanSettings(
    /** Books in the plan, in order. */
    val books: List<PlanBook>,
    val perDay: Int = 100,
    /** When set, the number per day is worked out from this date. */
    val finishDay: Long? = null,
    val reviewPercent: Int = 30,
    /** Parts of the review. A part that is off has weight 0. */
    val mistakeWeight: Int = 15,
    val starredWeight: Int = 12,
    val oldWeight: Int = 3,
    val booksAtOnce: Int = 1,
    val parity: PlanParity = PlanParity.ALL,
    val starredNewOnly: Boolean = false,
    val finishChapter: Boolean = false,
    val order: PlanOrder = PlanOrder.MIXED,
    /** Week days as 1 (Monday) to 7 (Sunday). */
    val restDays: Set<Int> = emptySet(),
    val lightDays: Set<Int> = emptySet(),
    val lightPercent: Int = 50,
    val examDay: Long? = null,
)

/** One question that is not removed. [lastDay] is null when it was never answered. */
data class PlanQuestion(
    val bookId: Long,
    val questionId: String,
    val chapter: Int,
    val number: Int,
    val position: Int,
    val starred: Boolean,
    /** Answered at least once, in any round. */
    val seen: Boolean,
    val lastDay: Long? = null,
    val wrong: Int = 0,
    val streak: Int = 0,
    val lastGuessed: Boolean = false,
    /** Seen or starred before the app saved results: no history yet. */
    val oldData: Boolean = false,
)

data class PlanItem(val bookId: Long, val questionId: String, val kind: PlanKind, val wrong: Int = 0)

fun isMistake(q: PlanQuestion): Boolean = (q.wrong > 0 || q.lastGuessed) && q.streak < LEARNED_STREAK

fun isLeech(q: PlanQuestion): Boolean = q.wrong >= LEECH_WRONG && q.streak < LEARNED_STREAK

/** The day a seen question is due again. Worked out each time, so a new or removed star counts at once. */
fun dueDay(q: PlanQuestion, today: Long, examDay: Long?): Long {
    // Seen before the app kept a date (old data, exam copies): due now.
    val last = q.lastDay ?: return today
    val gaps = if (q.starred || isMistake(q)) STARRED_GAPS else OLD_GAPS
    var gap = gaps[q.streak.coerceIn(0, gaps.lastIndex)]
    if (isLeech(q)) gap = maxOf(gap, LEECH_GAP)
    if (examDay != null && examDay > today) gap = minOf(gap.toLong(), maxOf(1L, (examDay - today) / 3)).toInt()
    // A leech still waits a week, even close to the exam.
    if (isLeech(q)) gap = maxOf(gap, LEECH_GAP)
    return last + gap
}

private fun weekDay(day: Long): Int = LocalDate.ofEpochDay(day).dayOfWeek.value

private fun dayWeight(day: Long, s: PlanSettings): Double = when (weekDay(day)) {
    in s.restDays -> 0.0
    in s.lightDays -> s.lightPercent.coerceIn(0, 100) / 100.0
    else -> 1.0
}

private fun canBeNew(q: PlanQuestion, s: PlanSettings, book: PlanBook): Boolean =
    !q.seen && q.lastDay == null && q.chapter != EXAM_COPY_CHAPTER &&
        (book.chapters.isEmpty() || q.chapter in book.chapters) &&
        (!s.starredNewOnly || q.starred) &&
        when (s.parity) {
            PlanParity.ALL -> true
            PlanParity.ODD -> q.number % 2 == 1
            PlanParity.EVEN -> q.number % 2 == 0
        }

private val bookOrder = compareBy<PlanQuestion>({ it.chapter }, { it.number }, { it.position }, { it.questionId })

/** New questions still to do, per plan book, each list in chapter and number order. */
fun newQueues(questions: List<PlanQuestion>, s: PlanSettings): List<Pair<PlanBook, List<PlanQuestion>>> {
    val byBook = questions.groupBy { it.bookId }
    return s.books.filter { it.on }.map { book ->
        book to byBook[book.bookId].orEmpty().filter { canBeNew(it, s, book) }.sortedWith(bookOrder)
    }.filter { it.second.isNotEmpty() }
}

/** How many questions a full study day holds. */
fun fullDaySize(remainingNew: Int, s: PlanSettings, today: Long): Int {
    // After the finish date there are no days left to share over, so use the number per day.
    val finish = s.finishDay?.takeIf { it >= today } ?: return s.perDay.coerceAtLeast(0)
    var days = 0.0
    var day = today
    while (day <= finish && day - today < 3_650) {
        days += dayWeight(day, s)
        day++
    }
    val newPerDay = kotlin.math.ceil(remainingNew / maxOf(days, 1.0)).toInt()
    val review = s.reviewPercent.coerceIn(0, MAX_REVIEW_PERCENT)
    // Never smaller than a normal day of review once everything new is done.
    return if (remainingNew == 0) s.perDay else (newPerDay * 100 + 99 - review) / (100 - review)
}

/** The day the last new question will be done, or null when the plan adds none per day. */
fun forecastFinishDay(remainingNew: Int, s: PlanSettings, today: Long): Long? {
    if (remainingNew <= 0) return today
    val review = s.reviewPercent.coerceIn(0, MAX_REVIEW_PERCENT)
    val newPerDay = fullDaySize(remainingNew, s, today) * (100 - review) / 100.0
    if (newPerDay <= 0.0 || s.restDays.size >= 7) return null
    var left = remainingNew.toDouble()
    var day = today
    while (day - today < 3_650) {
        left -= newPerDay * dayWeight(day, s)
        if (left <= 0.0) return day
        day++
    }
    return null
}

private fun takeNew(
    queues: List<Pair<PlanBook, List<PlanQuestion>>>,
    wanted: Int,
    s: PlanSettings,
): List<PlanQuestion> {
    if (wanted <= 0 || queues.isEmpty()) return emptyList()
    val atOnce = s.booksAtOnce.coerceIn(1, 3)
    val active = queues.take(atOnce)
    val shares = active.map { it.first.share.coerceAtLeast(1) }
    val counts = IntArray(active.size) { minOf(wanted * shares[it] / shares.sum(), active[it].second.size) }
    // Rounding rest, and what a short book could not give, goes to the active books in order.
    var left = wanted - counts.sum()
    for (i in active.indices) {
        val extra = minOf(left, active[i].second.size - counts[i])
        counts[i] += extra
        left -= extra
    }
    val parts = active.indices.map { i ->
        var n = counts[i]
        val list = active[i].second
        if (s.finishChapter && n > 0) while (n < list.size && list[n].chapter == list[n - 1].chapter) n++
        list.take(n)
    }.toMutableList()
    // When the active books run out, the next books in order continue.
    var rest = wanted - parts.sumOf { it.size }
    for ((_, list) in queues.drop(atOnce)) {
        if (rest <= 0) break
        var n = minOf(rest, list.size)
        if (s.finishChapter && n > 0) while (n < list.size && list[n].chapter == list[n - 1].chapter) n++
        parts += list.take(n)
        rest -= n
    }
    return parts.flatten()
}

private fun split(total: Int, weights: List<Int>): IntArray {
    val sum = weights.sum()
    if (sum <= 0) return IntArray(weights.size)
    val result = IntArray(weights.size) { total * weights[it] / sum }
    var left = total - result.sum()
    var i = 0
    while (left > 0) {
        val index = i++ % weights.size
        if (weights[index] > 0) { result[index]++; left-- }
    }
    return result
}

/**
 * Today's list. Nothing is carried over from earlier days: what did not fit simply stays due.
 * [extra] is the "more" / "fewer" change, [skipped] the books left out today.
 */
fun planDay(
    questions: List<PlanQuestion>,
    s: PlanSettings,
    today: Long,
    extra: Int = 0,
    skipped: Set<Long> = emptySet(),
): List<PlanItem> {
    val weight = dayWeight(today, s)
    // "More" on a rest day still gives questions.
    if (weight == 0.0 && extra <= 0) return emptyList()
    val inPlan = s.books.filter { it.on }.map { it.bookId }.toSet() - skipped
    val pool = questions.filter { it.bookId in inPlan }
    val queues = newQueues(pool, s)
    val remainingNew = newQueues(questions, s).sumOf { it.second.size }
    val total = (kotlin.math.round(fullDaySize(remainingNew, s, today) * weight).toInt() + extra).coerceAtLeast(0)
    val reviewRoom = total * s.reviewPercent.coerceIn(0, MAX_REVIEW_PERCENT) / 100
    val (mistakeRoom, starredRoom, oldRoom) = split(reviewRoom, listOf(s.mistakeWeight, s.starredWeight, s.oldWeight)).toList()

    val due = pool.filter { (it.seen || it.lastDay != null || (it.starred && it.chapter == EXAM_COPY_CHAPTER)) && dueDay(it, today, s.examDay) <= today }
    val mostImportant = compareByDescending<PlanQuestion> { it.starred && it.wrong >= 2 }
        .thenByDescending { it.wrong }
        .thenBy { dueDay(it, today, s.examDay) }
        .thenBy { (it.bookId.toString() + it.questionId).hashCode() }
    val mistakes = due.filter { isMistake(it) }.sortedWith(mostImportant).take(mistakeRoom)
    val taken = mistakes.toHashSet()
    // Starred: ones with a real due date first; old data (no date) follows in a fixed mixed order.
    val starred = due.filter { it.starred && it !in taken }
        .sortedWith(
            compareByDescending<PlanQuestion> { isMistake(it) }
                .thenBy { it.lastDay == null }
                .thenBy { dueDay(it, today, s.examDay) }
                .thenBy { (it.bookId.toString() + it.questionId).hashCode() },
        )
    // Gentle start: old data gets about a third of the places (more when little else is due),
    // so a big old pile never pushes newly answered questions out of their schedule.
    val (backlog, tracked) = starred.partition { it.oldData }
    val fromBacklog = backlog.take(maxOf(starredRoom / 3, starredRoom - tracked.size))
    val starredPick = tracked.take(starredRoom - fromBacklog.size) + fromBacklog
    val old = due.filter { !it.starred && !isMistake(it) && it.chapter != EXAM_COPY_CHAPTER }
        .sortedWith(
            compareBy<PlanQuestion> { it.lastDay ?: Long.MIN_VALUE }
                .thenBy { (it.bookId.toString() + it.questionId + today).hashCode() },
        ).take(oldRoom)

    var review = mistakes.map { PlanItem(it.bookId, it.questionId, PlanKind.MISTAKE, it.wrong) } +
        starredPick.map { PlanItem(it.bookId, it.questionId, PlanKind.STARRED, it.wrong) } +
        old.map { PlanItem(it.bookId, it.questionId, PlanKind.OLD, it.wrong) }
    val fresh = takeNew(queues, total - review.size, s).map { PlanItem(it.bookId, it.questionId, PlanKind.NEW) }
    // While new questions remain, review is never the bigger part of a day.
    if (fresh.isNotEmpty() && review.size > fresh.size) review = review.take(fresh.size)
    return arrange(fresh, review, s.order)
}

private fun arrange(fresh: List<PlanItem>, review: List<PlanItem>, order: PlanOrder): List<PlanItem> = when (order) {
    PlanOrder.NEW_FIRST -> fresh + review
    PlanOrder.REVIEW_FIRST -> review + fresh
    PlanOrder.MIXED -> {
        // New questions keep their order; review is spread evenly between them.
        val result = ArrayList<PlanItem>(fresh.size + review.size)
        var r = 0
        fresh.forEachIndexed { index, item ->
            result += item
            while (r < review.size && (r + 1) * fresh.size <= (index + 1) * review.size) result += review[r++]
        }
        result += review.drop(r)
        result
    }
}
