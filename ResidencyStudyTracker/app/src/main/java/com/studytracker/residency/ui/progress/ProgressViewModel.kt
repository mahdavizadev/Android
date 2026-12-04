package com.studytracker.residency.ui.progress

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.studytracker.residency.data.AppContainer
import com.studytracker.residency.domain.DayLog
import com.studytracker.residency.domain.GroupId
import com.studytracker.residency.domain.GroupState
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

sealed interface ProgressUi {
    data object Loading : ProgressUi
    data class Error(val message: String) : ProgressUi
    data class Ready(
        val title: String,
        val subtitle: String,
        val banner: BannerInfo?,
        val anchor: LocalDate,
        val baseline: List<Double>,
        val studied: List<Double>,
        val mockDays: List<Int>,
        val todayDay: Int,
        val ahead: Double,
        val started: Boolean,
        val groups: List<GroupProgress>,
        val subjectGroups: List<SubjectGroup>
    ) : ProgressUi
}

class ProgressViewModel(private val container: AppContainer) : ViewModel() {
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
    }

    val ui: StateFlow<ProgressUi> = combine(repo.config, repo.log, _today) { c, log, t -> build(c, log, t) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ProgressUi.Loading)

    private fun build(c: PlanConfig, log: List<DayLog>, today: LocalDate): ProgressUi {
        return try {
            val header = ScreenLogic.header(c, today)
            val n = c.dayOf(today)
            val baseline = PaceEngine.baselineCumulative(c)
            val studied = PaceEngine.studiedCumulative(c, log)
            val range = PaceEngine.roundDayRange(c)
            val through = if (range == null || n < range.first) 0 else minOf(n, range.last)
            val ahead = if (through >= 1) PaceEngine.aheadBehind(c, log, through) else 0.0
            val todayDay = minOf(through, studied.size)

            val byDate = log.associateBy { it.date }
            val groups = ScreenLogic.orderedGroupStates(c, log, today).map { st ->
                val last7 = (6 downTo 0).map { k ->
                    byDate[c.dateOf(n - k)]?.entries
                        ?.filter { PaceEngine.groupOfSubject(c, it.subject) == st.group }
                        ?.sumOf { it.pages } ?: 0
                }
                GroupProgress(st, last7)
            }

            val read = HashMap<String, Int>()
            for (d in log) for (e in d.entries) {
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
                anchor = c.settings.anchor,
                baseline = baseline,
                studied = studied,
                mockDays = c.mockDates.map { c.dayOf(it) }.filter { it in 1..baseline.size }.distinct().sorted(),
                todayDay = todayDay,
                ahead = ahead,
                started = through >= 1,
                groups = groups,
                subjectGroups = subjectGroups
            )
        } catch (e: Exception) {
            ProgressUi.Error(e.message ?: "The plan could not be evaluated")
        }
    }
}
