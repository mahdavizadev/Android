package com.mcqbooks.study.ui.plan

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mcqbooks.study.McqApp
import com.mcqbooks.study.data.plan.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Keeps the last Today numbers, so the screen is drawn at once when you come back to it. */
class TodayViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as McqApp
    private val repository = PlanRepository(app.database)
    private val today = MutableStateFlow<TodaySummary?>(null)
    val summary = today.asStateFlow()
    private val exam = MutableStateFlow<Pair<String, String?>>("Exam calendar" to null)

    /** Title and exam name of the next-exam row. */
    val nextExamRow = exam.asStateFlow()

    fun refresh() {
        viewModelScope.launch {
            today.value = repository.summary()
            val day = studyDay(System.currentTimeMillis())
            val next = nextExam(decodeCalendar(app.database.planDao().get(CALENDAR_KEY)), day)
            exam.value = if (next == null) "Exam calendar" to null else {
                val left = next.start - day
                "Next exam ${if (left == 0L) "today" else "in $left days"}" to next.name
            }
        }
    }

    fun change(more: Int = 0, skip: Long? = null) = act {
        if (skip == null) repository.change(more = more) else repository.change(skip = skip)
    }

    fun rebuild() = act { repository.rebuild() }

    private fun act(block: suspend () -> Unit) {
        viewModelScope.launch {
            block()
            today.value = repository.summary()
        }
    }
}
