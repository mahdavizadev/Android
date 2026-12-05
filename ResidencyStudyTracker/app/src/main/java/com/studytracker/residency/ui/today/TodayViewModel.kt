package com.studytracker.residency.ui.today

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.studytracker.residency.data.AppContainer
import com.studytracker.residency.domain.DayLog
import com.studytracker.residency.domain.DayTarget
import com.studytracker.residency.domain.Exam
import com.studytracker.residency.domain.GroupState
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
import kotlinx.coroutines.launch
import java.time.LocalDate

data class Yesterday(val pages: Int, val vsTarget: Double?, val wasMock: Boolean)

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
    }

    val ui: StateFlow<TodayUi> = combine(repo.config, repo.log, _today) { c, log, t -> build(c, log, t) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TodayUi.Loading)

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
                outsideNote = outsideNote,
                groups = ScreenLogic.orderedGroupStates(c, log, today),
                mockExam = if (target is DayTarget.MockDay) c.exams.firstOrNull { it.date == today } else null,
                yesterday = yesterday,
                todayPages = if (inside) PaceEngine.pagesOnDay(log, c, n) else 0,
                blockMinutes = c.settings.blockMinutes
            )
        } catch (e: Exception) {
            TodayUi.Error(e.message ?: "The plan could not be evaluated")
        }
    }
}
