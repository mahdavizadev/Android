package com.mcqbooks.study.ui.fix

import android.app.Application
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mcqbooks.study.McqApp
import com.mcqbooks.study.R
import com.mcqbooks.study.data.repo.BookInfo
import com.mcqbooks.study.data.repo.NormBox
import com.mcqbooks.study.data.repo.QuestionRow
import com.mcqbooks.study.engine.BookPages
import com.mcqbooks.study.engine.EngineState
import com.mcqbooks.study.engine.ManualCut
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val RENDER_WIDTH = 2000

internal class PageViewerViewModel(application: Application) : AndroidViewModel(application) {

    enum class Phase { LOADING, NOT_FOUND, NO_SOURCE, READY }
    enum class Step { NONE, QUESTION, ANSWER, PREVIEW }

    data class Attach(
        val requested: Boolean = false,
        val page: Int = 0,
        val pageCount: Int = 0,
        val failure: String? = null,
    )

    data class Preview(
        val loading: Boolean,
        val cut: ManualCut? = null,
        val error: String? = null,
        val conflict: Boolean = false,
    )

    data class UiState(
        val phase: Phase = Phase.LOADING,
        val page: Int = 0,
        val pageCount: Int = 0,
        val chapter: Int = 0,
        val bitmap: ImageBitmap? = null,
        val pageError: Boolean = false,
        val bookDir: File? = null,
        val step: Step = Step.NONE,
        val questionBox: NormBox? = null,
        val answerBox: NormBox? = null,
        val letter: String? = null,
        val preview: Preview? = null,
        val saving: Boolean = false,
        val attach: Attach = Attach(),
    )

    private val app = application as McqApp
    private val library get() = app.library
    private val engine get() = app.engine

    private val _ui = MutableStateFlow(UiState())
    val ui: StateFlow<UiState> = _ui.asStateFlow()

    private val _rows = MutableStateFlow<List<QuestionRow>>(emptyList())
    val rows: StateFlow<List<QuestionRow>> = _rows.asStateFlow()

    private val _events = Channel<String>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    private var started = false
    private var bookId = 0L
    private var info: BookInfo? = null
    private var pages: BookPages? = null
    private val lock = Any()
    private var loadJob: Job? = null
    private var pageJob: Job? = null
    private var rowsJob: Job? = null
    private var cutJob: Job? = null
    private var attachRequested = false
    private var sawRunning = false

    fun start(bookId: Long, startPage: Int) {
        if (started) return
        started = true
        this.bookId = bookId
        viewModelScope.launch { engine.state.collect { onEngine(it) } }
        load(startPage)
    }

    // ---------- loading ----------

    private fun load(page: Int) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _ui.update { it.copy(phase = Phase.LOADING) }
            val i = safe { library.bookInfo(bookId) }
            if (i == null) {
                _ui.update { it.copy(phase = Phase.NOT_FOUND) }
                return@launch
            }
            info = i
            val dir = bookFolder(app, i.dirName)
            val opened = safe { engine.openPages(bookId) }
            withContext(Dispatchers.IO) {
                synchronized(lock) {
                    pages?.close()
                    pages = opened
                }
            }
            if (opened == null) {
                _ui.update { it.copy(phase = Phase.NO_SOURCE, bookDir = dir) }
                return@launch
            }
            val count = if (opened.count > 0) opened.count else i.pages.size
            _ui.update { it.copy(phase = Phase.READY, bookDir = dir, pageCount = count) }
            showPage(page.coerceIn(0, maxOf(0, count - 1)))
        }
    }

    private fun showPage(p: Int) {
        val chapter = info?.pages?.getOrNull(p)?.chapter ?: 0
        _ui.update { it.copy(page = p, chapter = chapter, bitmap = null, pageError = false) }
        _rows.value = emptyList()
        rowsJob?.cancel()
        rowsJob = viewModelScope.launch {
            library.questionsOnPage(bookId, p)
                .catch { report(it) }
                .collect { _rows.value = it }
        }
        pageJob?.cancel()
        pageJob = viewModelScope.launch {
            val bitmap = withContext(Dispatchers.IO) {
                try {
                    synchronized(lock) { pages?.render(p, RENDER_WIDTH) }
                } catch (t: Throwable) {
                    null
                }
            }
            _ui.update { it.copy(bitmap = bitmap?.asImageBitmap(), pageError = bitmap == null) }
        }
    }

    fun goToPage(index: Int) {
        val s = _ui.value
        if (s.step != Step.NONE || index !in 0 until s.pageCount || index == s.page) return
        showPage(index)
    }

    // ---------- add question flow ----------

    fun startAdd() {
        _ui.update {
            it.copy(step = Step.QUESTION, questionBox = null, answerBox = null, letter = null, preview = null)
        }
    }

    fun setBox(box: NormBox) {
        _ui.update { s ->
            when (s.step) {
                Step.QUESTION -> s.copy(questionBox = box)
                Step.ANSWER -> s.copy(answerBox = box)
                else -> s
            }
        }
    }

    fun pickLetter(letter: String) {
        _ui.update { it.copy(letter = if (it.letter == letter) null else letter) }
    }

    fun nextStep() {
        val s = _ui.value
        when (s.step) {
            Step.QUESTION -> if (s.questionBox?.isUsable() == true) _ui.update { it.copy(step = Step.ANSWER) }
            Step.ANSWER -> toPreview()
            else -> Unit
        }
    }

    /** System back and the Back/Cancel buttons. */
    fun stepBack() {
        when (_ui.value.step) {
            Step.NONE -> Unit
            Step.QUESTION -> cancelAdd()
            Step.ANSWER -> _ui.update { it.copy(step = Step.QUESTION) }
            Step.PREVIEW -> redo()
        }
    }

    private fun toPreview() {
        val s = _ui.value
        val questionBox = s.questionBox ?: return
        val answerBox: NormBox? = if (s.answerBox?.isUsable() == true) s.answerBox else null
        _ui.update { it.copy(step = Step.PREVIEW, preview = Preview(loading = true)) }
        cutJob?.cancel()
        cutJob = viewModelScope.launch {
            try {
                val cut = engine.cutManual(bookId, s.page, questionBox, answerBox)
                val clash = _rows.value.any { it.questionId == cut.id }
                _ui.update { it.copy(preview = Preview(loading = false, cut = cut, conflict = clash)) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _ui.update {
                    it.copy(preview = Preview(loading = false, error = e.message ?: e.javaClass.simpleName))
                }
            }
        }
    }

    /** Back to the first step with the rectangles kept so they can be adjusted. */
    fun redo() {
        if (_ui.value.saving) return
        cutJob?.cancel()
        discardCut(_ui.value.preview)
        _ui.update { it.copy(step = Step.QUESTION, preview = null) }
    }

    fun cancelAdd() {
        if (_ui.value.saving) return
        cutJob?.cancel()
        discardCut(_ui.value.preview)
        _ui.update {
            it.copy(step = Step.NONE, questionBox = null, answerBox = null, letter = null, preview = null)
        }
    }

    fun save() {
        val s = _ui.value
        val preview = s.preview ?: return
        val cut = preview.cut ?: return
        val box = s.questionBox ?: return
        if (preview.conflict || s.saving) return
        _ui.update { it.copy(saving = true) }
        viewModelScope.launch {
            try {
                val label = s.letter ?: cut.answerLabel
                library.addManualQuestion(bookId, cut.id, s.page, box, cut.imagePath, label, cut.answerImagePath)
                val list = library.questions(bookId, s.chapter, false).first()
                val mine = list.firstOrNull { it.questionId == cut.id }
                val number = mine?.number
                val shifted = number != null && list.any { it.number > number }
                val message = when {
                    number == null -> app.getString(R.string.fix_added_plain)
                    s.chapter == 0 -> app.getString(
                        if (shifted) R.string.fix_added_pre_shift else R.string.fix_added_pre,
                        number,
                    )
                    else -> app.getString(
                        if (shifted) R.string.fix_added_shift else R.string.fix_added,
                        number,
                        s.chapter,
                    )
                }
                _ui.update {
                    it.copy(
                        saving = false,
                        step = Step.NONE,
                        questionBox = null,
                        answerBox = null,
                        letter = null,
                        preview = null,
                    )
                }
                _events.trySend(message)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _ui.update { it.copy(saving = false) }
                _events.trySend(app.getString(R.string.fix_save_failed, e.message ?: e.javaClass.simpleName))
            }
        }
    }

    /** Deletes the picture files of a cut that was not saved. A cut that landed on a saved question is kept. */
    private fun discardCut(preview: Preview?) {
        val cut = preview?.cut ?: return
        if (preview.conflict) return
        val dir = _ui.value.bookDir ?: return
        viewModelScope.launch(Dispatchers.IO) { deleteCutFiles(dir, cut) }
    }

    private fun deleteCutFiles(dir: File, cut: ManualCut) {
        try {
            File(dir, cut.imagePath).delete()
            cut.answerImagePath?.let { File(dir, it).delete() }
        } catch (e: Exception) {
            // A leftover file is harmless.
        }
    }

    // ---------- book without pages ----------

    fun attachPdf(uri: Uri) {
        attachRequested = true
        sawRunning = false
        _ui.update { it.copy(attach = Attach(requested = true)) }
        engine.attachPdf(bookId, uri)
    }

    fun dismissAttachError() {
        attachRequested = false
        _ui.update { it.copy(attach = Attach()) }
        engine.dismiss()
    }

    private fun onEngine(s: EngineState) {
        if (!attachRequested) return
        when (s) {
            is EngineState.Running -> {
                sawRunning = true
                _ui.update { it.copy(attach = Attach(requested = true, page = s.page, pageCount = s.pageCount)) }
            }
            is EngineState.Finished -> {
                if (s.bookId == bookId) {
                    finishAttach()
                    engine.dismiss()
                }
            }
            is EngineState.Failed -> {
                attachRequested = false
                _ui.update { it.copy(attach = Attach(failure = s.log.takeLast(400))) }
            }
            is EngineState.Idle -> {
                if (sawRunning) finishAttach()
            }
        }
    }

    private fun finishAttach() {
        attachRequested = false
        sawRunning = false
        _ui.update { it.copy(attach = Attach()) }
        load(_ui.value.page)
    }

    // ---------- helpers ----------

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
        _events.trySend(app.getString(R.string.fix_error, e.message ?: e.javaClass.simpleName))
    }

    override fun onCleared() {
        val s = _ui.value
        val cut = s.preview?.cut
        val dir = s.bookDir
        if (cut != null && dir != null && !s.saving && s.preview?.conflict != true) {
            deleteCutFiles(dir, cut)
        }
        super.onCleared()
        synchronized(lock) {
            pages?.close()
            pages = null
        }
    }
}
