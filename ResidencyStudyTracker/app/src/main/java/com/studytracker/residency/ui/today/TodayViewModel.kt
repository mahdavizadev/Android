package com.studytracker.residency.ui.today

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.studytracker.residency.data.AppContainer
import com.studytracker.residency.domain.DayLog
import com.studytracker.residency.domain.DayTarget
import com.studytracker.residency.domain.Exam
import com.studytracker.residency.domain.GroupState
import com.studytracker.residency.domain.GroupId
import com.studytracker.residency.domain.Jalali
import com.studytracker.residency.domain.PaceEngine
import com.studytracker.residency.domain.PlanConfig
import com.studytracker.residency.domain.Segment
import com.studytracker.residency.ui.common.BannerInfo
import com.studytracker.residency.ui.common.ScreenLogic
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.math.roundToInt
import kotlin.math.floor

data class Yesterday(val pages: Int, val vsTarget: Double?, val wasMock: Boolean)

data class BookReadingRange(val subject: String, val group: GroupId, val fromPage: Int, val toPage: Int)

sealed interface TodayUi {
    data object Loading : TodayUi
    data class Error(val message: String) : TodayUi
    data class Ready(
        val today: LocalDate,
        val dayNumber: Int,
        val title: String,
        val subtitle: String,
        val banner: BannerInfo?,
        val target: DayTarget,
        val tomorrowTarget: DayTarget,
        val todayBooks: List<BookReadingRange> = emptyList(),
        val todayMissingBook: String? = null,
        val tomorrowBooks: List<BookReadingRange> = emptyList(),
        val tomorrowMissingBook: String? = null,
        val ahead: Double = 0.0,
        val outsideNote: String?,
        val groups: List<GroupState>,
        val mockExam: Exam?,
        val yesterday: Yesterday?,
        val todayPages: Int,
        val blockMinutes: Int
    ) : TodayUi
}

class TodayViewModel(private val container: AppContainer) : ViewModel() {
    private val repo = container.repo
    private val _today = MutableStateFlow(container.today())

    init {
        viewModelScope.launch {
            while (true) {
                delay(60_000)
                val t = container.today()
                if (t != _today.value) _today.value = t
            }
        }
        // Advance only the selected pace round after its calendar end; leave dates,
        // segments and every saved reading entry untouched.
        viewModelScope.launch {
            combine(repo.config, _today) { config, date -> config to date }.collect { (config, date) ->
                val active = PaceEngine.paceRound(config) ?: return@collect
                if (!date.isAfter(active.end)) return@collect
                val next = config.rounds.filter { it.start.isAfter(active.end) }.minByOrNull { it.start }
                    ?: return@collect
                if (config.settings.paceRoundId != next.id) {
                    val nextSettings = config.settings.copy(paceRoundId = next.id)
                    val nextSegments = remapManualSegments(config, next.id)
                    repo.updateConfig(config.copy(settings = nextSettings, segments = nextSegments))
                }
            }
        }
    }

    /**
     * Manual segment boundaries are absolute day numbers from the anchor. When the
     * active round advances, proportionally remap their group allocation to the new
     * round's day range so the old round's boundaries cannot leak into the new one.
     */
    private fun remapManualSegments(config: PlanConfig, nextRoundId: Int): List<Segment> {
        if (config.segments.isEmpty()) return emptyList()
        val oldRange = PaceEngine.roundDayRange(config) ?: return emptyList()
        val nextConfig = config.copy(
            settings = config.settings.copy(paceRoundId = nextRoundId),
            segments = emptyList()
        )
        val newRange = PaceEngine.roundDayRange(nextConfig) ?: return emptyList()
        val lengths = config.segments.map { (it.toDay - it.fromDay + 1).coerceAtLeast(0) }
        val oldTotal = lengths.sum()
        val newTotal = newRange.last - newRange.first + 1
        if (oldTotal <= 0 || newTotal <= 0) return emptyList()
        val exact = lengths.map { newTotal.toDouble() * it / oldTotal }
        val allocated = exact.map { floor(it).toInt() }.toMutableList()
        var remainder = newTotal - allocated.sum()
        val order = exact.indices.sortedByDescending { exact[it] - floor(exact[it]) }
        var index = 0
        while (remainder > 0 && order.isNotEmpty()) {
            allocated[order[index % order.size]]++
            remainder--
            index++
        }
        var cursor = newRange.first
        return config.segments.mapIndexedNotNull { i, segment ->
            val count = allocated[i]
            if (count <= 0) null else Segment(segment.group, cursor, cursor + count - 1).also {
                cursor += count
            }
        }
    }

    val ui: StateFlow<TodayUi> = combine(repo.config, repo.log, _today) { c, log, t -> build(c, log, t) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TodayUi.Loading)


    /**
     * Converts tomorrow's calculated target into consecutive page ranges.
     * Logged page counts are treated as sequential pages from page 1. Unfinished
     * earlier-group books are listed before the active group's books.
     */
    private fun buildTomorrowBooks(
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
                ranges += BookReadingRange(book.name, group, completed + 1, completed + take)
                remaining -= take
            }
        }
        return ranges to null
    }

    private fun build(c: PlanConfig, log: List<DayLog>, today: LocalDate): TodayUi {
        return try {
            val header = ScreenLogic.header(c, today)
            val n = c.dayOf(today)
            val range = PaceEngine.roundDayRange(c)
            val inside = range != null && n in range
            val target: DayTarget = if (inside) PaceEngine.dayTarget(c, log, n) else DayTarget.Outside
            // Tomorrow is recalculated from the complete current log, including today's entries.
            val tomorrowTarget: DayTarget = if (range != null && n + 1 in range) {
                PaceEngine.dayTarget(c, log, n + 1)
            } else DayTarget.Outside
            val todayPages = if (inside) PaceEngine.pagesOnDay(log, c, n) else 0
            val todayPlan = (target as? DayTarget.Reading)?.let {
                buildTomorrowBooks(c, log, n, it, todayPages, includeTargetDay = true)
            } ?: (emptyList<BookReadingRange>() to null)
            val tomorrowPlan = (tomorrowTarget as? DayTarget.Reading)?.let {
                buildTomorrowBooks(c, log, n + 1, it)
            } ?: (emptyList<BookReadingRange>() to null)
            val ahead = if (inside) PaceEngine.aheadBehind(c, log, n) else 0.0
            val round = PaceEngine.paceRound(c)
            val outsideNote = when {
                round == null -> "No pace round is configured."
                range == null -> "The pace round has no days."
                n < range.first -> "${round.name} starts on ${Jalali.format(round.start)}."
                n > range.last -> "${round.name} has finished."
                else -> null
            }
            val y = n - 1
            val yesterday = if (range != null && y in range) {
                Yesterday(PaceEngine.pagesOnDay(log, c, y), PaceEngine.vsTarget(c, log, y), PaceEngine.isMock(c, y))
            } else null
            TodayUi.Ready(
                today = today,
                dayNumber = n,
                title = header.title,
                subtitle = header.subtitle,
                banner = ScreenLogic.banner(c, log, today),
                target = target,
                tomorrowTarget = tomorrowTarget,
                todayBooks = todayPlan.first,
                todayMissingBook = todayPlan.second,
                tomorrowBooks = tomorrowPlan.first,
                tomorrowMissingBook = tomorrowPlan.second,
                outsideNote = outsideNote,
                groups = ScreenLogic.orderedGroupStates(c, log, today),
                mockExam = if (target is DayTarget.MockDay) c.exams.firstOrNull { it.date == today } else null,
                yesterday = yesterday,
                todayPages = todayPages,
                ahead = ahead,
                blockMinutes = c.settings.blockMinutes
            )
        } catch (e: Exception) {
            TodayUi.Error(e.message ?: "The plan could not be evaluated")
        }
    }
}
