package com.mcqbooks.study.ui.library

import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import java.io.File
import com.mcqbooks.study.data.importer.libraryDir
import com.mcqbooks.study.data.repo.rememberOriginalName
import com.mcqbooks.study.data.session.ResumePoint
import com.mcqbooks.study.data.session.findResumePoint
import android.app.Application
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mcqbooks.study.McqApp
import com.mcqbooks.study.data.db.BookSummary
import com.mcqbooks.study.data.importer.ImportState
import com.mcqbooks.study.data.importer.MarkdownSearchService
import com.mcqbooks.study.data.importer.QuestionRecoveryService
import com.mcqbooks.study.data.importer.QuestionSearchResult
import com.mcqbooks.study.data.repo.LibraryBook
import com.mcqbooks.study.engine.EngineState
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

data class QuestionSearchState(
    val query: String = "",
    val results: List<QuestionSearchResult> = emptyList(),
    val searching: Boolean = false,
    val recoveryMessage: String? = null,
)

class LibraryViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as McqApp
    private val markdownSearch = MarkdownSearchService(application, app.database)
    private val recovery = QuestionRecoveryService(application, app.database)
    private val mutableQuestionSearch = MutableStateFlow(QuestionSearchState())
    val questionSearch = mutableQuestionSearch.asStateFlow()
    private var searchJob: Job? = null

    /** null while the list is loading. */
    val books: StateFlow<List<BookSummary>?> = app.database.bookDao().observeSummaries()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** The library as shown on screen, with chapter and source information. null while loading. */
    val libraryBooks: StateFlow<List<LibraryBook>?> = app.library.books()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val libraryPrefs = application.getSharedPreferences("library_prefs", Context.MODE_PRIVATE)

    /** Compose state, not a flow, so typing in the search field never moves the cursor. */
    var listState by mutableStateOf(LibraryListState())
        private set
    var lastBookId by mutableStateOf(libraryPrefs.getLong("last_book_id", -1L))
        private set

    fun changeList(state: LibraryListState) {
        listState = state
    }

    fun markOpened(bookId: Long) {
        lastBookId = bookId
        libraryPrefs.edit().putLong("last_book_id", bookId).apply()
    }

    val importState: StateFlow<ImportState> = app.importManager.state
    val engineState: StateFlow<EngineState> = app.engine.state
    val haptics: StateFlow<Boolean> = app.settings.haptics

    suspend fun renameBook(bookId: Long, newName: String): Result<Unit> = runCatching {
        val cleanName = newName.trim()
        require(cleanName.isNotEmpty()) { "Book name cannot be empty." }
        val current = app.database.bookDao().findById(bookId) ?: error("Book not found.")
        val duplicate = app.database.bookDao().findByName(cleanName)
        require(duplicate == null || duplicate.id == bookId) { "A book with this name already exists." }
        if (cleanName != current.name) {
            withContext(Dispatchers.IO) { rememberOriginalName(File(libraryDir(app), current.dirName), current.name) }
        }
        app.database.bookDao().renameBook(bookId, cleanName)
    }

    fun importFolder(treeUri: Uri) = app.importManager.start(treeUri)
    fun importTextPackage(fileUri: Uri) = app.importManager.startTextPackage(fileUri)

    fun saveMdExpectedCounts(chapters: Int, counts: List<Int>) {
        val prefs = getApplication<android.app.Application>().getSharedPreferences("md_expected", android.content.Context.MODE_PRIVATE)
        prefs.edit().putInt("chapters", chapters).putString("counts", counts.joinToString(",")).apply()
    }
    suspend fun resumePoint(bookId: Long): ResumePoint? = findResumePoint(app.database, bookId)

    fun resumeImport() = app.importManager.resume()
    fun dismissImportCard() = app.importManager.dismiss()

    fun searchQuestions(query: String) {
        searchJob?.cancel()
        if (query.isBlank()) {
            mutableQuestionSearch.value = QuestionSearchState(query = query)
            return
        }
        mutableQuestionSearch.value = mutableQuestionSearch.value.copy(query = query, searching = true)
        searchJob = viewModelScope.launch {
            delay(180)
            val results = runCatching { markdownSearch.search(query) }.getOrDefault(emptyList())
            if (mutableQuestionSearch.value.query == query) {
                mutableQuestionSearch.value = QuestionSearchState(query = query, results = results)
            }
        }
    }

    fun clearQuestionSearch() {
        searchJob?.cancel()
        mutableQuestionSearch.value = QuestionSearchState()
    }

    fun recoverFromSource(result: QuestionSearchResult) {
        if (result.kind != com.mcqbooks.study.data.importer.SearchMatchKind.MISSING_SLOT || result.chapter == null || result.questionNumber == null) return
        viewModelScope.launch {
            mutableQuestionSearch.value = mutableQuestionSearch.value.copy(recoveryMessage = "Recovering from original Markdown…")
            val outcome = runCatching {
                val info = app.library.bookInfo(result.bookId) ?: error("Book not found")
                val draft = recovery.automatic(info.dirName, result.chapter, result.questionNumber)
                app.library.addRecoveredQuestion(
                    bookId = result.bookId, chapter = draft.chapter, afterQuestion = draft.number - 1,
                    chapterTitle = draft.chapterTitle, stem = draft.stem, options = draft.options,
                    answerLabel = draft.answerLabel, source = draft.source,
                )
            }
            mutableQuestionSearch.value = mutableQuestionSearch.value.copy(
                recoveryMessage = outcome.fold({ "Recovered question #${result.questionNumber}. Subsequent questions were renumbered." }, { "Automatic recovery could not safely parse this question: ${it.message ?: "unknown error"}" }),
            )
            if (outcome.isSuccess) searchQuestions(mutableQuestionSearch.value.query)
        }
    }

    fun addPdf(uri: Uri, chapterMapJson: String? = null) = app.engine.addPdf(uri, chapterMapJson)
    fun addPictureFolder(treeUri: Uri) = app.engine.addPictureFolder(treeUri)
    fun cancelEngine() = app.engine.cancel()
    fun dismissEngine() = app.engine.dismiss()
}
