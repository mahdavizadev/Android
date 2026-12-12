package com.studytracker.residency.domain

import kotlin.math.floor
import kotlin.math.max

sealed interface DayTarget {
    data class Reading(
        val group: GroupId,
        val pages: Double,
        val perBlock: Double,
        val pagesLeft: Int,
        val daysLeft: Int,
        val carryoverPages: Int = 0
    ) : DayTarget

    data class MockDay(val n: Int) : DayTarget
    data class Buffer(val group: GroupId, val daysLeft: Int) : DayTarget
    data class Overrun(val group: GroupId, val pagesMissing: Int) : DayTarget
    object Outside : DayTarget
}

data class GroupState(
    val group: GroupId,
    val total: Int,
    val done: Int,
    val pagesLeft: Int,
    val daysLeft: Int,
    val livePace: Double,
    val bufferDays: Int,
    val overrunPages: Int,
    val carryoverPages: Int = 0,
    val effectiveDaysLeft: Double = 0.0
)

data class Integrity(
    val ok: Boolean,
    val messages: List<String>,
    val readingDays: Int,
    val expectedReadingDays: Int
)

/**
 * The live pace engine. Pure functions of (config, log). Nothing derived is ever stored.
 * Day numbers are counted from settings.anchor (day 1). The engine works on the round whose
 * id equals settings.paceRoundId.
 */
object PaceEngine {

    // ---------- helpers (public extras, used by other layers) ----------

    /** The round the engine runs on, or null when paceRoundId matches no round. */
    fun paceRound(c: PlanConfig): Round? = c.rounds.firstOrNull { it.id == c.settings.paceRoundId }

    /** Day numbers of the pace round (inclusive), or null when missing or empty. */
    fun roundDayRange(c: PlanConfig): IntRange? {
        val r = paceRound(c) ?: return null
        val first = c.dayOf(r.start)
        val last = c.dayOf(r.end)
        return if (last < first) null else first..last
    }

    /**
     * Finds the subject for a name, case-insensitively, also through aliases
     * (aliases map alias -> subject name). Null when unknown.
     */
    fun resolveSubject(c: PlanConfig, name: String): Subject? {
        val key = name.trim()
        if (key.isEmpty()) return null
        val canonical = c.aliases.entries
            .firstOrNull { it.key.trim().equals(key, ignoreCase = true) }
            ?.value?.trim() ?: key
        return c.subjects.firstOrNull { it.name.trim().equals(canonical, ignoreCase = true) }
    }

    /** Distinct nonblank log names that do not resolve to a configured subject or alias. */
    fun unmatchedSubjects(c: PlanConfig, log: List<DayLog>): List<String> =
        log.asSequence()
            .flatMap { it.entries.asSequence() }
            .map { it.subject.trim() }
            .filter { it.isNotEmpty() && resolveSubject(c, it) == null }
            .distinctBy { it.lowercase() }
            .toList()

    /** Group of a subject name; unknown subjects belong to group B. */
    fun groupOfSubject(c: PlanConfig, name: String): GroupId =
        resolveSubject(c, name)?.group ?: GroupId.B

    private fun groupCfg(c: PlanConfig, g: GroupId): GroupCfg? = c.groups.firstOrNull { it.id == g }

    /**
     * Subject page counts become authoritative once every subject assigned to a group
     * has a known count. Until then retain the configured fallback total rather than
     * treating a partial sum as the group's complete workload.
     */
    fun effectiveGroupTotal(c: PlanConfig, g: GroupId): Int {
        val subjects = c.subjects.filter { it.group == g }
        return if (subjects.isNotEmpty() && subjects.all { it.pages != null }) {
            subjects.sumOf { it.pages ?: 0 }
        } else {
            max(0, groupCfg(c, g)?.total ?: 0)
        }
    }

    private fun totalPages(c: PlanConfig): Int =
        GroupId.entries.sumOf { effectiveGroupTotal(c, it) }

    private fun pagesInRound(c: PlanConfig, log: List<DayLog>, beforeDay: Int): Int {
        val range = roundDayRange(c) ?: return 0
        return log.asSequence()
            .filter { c.dayOf(it.date) in range.first until beforeDay }
            .sumOf { dl -> dl.entries.sumOf { max(0, it.pages) } }
    }

    /** Segments in use: the configured ones, or the auto-built ones when none are stored. */
    private fun effectiveSegments(c: PlanConfig): List<Segment> =
        c.segments.ifEmpty { buildSegments(c) }

    /** Mock day numbers inside the pace round, sorted and distinct. */
    private fun mockDays(c: PlanConfig): List<Int> {
        val range = roundDayRange(c) ?: return emptyList()
        return c.mockDates.map { c.dayOf(it) }.filter { it in range }.distinct().sorted()
    }

    /** Total remaining reading capacity, including the unexcluded fraction of mock dates. */
    private fun weightedAvailableDays(c: PlanConfig, group: GroupId?, fromDay: Int): Double {
        val range = roundDayRange(c) ?: return 0.0
        val segments = effectiveSegments(c)
        val mocks = mockDays(c).toSet()
        var total = 0.0
        for (day in maxOf(fromDay, range.first)..range.last) {
            val assigned = segments.firstOrNull { day in it.fromDay..it.toDay }?.group ?: continue
            if (group != null && assigned != group) continue
            total += if (day in mocks) {
                1.0 - (c.mockDayExclusions[c.dateOf(day)] ?: 1.0).coerceIn(0.5, 1.0)
            } else 1.0
        }
        return total
    }

    private fun blocksPerDay(c: PlanConfig): Double {
        val h = c.settings.hoursPerDay
        val b = c.settings.blockMinutes
        return if (h > 0.0 && b > 0) h * 60.0 / b else 0.0
    }

    private fun pagesInGroup(
        c: PlanConfig, log: List<DayLog>, g: GroupId, startDay: Int, beforeDay: Int
    ): Int {
        var sum = 0
        for (dl in log) {
            val day = c.dayOf(dl.date)
            if (day < startDay || day >= beforeDay) continue
            for (e in dl.entries) {
                if (groupOfSubject(c, e.subject) == g) sum += max(0, e.pages)
            }
        }
        return sum
    }

    /**
     * Groups whose scheduled time has completely ended before the segment that contains [day].
     * The current group is never its own "earlier" group, and a group that still has a later
     * segment (manual layouts such as A, B, A) is not finished, so its unfinished pages stay in
     * its own schedule instead of becoming carryover.
     */
    private fun finishedEarlierGroups(
        c: PlanConfig, currentGroup: GroupId, day: Int
    ): List<GroupId> {
        val segments = effectiveSegments(c)
        val active = segments
            .firstOrNull { day >= it.fromDay && day <= it.toDay && it.group == currentGroup }
            ?: return emptyList()
        return segments.map { it.group }
            .distinct()
            .filter { it != currentGroup }
            .filter { g -> segments.filter { it.group == g }.all { it.toDay < active.fromDay } }
    }

    /**
     * Unfinished pages from groups whose scheduled segments have ended before [day].
     * These pages move forward into the currently active group's workload, but never move
     * the round dates or any segment boundaries. Each earlier group contributes its own
     * outstanding balance, so debt can continue cascading if a later group also ends short.
     */
    private fun carryoverPages(
        c: PlanConfig, log: List<DayLog>, currentGroup: GroupId, day: Int
    ): Int {
        val earlierGroups = finishedEarlierGroups(c, currentGroup, day)
        if (earlierGroups.isEmpty()) return 0
        val roundStart = roundDayRange(c)?.first ?: return 0
        return earlierGroups.sumOf { previous ->
            val total = effectiveGroupTotal(c, previous)
            val done = pagesInGroup(c, log, previous, roundStart, day)
            max(0, total - done)
        }
    }

    /**
     * Number of distinct days on which pages from [group] were actually studied
     * during this round. A day counts once even if multiple subjects/books were logged.
     */
    private fun daysSpentInGroup(
        c: PlanConfig, log: List<DayLog>, group: GroupId, startDay: Int, beforeDay: Int
    ): Int = log.asSequence()
        .filter { dl ->
            val day = c.dayOf(dl.date)
            day >= startDay && day < beforeDay &&
                dl.entries.any { groupOfSubject(c, it.subject) == group && it.pages > 0 }
        }
        .map { c.dayOf(it.date) }
        .distinct()
        .count()

    /**
     * Converts earlier groups' unfinished pages into the number of days they
     * consume in the current group's schedule, using the earlier group's actual
     * average pace: pages studied / distinct days spent studying that group.
     *
     * If no pages have been studied in an earlier group yet, its actual pace is
     * undefined, so use its original planned pace as a safe fallback.
     */
    private fun carryoverDays(
        c: PlanConfig, log: List<DayLog>, currentGroup: GroupId, day: Int
    ): Double {
        val earlierGroups = finishedEarlierGroups(c, currentGroup, day)
        if (earlierGroups.isEmpty()) return 0.0
        val roundStart = roundDayRange(c)?.first ?: return 0.0
        return earlierGroups.sumOf { previous ->
            val total = effectiveGroupTotal(c, previous)
            val scheduledDays = weightedAvailableDays(c, previous, roundStart)
            if (total <= 0 || scheduledDays <= 0.0) return@sumOf 0.0
            val done = pagesInGroup(c, log, previous, roundStart, day)
            val remaining = max(0, total - done)
            if (remaining <= 0) return@sumOf 0.0

            val spentDays = daysSpentInGroup(c, log, previous, roundStart, day)
            val actualPace = if (spentDays > 0 && done > 0) {
                done.toDouble() / spentDays
            } else {
                total.toDouble() / scheduledDays
            }
            if (actualPace > 0.0) remaining / actualPace else 0.0
        }
    }

    private fun cumulative(a: DoubleArray): List<Double> {
        var s = 0.0
        val out = ArrayList<Double>(a.size)
        for (v in a) {
            s += v
            out.add(s)
        }
        return out
    }

    private fun compress(days: List<Int>): String {
        if (days.isEmpty()) return ""
        val sorted = days.sorted()
        val parts = mutableListOf<String>()
        var s = sorted[0]
        var p = s
        for (i in 1 until sorted.size) {
            val d = sorted[i]
            if (d == p + 1) {
                p = d
            } else {
                parts += if (s == p) "$s" else "$s-$p"
                s = d
                p = d
            }
        }
        parts += if (s == p) "$s" else "$s-$p"
        return parts.joinToString(", ")
    }

    // ---------- contract ----------

    /** Group whose segment contains [day] (inside the pace round), else null. */
    fun groupOf(c: PlanConfig, day: Int): GroupId? {
        val range = roundDayRange(c) ?: return null
        if (day !in range) return null
        return effectiveSegments(c).firstOrNull { day >= it.fromDay && day <= it.toDay }?.group
    }

    fun isMock(c: PlanConfig, day: Int): Boolean = day in mockDays(c)

    /** Non-mock days of the pace round that lie in segments of group [g], sorted. */
    fun readingDays(c: PlanConfig, g: GroupId): List<Int> {
        val range = roundDayRange(c) ?: return emptyList()
        val mocks = mockDays(c).toSet()
        return effectiveSegments(c)
            .filter { it.group == g }
            .flatMap { (it.fromDay..it.toDay).toList() }
            .filter { it in range && it !in mocks }
            .distinct()
            .sorted()
    }

    /**
     * Target for [day], frozen at the start of the day (uses only logs of earlier days).
     * Note: with consistent segments the day's own group always has daysLeft >= 1, so
     * [DayTarget.Overrun] only appears for inconsistent manual segments. Overruns of OTHER
     * groups are reported by [groupState] (overrunPages).
     */
    fun dayTarget(c: PlanConfig, log: List<DayLog>, day: Int): DayTarget {
        val range = roundDayRange(c) ?: return DayTarget.Outside
        if (day !in range) return DayTarget.Outside
        val idx = mockDays(c).indexOf(day)
        if (idx >= 0) return DayTarget.MockDay(idx + 1)
        val g = groupOf(c, day) ?: return DayTarget.Outside
        if (c.settings.paceMode == PaceMode.UNIFIED) {
            val total = totalPages(c)
            val doneBefore = pagesInRound(c, log, day)
            val doneLive = pagesInRound(c, log, day + 1)
            val effectiveDaysLeft = weightedAvailableDays(c, null, day)
            val daysLeft = kotlin.math.ceil(effectiveDaysLeft).toInt()
            val leftBefore = max(0, total - doneBefore)
            val leftLive = max(0, total - doneLive)
            if (leftBefore <= 0) return DayTarget.Buffer(g, daysLeft)
            if (effectiveDaysLeft <= 0.0) return DayTarget.Overrun(g, leftBefore)
            val target = leftBefore.toDouble() / effectiveDaysLeft
            val blocks = blocksPerDay(c)
            return DayTarget.Reading(g, target, if (blocks > 0.0) target / blocks else 0.0, leftLive, daysLeft, 0)
        }
        // Keep the reading target frozen using only earlier days, but show the
        // remaining-page counter live after today's log is saved.
        val st = groupState(c, log, g, day, includeCurrentDay = false)
        val livePagesLeft = groupState(c, log, g, day, includeCurrentDay = true).pagesLeft
        return when {
            st.pagesLeft <= 0 -> DayTarget.Buffer(g, st.daysLeft)
            st.daysLeft <= 0 || st.effectiveDaysLeft <= 0.0 -> DayTarget.Overrun(g, st.pagesLeft)
            else -> {
                val pages = st.livePace
                val blocks = blocksPerDay(c)
                val perBlock = if (blocks > 0.0) pages / blocks else 0.0
                DayTarget.Reading(g, pages, perBlock, livePagesLeft, st.daysLeft, st.carryoverPages)
            }
        }
    }

    /**
     * State of group [g] at the start of [day]: pages read in the group on earlier days of the
     * pace round, pages left (never negative), reading days left (today included).
     */
    fun groupState(
        c: PlanConfig,
        log: List<DayLog>,
        g: GroupId,
        day: Int,
        includeCurrentDay: Boolean = false
    ): GroupState {
        val total = effectiveGroupTotal(c, g)
        val start = roundDayRange(c)?.first ?: 1
        // Daily targets call this with includeCurrentDay=false so the target remains frozen.
        // Screen summaries pass true so a saved reading immediately reduces pages left.
        val beforeDay = if (includeCurrentDay) day + 1 else day
        val done = pagesInGroup(c, log, g, start, beforeDay)
        val carryover = carryoverPages(c, log, g, day)
        val ownPagesLeft = max(0, total - done)
        val pagesLeft = ownPagesLeft + carryover
        val daysLeft = readingDays(c, g).count { it >= day }
        val weightedDaysLeft = weightedAvailableDays(c, g, day)
        val reservedCarryoverDays = carryoverDays(c, log, g, day)
        val effectiveDaysLeft = (weightedDaysLeft - reservedCarryoverDays).coerceAtLeast(0.0)
        // Carryover pages are tracked separately; they reserve equivalent days
        // at the earlier group's own pace instead of inflating this group's numerator.
        val live = if (ownPagesLeft > 0 && effectiveDaysLeft > 0.0) {
            ownPagesLeft.toDouble() / effectiveDaysLeft
        } else 0.0
        val buffer = if (pagesLeft == 0) daysLeft else 0
        val overrun = if (pagesLeft > 0 && effectiveDaysLeft <= 0.0) pagesLeft else 0
        return GroupState(
            g, total, done, pagesLeft, daysLeft, live, buffer, overrun,
            carryover, effectiveDaysLeft
        )
    }

    /** Pages logged on [day] across all groups (whatever is logged is counted). */
    fun pagesOnDay(log: List<DayLog>, c: PlanConfig, day: Int): Int {
        var sum = 0
        for (dl in log) {
            if (c.dayOf(dl.date) != day) continue
            for (e in dl.entries) sum += max(0, e.pages)
        }
        return sum
    }

    /** Pages read that day minus that day's target; null on mock days and outside the round. */
    fun vsTarget(c: PlanConfig, log: List<DayLog>, day: Int): Double? {
        val pages = pagesOnDay(log, c, day).toDouble()
        return when (val t = dayTarget(c, log, day)) {
            is DayTarget.Reading -> pages - t.pages
            is DayTarget.Buffer -> pages
            is DayTarget.Overrun -> pages
            is DayTarget.MockDay -> null
            is DayTarget.Outside -> null
        }
    }

    /** Cumulative baseline pages at the end of each day; index 0 = day 1. */
    fun baselineCumulative(c: PlanConfig): List<Double> {
        val range = roundDayRange(c) ?: return emptyList()
        val n = range.last
        if (n < 1) return emptyList()
        val perDay = DoubleArray(n)
        val mocks = mockDays(c).toSet()
        for (g in GroupId.values()) {
            val total = effectiveGroupTotal(c, g)
            if (total <= 0) continue
            val days = effectiveSegments(c)
                .filter { it.group == g }
                .flatMap { it.fromDay..it.toDay }
                .filter { it in range }
            if (days.isEmpty()) continue
            fun weight(day: Int): Double =
                if (day in mocks) {
                    1.0 - (c.mockDayExclusions[c.dateOf(day)] ?: 1.0).coerceIn(0.5, 1.0)
                } else 1.0
            val totalWeight = days.sumOf(::weight)
            if (totalWeight <= 0.0) continue
            for (d in days) {
                if (d in 1..n) perDay[d - 1] += total.toDouble() * weight(d) / totalWeight
            }
        }
        return cumulative(perDay)
    }

    /** Cumulative pages actually logged at the end of each day; index 0 = day 1. */
    fun studiedCumulative(c: PlanConfig, log: List<DayLog>): List<Double> {
        val range = roundDayRange(c) ?: return emptyList()
        val n = range.last
        if (n < 1) return emptyList()
        val perDay = DoubleArray(n)
        for (dl in log) {
            val day = c.dayOf(dl.date)
            // Keep absolute chart indexes, but scope the studied line to this pace round.
            if (day in range && day >= 1) {
                for (e in dl.entries) perDay[day - 1] += max(0, e.pages).toDouble()
            }
        }
        return cumulative(perDay)
    }

    /** Studied minus baseline cumulative through [throughDay] (clamped to the round). */
    fun aheadBehind(c: PlanConfig, log: List<DayLog>, throughDay: Int): Double {
        val base = baselineCumulative(c)
        if (base.isEmpty() || throughDay < 1) return 0.0
        val studied = studiedCumulative(c, log)
        val i = minOf(throughDay, base.size) - 1
        return studied[i] - base[i]
    }

    /**
     * Auto segments: weight w = total / baselinePace per group, calendar days of the pace round
     * (mock days included) shared by weight, floored, leftovers to the largest remainders, laid
     * out contiguously in settings.groupOrder.
     */
    fun buildSegments(c: PlanConfig): List<Segment> {
        val range = roundDayRange(c) ?: return emptyList()
        val roundDays = range.last - range.first + 1
        val order = (c.settings.groupOrder + GroupId.values().toList())
            .distinct()
            .filter { g -> c.groups.any { it.id == g } }
        if (order.isEmpty()) return emptyList()
        val weights = order.map { g ->
            val cfg = groupCfg(c, g)
            if (cfg != null && cfg.baselinePace > 0 && effectiveGroupTotal(c, g) > 0) {
                effectiveGroupTotal(c, g).toDouble() / cfg.baselinePace
            } else 0.0
        }
        val sum = weights.sum()
        if (sum <= 0.0) return emptyList()
        val exact = weights.map { roundDays * it / sum }
        val days = exact.map { floor(it).toInt() }.toMutableList()
        var leftover = roundDays - days.sum()
        val byRemainder = order.indices.sortedWith(
            compareByDescending<Int> { exact[it] - floor(exact[it]) }.thenBy { it }
        )
        var k = 0
        while (leftover > 0) {
            days[byRemainder[k % byRemainder.size]]++
            leftover--
            k++
        }
        val out = ArrayList<Segment>()
        var next = range.first
        for (i in order.indices) {
            if (days[i] <= 0) continue
            out.add(Segment(order[i], next, next + days[i] - 1))
            next += days[i]
        }
        return out
    }

    fun integrity(c: PlanConfig): Integrity {
        val messages = mutableListOf<String>()
        val round = paceRound(c)
        if (round == null) {
            messages += "Pace round ${c.settings.paceRoundId} does not exist."
            return Integrity(false, messages, 0, 0)
        }
        val range = roundDayRange(c)
        if (range == null) {
            messages += "Round \"${round.name}\" ends before it starts."
            return Integrity(false, messages, 0, 0)
        }
        val segs = effectiveSegments(c)
        for (s in segs) {
            if (s.fromDay > s.toDay) {
                messages += "Segment ${s.group} ${s.fromDay}-${s.toDay} ends before it starts."
            }
            if (s.fromDay < range.first || s.toDay > range.last) {
                messages += "Segment ${s.group} ${s.fromDay}-${s.toDay} extends outside " +
                    "${round.name} (days ${range.first}-${range.last})."
            }
        }
        for (i in 1 until segs.size) {
            if (segs[i].fromDay < segs[i - 1].fromDay) {
                messages += "Segments are not sorted by day (${segs[i - 1].group} " +
                    "${segs[i - 1].fromDay}-${segs[i - 1].toDay} comes before ${segs[i].group} " +
                    "${segs[i].fromDay}-${segs[i].toDay})."
                break
            }
        }
        val uncovered = mutableListOf<Int>()
        val multi = mutableListOf<Int>()
        for (day in range) {
            val n = segs.count { day >= it.fromDay && day <= it.toDay }
            if (n == 0) uncovered += day else if (n > 1) multi += day
        }
        if (uncovered.isNotEmpty()) {
            messages += "Not covered by any segment: day ${compress(uncovered)}."
        }
        if (multi.isNotEmpty()) {
            messages += "Covered by more than one segment: day ${compress(multi)}."
        }

        if (c.mockDates.size != c.mockDates.distinct().size) {
            messages += "Duplicate mock dates were found; each date counts once."
        }
        val outsideMocks = c.mockDates.distinct().filter { c.dayOf(it) !in range }.sorted()
        if (outsideMocks.isNotEmpty()) {
            messages += "Mock dates outside ${round.name}: " +
                outsideMocks.joinToString(", ") { Jalali.format(it) } + "."
        }

        val roundDays = range.last - range.first + 1
        val mocksIn = mockDays(c).size
        val expected = roundDays - mocksIn
        val actual = GroupId.values().sumOf { readingDays(c, it).size }
        if (actual != expected) {
            messages += "Reading days from segments ($actual) differ from the expected $expected " +
                "($roundDays round days - $mocksIn mock days)."
        }
        for (g in GroupId.values()) {
            val total = effectiveGroupTotal(c, g)
            if (total > 0 && readingDays(c, g).isEmpty()) {
                messages += "Group $g has $total pages but no reading days."
            }
        }
        return Integrity(messages.isEmpty(), messages, actual, expected)
    }
}
