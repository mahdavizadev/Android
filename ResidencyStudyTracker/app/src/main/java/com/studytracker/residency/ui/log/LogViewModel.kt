package com.studytracker.residency.ui.log

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.studytracker.residency.data.AppContainer
import com.studytracker.residency.domain.DayLog
import com.studytracker.residency.domain.GroupId
import com.studytracker.residency.domain.Integrity
import com.studytracker.residency.domain.Jalali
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
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

data class LogRow(
    val date: LocalDate,
    val day: Int,
    val read: String,
    val pages: Int,
    val vsTarget: Double?,
    val isMock: Boolean,
    val mockLabel: String?,
    val sheet: String?,
    val anki: Int?,
    val logged: Boolean
)

data class SegmentRow(val group: GroupId, val fromDay: Int, val toDay: Int, val readingDays: Int)

sealed interface LogUi {
    data object Loading : LogUi
    data class Error(val message: String) : LogUi
    data class Ready(
        val title: String,
        val subtitle: String,
        val banner: BannerInfo?,
        val today: LocalDate,
        val rows: List<LogRow>,
        val canShowMore: Boolean,
        val template: String,
        val segments: List<SegmentRow>,
        val placeholder: Boolean,
        val integrity: Integrity
    ) : LogUi
}

class LogViewModel(private val container: AppContainer) : ViewModel() {
    private val repo = container.repo
    private val _today = MutableStateFlow(container.today())
    private val _shown = MutableStateFlow(PAGE)

    init {
        viewModelScope.launch {
            while (true) {
                delay(60_000)
                val t = container.today()
                if (t != _today.value) _today.value = t
            }
        }
    }

    val ui: StateFlow<LogUi> = combine(repo.config, repo.log, _today, _shown) { c, log, t, shown ->
        build(c, log, t, shown)
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LogUi.Loading)

    fun showMore() {
        _shown.update { it + PAGE }
    }

    suspend fun exportPlanText(): String = repo.exportPlanText()

    private fun build(c: PlanConfig, log: List<DayLog>, today: LocalDate, shown: Int): LogUi {
        return try {
            val header = ScreenLogic.header(c, today)
            val n = c.dayOf(today)
            val range = PaceEngine.roundDayRange(c)
            val byDate = log.associateBy { it.date }
            val days: List<Int> = if (range == null || n < range.first) emptyList()
            else (minOf(n, range.last) downTo range.first).toList()
            val rows = days.take(shown).map { day ->
                val date = c.dateOf(day)
                val entry = byDate[date]
                val mock = PaceEngine.isMock(c, day) || entry?.mock != null
                LogRow(
                    date = date,
                    day = day,
                    read = entry?.entries?.joinToString(", ") { "${it.subject} ${it.pages}" } ?: "",
                    pages = PaceEngine.pagesOnDay(log, c, day),
                    vsTarget = PaceEngine.vsTarget(c, log, day),
                    isMock = mock,
                    mockLabel = entry?.mock?.let { m -> "Mock ${m.n}" + (m.score?.let { s -> " ($s)" } ?: "") },
                    sheet = entry?.sheet,
                    anki = entry?.anki,
                    logged = entry != null
                )
            }
            val segments = c.segments.map { s ->
                SegmentRow(s.group, s.fromDay, s.toDay, PaceEngine.readingDays(c, s.group).count { it in s.fromDay..s.toDay })
            }
            LogUi.Ready(
                title = header.title,
                subtitle = header.subtitle,
                banner = ScreenLogic.banner(c, log, today),
                today = today,
                rows = rows,
                canShowMore = days.size > shown,
                template = template(c, today),
                segments = segments,
                placeholder = c.settings.placeholderSegments,
                integrity = PaceEngine.integrity(c)
            )
        } catch (e: Exception) {
            LogUi.Error(e.message ?: "The plan could not be evaluated")
        }
    }

    private fun template(c: PlanConfig, today: LocalDate): String {
        val n = c.dayOf(today)
        val a = c.subjects.getOrNull(0)?.name ?: "Cardiology"
        val b = c.subjects.getOrNull(1)?.name ?: "Rheumatology"
        val head = if (n >= 1) "Day $n (${Jalali.formatShort(today)})" else Jalali.formatShort(today)
        return "$head: $a 120, $b 90 | sheet: yes | anki: 60"
    }

    private companion object {
        const val PAGE = 14
    }
}
