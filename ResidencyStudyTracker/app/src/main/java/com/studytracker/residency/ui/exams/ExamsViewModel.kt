package com.studytracker.residency.ui.exams

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.studytracker.residency.data.AppContainer
import com.studytracker.residency.domain.DayLog
import com.studytracker.residency.domain.Exam
import com.studytracker.residency.domain.PlanConfig
import com.studytracker.residency.domain.Round
import com.studytracker.residency.ui.common.BannerInfo
import com.studytracker.residency.ui.common.ScreenLogic
import kotlinx.coroutines.CancellationException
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

data class ExamRow(val exam: Exam, val done: Boolean, val autoDone: Boolean, val isNext: Boolean)

data class RoundGroup(val round: Round, val rows: List<ExamRow>, val isPaceRound: Boolean) {
    val doneCount: Int get() = rows.count { it.done }
}

sealed interface ExamsUi {
    data object Loading : ExamsUi
    data class Error(val message: String) : ExamsUi
    data class Ready(
        val title: String,
        val subtitle: String,
        val banner: BannerInfo?,
        val groups: List<RoundGroup>,
        val examCount: Int
    ) : ExamsUi
}

/**
 * Auto-done rule: an exam of the pace round counts as done when a mock is logged on its date.
 * The derived tick is shown immediately and written once through setExamDone. If the user unticks
 * such an exam, the id is remembered in memory and the derived tick is no longer applied or
 * written for it (until the app process restarts).
 */
class ExamsViewModel(private val container: AppContainer) : ViewModel() {
    private val repo = container.repo
    private val _today = MutableStateFlow(container.today())
    private val autoUntickedPrefs = container.appContext.getSharedPreferences("exam_auto_completion", android.content.Context.MODE_PRIVATE)
    private val _unticked = MutableStateFlow(
        autoUntickedPrefs.getStringSet("unticked_exam_ids", emptySet()).orEmpty()
            .mapNotNull { it.toIntOrNull() }.toSet()
    )
    private val _message = MutableStateFlow<String?>(null)
    private val autoWritten = HashSet<Int>()

    val message: StateFlow<String?> = _message

    init {
        viewModelScope.launch {
            while (true) {
                delay(60_000)
                val t = container.today()
                if (t != _today.value) _today.value = t
            }
        }
        viewModelScope.launch {
            combine(repo.config, repo.log, _unticked) { c, log, un -> Triple(c, log, un) }.collect { (c, log, un) ->
                for (e in c.exams) {
                    if (!e.done && e.id !in un && isAuto(c, log, e) && autoWritten.add(e.id)) {
                        try {
                            repo.setExamDone(e.id, true)
                        } catch (ex: CancellationException) {
                            throw ex
                        } catch (ex: Exception) {
                            _message.value = "Could not save the exam tick: ${ex.message ?: "unknown error"}"
                        }
                    }
                }
            }
        }
    }

    val ui: StateFlow<ExamsUi> = combine(repo.config, repo.log, _today, _unticked) { c, log, today, un ->
        build(c, log, today, un)
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ExamsUi.Loading)

    private fun isAuto(c: PlanConfig, log: List<DayLog>, e: Exam): Boolean =
        e.roundId == c.settings.paceRoundId && log.any { it.date == e.date && it.mock != null }

    private fun build(c: PlanConfig, log: List<DayLog>, today: LocalDate, unticked: Set<Int>): ExamsUi {
        return try {
            val header = ScreenLogic.header(c, today)
            val rowsAll = c.exams.sortedBy { it.date }.map { e ->
                val auto = isAuto(c, log, e)
                ExamRow(e, e.done || (auto && e.id !in unticked), auto, false)
            }
            val nextId = rowsAll.firstOrNull { !it.done && !it.exam.date.isBefore(today) }?.exam?.id
            val rows = rowsAll.map { it.copy(isNext = it.exam.id == nextId) }
            val groups = c.rounds.map { r ->
                RoundGroup(r, rows.filter { it.exam.roundId == r.id }, r.id == c.settings.paceRoundId)
            }
            ExamsUi.Ready(header.title, header.subtitle, ScreenLogic.banner(c, log, today), groups, c.exams.size)
        } catch (e: Exception) {
            ExamsUi.Error(e.message ?: "The plan could not be evaluated")
        }
    }

    fun setDone(row: ExamRow, checked: Boolean) {
        val id = row.exam.id
        if (!checked && row.autoDone) {
            _unticked.update { updated ->
                (updated + id).also { ids ->
                    autoUntickedPrefs.edit().putStringSet("unticked_exam_ids", ids.map { it.toString() }.toSet()).apply()
                }
            }
        }
        if (checked) {
            _unticked.update { updated ->
                (updated - id).also { ids ->
                    autoUntickedPrefs.edit().putStringSet("unticked_exam_ids", ids.map { it.toString() }.toSet()).apply()
                }
            }
        }
        viewModelScope.launch {
            try {
                repo.setExamDone(id, checked)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _message.value = "Could not save: ${e.message ?: "unknown error"}"
            }
        }
    }

    fun setScore(id: Int, text: String) {
        viewModelScope.launch {
            try {
                repo.setExamScore(id, text.trim().ifEmpty { null })
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _message.value = "Could not save: ${e.message ?: "unknown error"}"
            }
        }
    }

    fun consumeMessage() {
        _message.value = null
    }
}
