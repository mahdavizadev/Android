package com.studytracker.residency.ui.today

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.studytracker.residency.data.AppContainer
import com.studytracker.residency.domain.CompensationTarget
import com.studytracker.residency.domain.DailyGoalEngine
import com.studytracker.residency.domain.DailyGoalSettings
import com.studytracker.residency.domain.DailyTask
import com.studytracker.residency.domain.LinkedAnkiProgress
import com.studytracker.residency.domain.DayLog
import com.studytracker.residency.domain.DayTarget
import com.studytracker.residency.domain.Exam
import com.studytracker.residency.domain.GroupState
import com.studytracker.residency.domain.GroupId
import com.studytracker.residency.domain.Jalali
import com.studytracker.residency.domain.PaceEngine
import com.studytracker.residency.domain.PlanConfig
import com.studytracker.residency.domain.Segment
import com.studytracker.residency.ui.settings.DailyGoalPreferencesStore
import com.studytracker.residency.ui.settings.DailyCompensationAchievement
import com.studytracker.residency.ui.settings.DailyAnkiReviewAchievement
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
        val compensationCompleted: Int = 0,
        val ankiReviewAchievement: DailyAnkiReviewAchievement = DailyAnkiReviewAchievement(""),
        val rapidReviewDone: Boolean = false,
        val testDone: Boolean = false,
        val blockMinutes: Int,
        val dailyGoalSettings: DailyGoalSettings = DailyGoalSettings(),
        val linkedAnki: LinkedAnkiProgress? = null,
        val compensation: CompensationTarget? = null,
        val tomorrowCompensation: CompensationTarget? = null,
        val activeAnkiBooks: List<String> = emptyList()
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
        if (PaceEngine.roundDayRange(config) == null) return emptyList()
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

    private data class DailyGoalInputs(
        val settings: DailyGoalSettings,
        val anki: List<com.studytracker.residency.domain.AnkiBookProgress>,
        val compensation: DailyCompensationAchievement,
        val ankiReviews: DailyAnkiReviewAchievement
    )

    private val dailyGoalState = combine(
        DailyGoalPreferencesStore.observeSettings(container.appContext),
        DailyGoalPreferencesStore.observeAnkiProgress(container.appContext),
        DailyGoalPreferencesStore.observeCompensationAchievement(container.appContext),
        DailyGoalPreferencesStore.observeAnkiReviewAchievement(container.appContext)
    ) { goals, anki, achievement, ankiReviews ->
        DailyGoalInputs(goals, anki, achievement, ankiReviews)
    }

    val ui: StateFlow<TodayUi> = combine(repo.config, repo.log, _today, dailyGoalState) { c, log, t, goals ->
        build(c, log, t, goals.settings, goals.anki, goals.compensation, goals.ankiReviews)
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TodayUi.Loading)


    private fun buildTomorrowBooks(
        c: PlanConfig,
        log: List<DayLog>,
        targetDay: Int,
        target: DayTarget.Reading,
        alreadyReadToday: Int = 0,
        includeTargetDay: Boolean = false
    ): Pair<List<BookReadingRange>, String?> =
        TodayPlanCalculator.bookRanges(c, log, targetDay, target, alreadyReadToday, includeTargetDay)

    private fun build(
        c: PlanConfig,
        log: List<DayLog>,
        today: LocalDate,
        goalSettings: DailyGoalSettings,
        ankiProgress: List<com.studytracker.residency.domain.AnkiBookProgress>,
        compensationAchievement: DailyCompensationAchievement,
        ankiReviewAchievement: DailyAnkiReviewAchievement
    ): TodayUi {
        return try {
            // Anki goals follow Anki's study day (rollover hour), which can lag the calendar day.
            val ankiDayKey = DailyGoalPreferencesStore.ankiToday(container.appContext).toString()
            val compensationCreditedToday = compensationAchievement.count
                .takeIf { compensationAchievement.date == ankiDayKey } ?: 0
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
            val currentPlanBooks = if (todayPlan.first.isNotEmpty()) todayPlan.first else tomorrowPlan.first
            // If the user studies a different book from the suggested order, that actual log
            // becomes today's book-linked Anki task. Do not double-assign it to compensation.
            val loggedPagesBySubject = log.asSequence()
                .filter { it.date == today }
                .flatMap { it.entries.asSequence() }
                .filter { it.pages > 0 }
                .mapNotNull { entry ->
                    PaceEngine.resolveSubject(c, entry.subject)?.name?.let { it to entry.pages }
                }
                .groupBy({ it.first }, { it.second })
                .mapValues { (_, pages) -> pages.sum() }
            val activeBookSubjects = DailyGoalEngine.activeBookSubjects(
                plannedSubjects = currentPlanBooks.map { it.subject },
                loggedPagesBySubject = loggedPagesBySubject
            )
            val activeBooks = activeBookSubjects.mapNotNull { name ->
                val subject = c.subjects.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: return@mapNotNull null
                val loggedPages = loggedPagesBySubject[name]
                if (loggedPages != null) {
                    BookReadingRange(name, subject.group, 1, loggedPages.coerceAtLeast(1))
                } else {
                    currentPlanBooks.firstOrNull { it.subject.equals(name, ignoreCase = true) }
                }
            }
            val currentBook = activeBooks.firstOrNull()
            val linkedProgresses = activeBooks.mapNotNull { book ->
                val subject = c.subjects.firstOrNull { it.name.equals(book.subject, ignoreCase = true) }
                val mapped = ankiProgress.firstOrNull { it.subject.equals(book.subject, ignoreCase = true) }
                val totalPages = subject?.pages ?: 0
                if (mapped != null && totalPages > 0) {
                    val roundRange = PaceEngine.roundDayRange(c)
                    val pagesAlreadyRead = if (roundRange == null) 0 else log.asSequence()
                        .filter { c.dayOf(it.date) in roundRange.first..n }
                        .sumOf { day ->
                            day.entries.sumOf { entry ->
                                if (PaceEngine.resolveSubject(c, entry.subject)?.name
                                        ?.equals(book.subject, ignoreCase = true) == true
                                ) entry.pages.coerceAtLeast(0) else 0
                            }
                        }
                    val tomorrowPages = tomorrowPlan.first
                        .filter { it.subject.equals(book.subject, ignoreCase = true) }
                        .sumOf { (it.toPage - it.fromPage + 1).coerceAtLeast(0) }
                    DailyGoalEngine.liveLinkedAnkiProgress(
                        totalCards = mapped.totalCards,
                        totalPages = totalPages,
                        pagesRead = pagesAlreadyRead,
                        studiedCards = mapped.keptCards,
                        suspendedCards = mapped.suspendedCards,
                        reviewedCards = mapped.reviewedCards,
                        tomorrowPages = tomorrowPages,
                        todayPages = loggedPagesBySubject[book.subject] ?: 0
                    )
                } else null
            }
            val linkedAnki = linkedProgresses.takeIf { it.isNotEmpty() }?.let { values ->
                LinkedAnkiProgress(
                    expectedByPage = values.sumOf { it.expectedByPage },
                    studied = values.sumOf { it.studied },
                    debt = values.sumOf { it.debt },
                    dueToday = values.sumOf { it.dueToday },
                    tomorrowLoad = values.sumOf { it.tomorrowLoad },
                    eligibleTotal = values.sumOf { it.eligibleTotal },
                    pagesRead = values.sumOf { it.pagesRead },
                    totalPages = values.sumOf { it.totalPages },
                    todayCards = values.sumOf { it.todayCards }
                )
            }
            val remainingStudyDays = if (range == null) 0 else
                (maxOf(n, range.first)..range.last).count { !PaceEngine.isMock(c, it) }
            val compensation = if (inside && remainingStudyDays > 0 && DailyTask.ANKI in goalSettings.enabled) {
                DailyGoalEngine.compensationTarget(
                    selectedSubjects = goalSettings.compensationSubjects,
                    currentBook = currentBook?.subject,
                    progress = ankiProgress,
                    currentBooks = activeBooks.map { it.subject }.toSet(),
                    remainingDays = remainingStudyDays,
                    creditedToday = compensationCreditedToday
                )
            } else null
            val tomorrowReadingDays = if (range == null) 0 else
                (maxOf(n + 1, range.first)..range.last).count { !PaceEngine.isMock(c, it) }
            val tomorrowBooks = tomorrowPlan.first.map { it.subject }.toSet()
            val tomorrowCompensation = if (range != null && n + 1 in range && tomorrowReadingDays > 0 &&
                DailyTask.ANKI in goalSettings.enabled
            ) {
                DailyGoalEngine.compensationTarget(
                    selectedSubjects = goalSettings.compensationSubjects,
                    currentBook = tomorrowBooks.firstOrNull(),
                    progress = ankiProgress,
                    currentBooks = tomorrowBooks,
                    remainingDays = tomorrowReadingDays
                )
            } else null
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
                compensationCompleted = compensationCreditedToday,
                // The UI compares this date with the calendar day, so re-key it once it is
                // confirmed to belong to the current Anki day.
                ankiReviewAchievement = ankiReviewAchievement.takeIf { it.date == ankiDayKey }
                    ?.copy(date = today.toString())
                    ?: DailyAnkiReviewAchievement(today.toString()),
                rapidReviewDone = log.firstOrNull { it.date == today }?.rapidReviewDone ?: false,
                testDone = log.firstOrNull { it.date == today }?.testDone ?: false,
                ahead = ahead,
                blockMinutes = c.settings.blockMinutes,
                dailyGoalSettings = goalSettings,
                linkedAnki = linkedAnki,
                compensation = compensation,
                tomorrowCompensation = tomorrowCompensation,
                activeAnkiBooks = activeBookSubjects
            )
        } catch (e: Exception) {
            TodayUi.Error(e.message ?: "The plan could not be evaluated")
        }
    }
}
