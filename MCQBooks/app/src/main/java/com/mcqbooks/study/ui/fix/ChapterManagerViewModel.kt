package com.mcqbooks.study.ui.fix

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mcqbooks.study.McqApp
import com.mcqbooks.study.R
import com.mcqbooks.study.data.repo.ChapterSummary
import com.mcqbooks.study.data.repo.QuestionRow
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

internal enum class QuestionFilter { ALL, FLAGGED, NO_ANSWER }

/** State and actions of the chapter manager. Everything comes live from the library repository. */
internal class ChapterManagerViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as McqApp
    private val library get() = app.library

    private val _summary = MutableStateFlow<ChapterSummary?>(null)
    val summary: StateFlow<ChapterSummary?> = _summary.asStateFlow()

    /** null while loading; removed questions are included. */
    private val _rows = MutableStateFlow<List<QuestionRow>?>(null)
    val rows: StateFlow<List<QuestionRow>?> = _rows.asStateFlow()

    private val _bookDir = MutableStateFlow<File?>(null)
    val bookDir: StateFlow<File?> = _bookDir.asStateFlow()

    private val _filter = MutableStateFlow(QuestionFilter.ALL)
    val filter: StateFlow<QuestionFilter> = _filter.asStateFlow()

    private val _errors = Channel<String>(Channel.BUFFERED)
    val errors = _errors.receiveAsFlow()

    private var bound: Pair<Long, Int>? = null
    private var jobs: List<Job> = emptyList()
    private var bookId = 0L

    fun bind(bookId: Long, chapter: Int) {
        if (bound == (bookId to chapter)) return
        bound = bookId to chapter
        this.bookId = bookId
        jobs.forEach { it.cancel() }
        _summary.value = null
        _rows.value = null
        jobs = listOf(
            viewModelScope.launch {
                val info = safe { library.bookInfo(bookId) }
                _bookDir.value = info?.let { bookFolder(app, it.dirName) }
            },
            viewModelScope.launch {
                library.questions(bookId, chapter, true)
                    .catch { report(it) }
                    .collect { _rows.value = it }
            },
            viewModelScope.launch {
                library.chapters(bookId)
                    .catch { report(it) }
                    .collect { list -> _summary.value = list.firstOrNull { it.chapter == chapter } }
            },
        )
    }

    fun setFilter(value: QuestionFilter) {
        _filter.value = value
    }

    fun remove(questionId: String) {
        viewModelScope.launch { safe { library.setRemoved(bookId, questionId, true) } }
    }

    fun restore(questionId: String) {
        viewModelScope.launch { safe { library.setRemoved(bookId, questionId, false) } }
    }

    fun deleteForever(questionId: String) {
        viewModelScope.launch { safe { library.deleteManualQuestion(bookId, questionId) } }
    }

    fun setAnswer(questionId: String, label: String?) {
        viewModelScope.launch { safe { library.setAnswerLabel(bookId, questionId, label) } }
    }

    fun setActual(value: Int?) {
        val chapter = bound?.second ?: return
        viewModelScope.launch { safe { library.setActualCount(bookId, chapter, value) } }
    }

    fun setVerified(value: Boolean) {
        val chapter = bound?.second ?: return
        viewModelScope.launch { safe { library.setForcedVerified(bookId, chapter, value) } }
    }

    private suspend fun <T> safe(block: suspend () -> T): T? =
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            report(e)
            null
        }

    private fun report(e: Throwable) {
        _errors.trySend(app.getString(R.string.fix_error, e.message ?: e.javaClass.simpleName))
    }
}
