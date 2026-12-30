package com.mcqbooks.study.ui

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import com.mcqbooks.study.ui.book.BookViewModel
import com.mcqbooks.study.ui.exam.ExamsScreen
import com.mcqbooks.study.ui.book.ChapterListScreen
import com.mcqbooks.study.ui.browse.BrowseScreen
import com.mcqbooks.study.ui.fix.ChapterManagerScreen
import com.mcqbooks.study.ui.fix.PageViewerScreen
import com.mcqbooks.study.ui.facts.FactsReaderScreen
import com.mcqbooks.study.ui.library.LibraryScreen
import com.mcqbooks.study.ui.library.LibraryViewModel
import com.mcqbooks.study.ui.plan.PlanSettingsScreen
import com.mcqbooks.study.ui.plan.PlanStatsScreen
import com.mcqbooks.study.ui.plan.ExamCalendarScreen
import com.mcqbooks.study.ui.settings.SettingsScreen
import com.mcqbooks.study.ui.settings.SettingsViewModel
import com.mcqbooks.study.ui.study.StudyScreen
import com.mcqbooks.study.ui.study.StudyViewModel

/**
 * Screens: library, settings, chapter list of a book, browse grid of a chapter, chapter manager
 * (fixing extraction), page viewer, study session. Leaving a screen returns to where it was opened from.
 */
@Composable
fun AppRoot(
    libraryViewModel: LibraryViewModel,
    bookViewModel: BookViewModel,
    studyViewModel: StudyViewModel,
    settingsViewModel: SettingsViewModel,
) {
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showExams by rememberSaveable { mutableStateOf(false) }
    var showFacts by rememberSaveable { mutableStateOf(false) }
    var showPlan by rememberSaveable { mutableStateOf(false) }
    var showPlanSettings by rememberSaveable { mutableStateOf(false) }
    var showPlanStats by rememberSaveable { mutableStateOf(false) }
    var showCalendar by rememberSaveable { mutableStateOf(false) }
    var bookId by rememberSaveable { mutableStateOf<Long?>(null) }
    var browseChapter by rememberSaveable { mutableStateOf<Int?>(null) }
    var manageChapter by rememberSaveable { mutableStateOf<Int?>(null) }
    var viewerPage by rememberSaveable { mutableStateOf<Int?>(null) }
    var sessionKey by rememberSaveable { mutableStateOf<String?>(null) }
    // Keeps scroll positions while another screen is shown.
    val stateHolder = rememberSaveableStateHolder()

    val book = bookId
    val session = sessionKey
    val browse = browseChapter
    val manage = manageChapter
    val viewer = viewerPage
    when {
        showExams -> {
            BackHandler { showExams = false }
            stateHolder.SaveableStateProvider("exams") { ExamsScreen(onBack = { showExams = false }) }
        }

        showFacts -> {
            BackHandler { showFacts = false }
            stateHolder.SaveableStateProvider("facts") { FactsReaderScreen(onBack = { showFacts = false }) }
        }

        showSettings -> {
            BackHandler { showSettings = false }
            stateHolder.SaveableStateProvider("settings") {
                SettingsScreen(settingsViewModel, onBack = { showSettings = false })
            }
        }

        showPlan -> {
            val leave = {
                studyViewModel.close()
                stateHolder.removeState("plan")
                showPlan = false
            }
            BackHandler(onBack = leave)
            stateHolder.SaveableStateProvider("plan") {
                StudyScreen(studyViewModel, bookViewModel, bookId = -1L, sessionKey = "plan", onBack = leave)
            }
        }

        showPlanSettings -> {
            BackHandler { showPlanSettings = false }
            stateHolder.SaveableStateProvider("plan-settings") {
                PlanSettingsScreen(onBack = { showPlanSettings = false })
            }
        }

        showPlanStats -> {
            BackHandler { showPlanStats = false }
            stateHolder.SaveableStateProvider("plan-stats") {
                PlanStatsScreen(onBack = { showPlanStats = false })
            }
        }

        showCalendar -> {
            BackHandler { showCalendar = false }
            stateHolder.SaveableStateProvider("calendar") { ExamCalendarScreen(onBack = { showCalendar = false }) }
        }

        book == null -> stateHolder.SaveableStateProvider("library") {
            LibraryScreen(
                viewModel = libraryViewModel,
                onOpenBook = { bookId = it },
                onOpenSettings = { showSettings = true },
                onOpenFacts = { showFacts = true },
                onOpenExams = { showExams = true },
                onOpenPlan = { showPlan = true },
                onOpenPlanSettings = { showPlanSettings = true },
                onOpenPlanStats = { showPlanStats = true },
                onOpenCalendar = { showCalendar = true },
            )
        }

        session != null -> {
            val stateKey = "study-$book-$session"
            val leave = {
                studyViewModel.close()
                stateHolder.removeState(stateKey)
                sessionKey = null
            }
            BackHandler(onBack = leave)
            stateHolder.SaveableStateProvider(stateKey) {
                StudyScreen(studyViewModel, bookViewModel, bookId = book, sessionKey = session, onBack = leave)
            }
        }

        viewer != null -> {
            BackHandler { viewerPage = null }
            stateHolder.SaveableStateProvider("viewer-$book") {
                PageViewerScreen(
                    bookId = book,
                    startPage = viewer,
                    onBack = { viewerPage = null },
                )
            }
        }

        manage != null -> {
            BackHandler { manageChapter = null }
            stateHolder.SaveableStateProvider("manage-$book-$manage") {
                ChapterManagerScreen(
                    bookId = book,
                    chapter = manage,
                    onBack = { manageChapter = null },
                    onOpenPage = { viewerPage = it },
                )
            }
        }

        browse != null -> {
            BackHandler { browseChapter = null }
            stateHolder.SaveableStateProvider("browse-$book-$browse") {
                BrowseScreen(
                    viewModel = bookViewModel,
                    bookId = book,
                    chapter = browse,
                    onStudy = { sessionKey = it },
                    onBack = { browseChapter = null },
                )
            }
        }

        else -> {
            BackHandler { bookId = null }
            stateHolder.SaveableStateProvider("book-$book") {
                ChapterListScreen(
                    viewModel = bookViewModel,
                    bookId = book,
                    onStudy = { sessionKey = it },
                    onBrowse = { browseChapter = it },
                    onBack = { bookId = null },
                    onManage = { manageChapter = it },
                )
            }
        }
    }
}
