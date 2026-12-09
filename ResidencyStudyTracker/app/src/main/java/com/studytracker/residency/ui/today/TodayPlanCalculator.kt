package com.studytracker.residency.ui.today

import com.studytracker.residency.domain.DayLog
import com.studytracker.residency.domain.DayTarget
import com.studytracker.residency.domain.GroupId
import com.studytracker.residency.domain.PaceEngine
import com.studytracker.residency.domain.PlanConfig
import java.time.LocalDate
import kotlin.math.roundToInt

/**
 * Pure daily-plan projection shared by the Today screen, home-screen widget and status
 * notification. It deliberately delegates all targets and page accounting to PaceEngine.
 */
data class TodayPlanSnapshot(
    val date: LocalDate,
    val dayNumber: Int,
    val target: DayTarget,
    val pagesRead: Int,
    val books: List<BookReadingRange>,
    val missingBook: String?
) {
    val remainingPages: Int
        get() = ((target as? DayTarget.Reading)?.pages?.roundToInt()?.minus(pagesRead) ?: 0).coerceAtLeast(0)

    val progressPercent: Int
        get() {
            val pages = (target as? DayTarget.Reading)?.pages?.roundToInt() ?: 0
            return if (pages <= 0) 0 else ((pagesRead * 100.0) / pages).toInt().coerceIn(0, 100)
        }
}

object TodayPlanCalculator {

    fun snapshot(
        config: PlanConfig,
        log: List<DayLog>,
        date: LocalDate,
        includeTargetDay: Boolean = true
    ): TodayPlanSnapshot {
        val day = config.dayOf(date)
        val range = PaceEngine.roundDayRange(config)
        val inside = range != null && day in range
        val target = if (inside) PaceEngine.dayTarget(config, log, day) else DayTarget.Outside
        val pagesRead = if (inside) PaceEngine.pagesOnDay(log, config, day) else 0
        val plan = (target as? DayTarget.Reading)?.let {
            bookRanges(config, log, day, it, pagesRead, includeTargetDay)
        } ?: (emptyList<BookReadingRange>() to null)
        return TodayPlanSnapshot(date, day, target, pagesRead, plan.first, plan.second)
    }

    /**
     * Produces the same consecutive page ranges shown in Today → Today's suggested reading.
     * Earlier unfinished groups are included before the active group, in configured order.
     */
    fun bookRanges(
        c: PlanConfig,
        log: List<DayLog>,
        targetDay: Int,
        target: DayTarget.Reading,
        alreadyReadToday: Int = 0,
        includeTargetDay: Boolean = false
    ): Pair<List<BookReadingRange>, String?> {
        val roundRange = PaceEngine.roundDayRange(c) ?: return emptyList<BookReadingRange>() to null
        val order = c.settings.groupOrder
        val activeIndex = order.indexOf(target.group).let { if (it < 0) order.size else it }
        val orderedGroups = order.take(activeIndex + 1)
        val throughDay = if (includeTargetDay) targetDay else targetDay - 1
        val roundLogs = log.filter { c.dayOf(it.date) in roundRange.first..throughDay }
        var remaining = (target.pages - alreadyReadToday).roundToInt().coerceAtLeast(0)
        val ranges = mutableListOf<BookReadingRange>()

        for (group in orderedGroups) {
            for (book in c.subjects.filter { it.group == group }) {
                if (remaining <= 0) return ranges to null
                val total = book.pages ?: return ranges to book.name
                val completed = roundLogs.sumOf { day ->
                    day.entries.sumOf { entry ->
                        val resolved = PaceEngine.resolveSubject(c, entry.subject)
                        if (resolved?.name?.trim()?.equals(book.name.trim(), ignoreCase = true) == true) {
                            entry.pages.coerceAtLeast(0)
                        } else 0
                    }
                }
                val left = (total - completed).coerceAtLeast(0)
                if (left == 0) continue
                val take = minOf(left, remaining)
                ranges += BookReadingRange(book.name, book.group, completed + 1, completed + take)
                remaining -= take
            }
        }
        return ranges to null
    }
}
