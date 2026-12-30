package com.mcqbooks.study.ui.settings

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mcqbooks.study.McqApp
import com.mcqbooks.study.R
import com.mcqbooks.study.data.settings.ThemeMode
import com.mcqbooks.study.data.settings.ThemePalette
import com.mcqbooks.study.data.settings.QuestionTextSize
import com.mcqbooks.study.data.importer.QuestionRecoveryService
import com.mcqbooks.study.data.repo.LibraryBook
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class SettingsViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as McqApp
    private val settings = app.settings

    val keepScreenOn: StateFlow<Boolean> = settings.keepScreenOn
    val haptics: StateFlow<Boolean> = settings.haptics
    val autoNext: StateFlow<Boolean> = settings.autoNext
    val themeMode: StateFlow<ThemeMode> = settings.themeMode
    val themePalette: StateFlow<ThemePalette> = settings.themePalette
    val amoled: StateFlow<Boolean> = settings.amoled
    val appFont = settings.appFont
    fun setAppFont(value: com.mcqbooks.study.data.settings.AppFont) = settings.setAppFont(value)
    val dynamicColor: StateFlow<Boolean> = settings.dynamicColor
    val questionTextSize: StateFlow<QuestionTextSize> = settings.questionTextSize
    val libraryBooks: StateFlow<List<LibraryBook>> = app.library.books()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val mutableBusy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = mutableBusy.asStateFlow()

    private val mutableMessage = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = mutableMessage.asStateFlow()

    fun setKeepScreenOn(value: Boolean) = settings.setKeepScreenOn(value)
    fun setHaptics(value: Boolean) = settings.setHaptics(value)
    fun setAutoNext(value: Boolean) = settings.setAutoNext(value)
    fun setThemeMode(value: ThemeMode) = settings.setThemeMode(value)
    fun setThemePalette(value: ThemePalette) = settings.setThemePalette(value)
    fun setAmoled(value: Boolean) = settings.setAmoled(value)
    fun setDynamicColor(value: Boolean) = settings.setDynamicColor(value)
    fun setQuestionTextSize(value: QuestionTextSize) = settings.setQuestionTextSize(value)

    fun clearMessage() {
        if (!mutableBusy.value) mutableMessage.value = null
    }

    fun exportProgress(uri: Uri) = runTask(R.string.progress_export_failed) {
        val result = app.progressStore.export(uri)
        app.getString(R.string.progress_exported, result.questions, result.books)
    }

    fun addAiQuestion(bookId: Long, chapter: Int, afterQuestion: Int, json: String) =
        runTask(R.string.question_recovery_failed) {
            val draft = QuestionRecoveryService(getApplication(), app.database)
                .fromAiJson(json, chapter, afterQuestion + 1)
            app.library.addRecoveredQuestion(
                bookId = bookId, chapter = chapter, afterQuestion = afterQuestion,
                chapterTitle = draft.chapterTitle, stem = draft.stem, options = draft.options,
                answerLabel = draft.answerLabel, source = draft.source,
            )
            "Question ${afterQuestion + 1} added. Following questions in the chapter were renumbered."
        }

    fun backupExams(uri: Uri) = runTask(R.string.exam_backup_failed) {
        withContext(Dispatchers.IO) {
            val out = checkNotNull(app.contentResolver.openOutputStream(uri, "wt")) { "Cannot write the file" }
            app.getString(R.string.exam_backup_done, out.use { app.exams.backup(it) })
        }
    }

    fun restoreExams(uri: Uri) = runTask(R.string.exam_restore_failed) {
        withContext(Dispatchers.IO) {
            val input = checkNotNull(app.contentResolver.openInputStream(uri)) { "Cannot read the file" }
            app.getString(R.string.exam_restore_done, input.use { app.exams.restore(it) })
        }
    }

    fun importProgress(uri: Uri) = runTask(R.string.progress_import_failed) {
        val result = app.progressStore.import(uri)
        if (result.error != null) {
            app.getString(R.string.progress_bad_file, result.error)
        } else {
            var text = app.getString(R.string.progress_imported, result.updated, result.matchedBooks)
            if (result.missingBooks.isNotEmpty()) {
                text += "\n" + app.getString(R.string.progress_missing_books, result.missingBooks.joinToString(", "))
            }
            text
        }
    }

    private fun runTask(failureText: Int, block: suspend () -> String) {
        if (mutableBusy.value) return
        mutableBusy.value = true
        mutableMessage.value = null
        viewModelScope.launch {
            val text = try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                app.getString(failureText, e.message ?: e.javaClass.simpleName)
            }
            mutableMessage.value = text
            mutableBusy.value = false
        }
    }
}
