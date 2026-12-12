package com.studytracker.residency.ui.progress

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.studytracker.residency.data.AppContainer
import com.studytracker.residency.domain.DayLog
import com.studytracker.residency.domain.BookPageProgress
import com.studytracker.residency.domain.BookPageProgressCalculator
import com.studytracker.residency.domain.GroupId
import com.studytracker.residency.domain.GroupState
import com.studytracker.residency.domain.Jalali
import com.studytracker.residency.domain.NextExamReadiness
import com.studytracker.residency.domain.NextExamReadinessCalculator
import com.studytracker.residency.domain.PaceEngine
import com.studytracker.residency.domain.PlanConfig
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

data class GroupProgress(val state: GroupState, val last7: List<Int>)

data class SubjectRow(val name: String, val read: Int, val pages: Int?)

data class SubjectGroup(val group: GroupId, val rows: List<SubjectRow>)

data class RoundSummary(
    val id: Int,
    val name: String,
    val durationDays: Int,
    val pagesRead: Int,
    val studyDays: Int,
    val averagePagesPerDay: Double?,
    val subjects: List<SubjectRow>
)

sealed interface ProgressUi {
    data object Loading : ProgressUi
    data class Error(val message: String) : ProgressUi
    data class Ready(
        val title: String,
        val subtitle: String,
        val banner: BannerInfo?,
        val groups: List<GroupProgress>,
        val subjectGroups: List<SubjectGroup>,
        val roundSummaries: List<RoundSummary>,
        val bookProgress: BookPageProgress,
        val chartBaseline: List<Double> = emptyList(),
        val chartStudied: List<Double> = emptyList(),
        val chartMockDays: List<Int> = emptyList(),
        val chartTodayDay: Int = 0,
        val chartDayLabels: List<String> = emptyList(),
        val nextExamReadiness: NextExamReadiness? = null
    ) : ProgressUi
}

class ProgressViewModel(private val container: AppContainer) : ViewModel() {
    private val repo = container.repo
    private val autoUntickedPrefs = container.appContext.getSharedPreferences(
        "exam_auto_completion", android.content.Context.MODE_PRIVATE
    )
    private val _today = MutableStateFlow(container.today())

    init {
        viewModelScope.launch {
            while (true) {
                delay(60_000)
                val t = container.today()
                if (t != _today.value) _today.value = t
            }
        }
    }

    val ui: StateFlow<ProgressUi> = combine(repo.config, repo.log, _today) { c, log, t -> build(c, log, t) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ProgressUi.Loading)

    private fun build(c: PlanConfig, log: List<DayLog>, today: LocalDate): ProgressUi {
        return try {
            val header = ScreenLogic.header(c, today)
            val n = c.dayOf(today)
            val baseline = PaceEngine.baselineCumulative(c)
            val range = PaceEngine.roundDayRange(c)
            val through = if (range == null || n < range.first) 0 else minOf(n, range.last)
            val bookProgress = BookPageProgressCalculator.calculate(
                config = c,
                log = log,
                throughDay = through,
                plannedPages = if (through >= 1) baseline[through - 1] else 0.0,
                today = today
            )

            val byDate = log.associateBy { it.date }
            val groups = ScreenLogic.orderedGroupStates(c, log, today).map { st ->
                val last7 = (6 downTo 0).map { k ->
                    byDate[c.dateOf(n - k)]?.entries
                        ?.filter { PaceEngine.groupOfSubject(c, it.subject) == st.group }
                        ?.sumOf { it.pages } ?: 0
                }
                GroupProgress(st, last7)
            }

            // Every round gets its own date-bounded ledger. A book completed in one
            // round therefore remains untouched in the next round's report.
            val roundSummaries = c.rounds.sortedBy { it.id }.map { round ->
                val roundLogs = log.filter { !it.date.isBefore(round.start) && !it.date.isAfter(round.end) }
                val readBySubject = HashMap<String, Int>()
                for (day in roundLogs) for (entry in day.entries) {
                    val subject = PaceEngine.resolveSubject(c, entry.subject) ?: continue
                    readBySubject[subject.name] = (readBySubject[subject.name] ?: 0) + entry.pages
                }
                val rows = c.subjects.map { subject ->
                    SubjectRow(subject.name, readBySubject[subject.name] ?: 0, subject.pages)
                }
                val pages = roundLogs.sumOf { day -> day.entries.sumOf { it.pages.coerceAtLeast(0) } }
                val studyDays = roundLogs.count { day -> day.entries.any { it.pages > 0 } }
                RoundSummary(
                    id = round.id,
                    name = round.name,
                    durationDays = java.time.temporal.ChronoUnit.DAYS.between(round.start, round.end).toInt() + 1,
                    pagesRead = pages,
                    studyDays = studyDays,
                    averagePagesPerDay = if (studyDays > 0) pages.toDouble() / studyDays else null,
                    subjects = rows
                )
            }

            val paceRound = PaceEngine.paceRound(c)
            val paceLogs = paceRound?.let { round ->
                log.filter { !it.date.isBefore(round.start) && !it.date.isAfter(round.end) }
            } ?: emptyList()
            val read = HashMap<String, Int>()
            for (d in paceLogs) for (e in d.entries) {
                val s = PaceEngine.resolveSubject(c, e.subject) ?: continue
                read[s.name] = (read[s.name] ?: 0) + e.pages
            }
            val subjectGroups = if (c.subjects.any { it.pages != null }) {
                c.settings.groupOrder.mapNotNull { g ->
                    val rows = c.subjects.filter { it.group == g }.map { SubjectRow(it.name, read[it.name] ?: 0, it.pages) }
                    if (rows.isEmpty()) null else SubjectGroup(g, rows)
                }
            } else emptyList()

            ProgressUi.Ready(
                title = header.title,
                subtitle = header.subtitle,
                banner = ScreenLogic.banner(c, log, today),
                groups = groups,
                subjectGroups = subjectGroups,
                roundSummaries = roundSummaries,
                bookProgress = bookProgress,
                chartBaseline = baseline,
                chartStudied = PaceEngine.studiedCumulative(c, log),
                chartMockDays = c.mockDates.map(c::dayOf).filter { range != null && it in range },
                chartTodayDay = if (range == null) 0 else n.coerceIn(0, range.last),
                chartDayLabels = (1..baseline.size).map { Jalali.formatShort(c.dateOf(it)) },
                nextExamReadiness = NextExamReadinessCalculator.calculate(
                    c,
                    log,
                    today,
                    autoUntickedPrefs.getStringSet("unticked_exam_ids", emptySet()).orEmpty()
                        .mapNotNull { it.toIntOrNull() }.toSet()
                )
            )
        } catch (e: Exception) {
            ProgressUi.Error(e.message ?: "The plan could not be evaluated")
        }
    }
}
