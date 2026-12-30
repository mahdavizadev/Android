package com.mcqbooks.study.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import com.mcqbooks.study.R
import com.mcqbooks.study.ui.common.LocalOpenSettings
import com.mcqbooks.study.ui.common.McqIcon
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

private enum class Tab(val label: String, val icon: Int) {
    TODAY("Today", R.drawable.ic_today),
    BOOKS("Books", R.drawable.ic_menu_book),
    EXAMS("Exams", R.drawable.ic_quiz),
    FACTS("Facts", R.drawable.ic_lightbulb),
}

/** A screen opened above a tab. */
private sealed class Screen : java.io.Serializable {
    data object Settings : Screen()
    data object Plan : Screen()
    data object PlanSettings : Screen()
    data object PlanStats : Screen()
    data object Calendar : Screen()
    data class Chapters(val book: Long) : Screen()
    data class Browse(val book: Long, val chapter: Int) : Screen()
    data class Manage(val book: Long, val chapter: Int) : Screen()
    data class Viewer(val book: Long, val page: Int) : Screen()
    data class Study(val book: Long, val session: String) : Screen()
}

private val StackSaver = listSaver<androidx.compose.runtime.snapshots.SnapshotStateList<Screen>, Screen>(
    save = { it.toList() },
    restore = { it.toMutableStateList() },
)

/** Four tabs with one back stack above them. Back returns to where a screen was opened from. */
@Composable
fun AppRoot(
    libraryViewModel: LibraryViewModel,
    bookViewModel: BookViewModel,
    studyViewModel: StudyViewModel,
    settingsViewModel: SettingsViewModel,
) {
    var tab by rememberSaveable { mutableStateOf(Tab.TODAY) }
    val stack = rememberSaveable(saver = StackSaver) { emptyList<Screen>().toMutableStateList() }
    // Keeps scroll positions while another screen is shown.
    val stateHolder = rememberSaveableStateHolder()
    // Exams and Facts have inner pages of their own, where the tabs are hidden.
    var examsAtRoot by remember { mutableStateOf(true) }
    var factsAtRoot by remember { mutableStateOf(true) }

    val top = stack.lastOrNull()
    val key = top?.toString() ?: "tab-${tab.name}"
    val showTabs = top == null && (tab != Tab.EXAMS || examsAtRoot) && (tab != Tab.FACTS || factsAtRoot)

    fun open(screen: Screen) { stack.add(screen) }
    fun back() {
        val closing = stack.removeLastOrNull() ?: return
        if (closing is Screen.Plan || closing is Screen.Study) {
            studyViewModel.close()
            stateHolder.removeState(closing.toString())
        }
    }

    // A short fade in; Compose skips it when animations are removed in Android.
    val alpha = remember(key) { Animatable(0f) }
    LaunchedEffect(key) { alpha.animateTo(1f, tween(150)) }

    // Declared first, so a screen's own back handling wins.
    BackHandler(enabled = top == null && tab != Tab.TODAY) { tab = Tab.TODAY }
    BackHandler(enabled = top != null) { back() }

    CompositionLocalProvider(LocalOpenSettings provides { open(Screen.Settings) }) {
        Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            val inner = if (showTabs) Modifier.consumeWindowInsets(WindowInsets.navigationBars) else Modifier
            Box(Modifier.weight(1f).then(inner).graphicsLayer { this.alpha = alpha.value }) {
                stateHolder.SaveableStateProvider(key) {
                    when (top) {
                        null -> when (tab) {
                            Tab.TODAY, Tab.BOOKS -> LibraryScreen(
                                viewModel = libraryViewModel,
                                todayTab = tab == Tab.TODAY,
                                onOpenBook = { open(Screen.Chapters(it)) },
                                // Back from the questions returns to the book.
                                onResumeBook = { book, session -> open(Screen.Chapters(book)); open(Screen.Study(book, session)) },
                                onOpenPlan = { open(Screen.Plan) },
                                onOpenPlanSettings = { open(Screen.PlanSettings) },
                                onOpenPlanStats = { open(Screen.PlanStats) },
                                onOpenCalendar = { open(Screen.Calendar) },
                            )
                            Tab.EXAMS -> ExamsScreen(onBack = { tab = Tab.TODAY }, onRoot = { examsAtRoot = it })
                            Tab.FACTS -> FactsReaderScreen(onBack = { tab = Tab.TODAY }, onRoot = { factsAtRoot = it })
                        }
                        Screen.Settings -> SettingsScreen(settingsViewModel, onBack = ::back)
                        Screen.Plan -> StudyScreen(studyViewModel, bookViewModel, bookId = -1L, sessionKey = "plan", onBack = ::back, onOpenSession = {})
                        Screen.PlanSettings -> PlanSettingsScreen(onBack = ::back)
                        Screen.PlanStats -> PlanStatsScreen(onBack = ::back)
                        Screen.Calendar -> ExamCalendarScreen(onBack = ::back)
                        is Screen.Study -> StudyScreen(studyViewModel, bookViewModel, bookId = top.book, sessionKey = top.session, onBack = ::back, onOpenSession = {
                            stateHolder.removeState(top.toString())
                            stack[stack.lastIndex] = Screen.Study(top.book, it)
                        })
                        is Screen.Viewer -> PageViewerScreen(bookId = top.book, startPage = top.page, onBack = ::back)
                        is Screen.Manage -> ChapterManagerScreen(
                            bookId = top.book,
                            chapter = top.chapter,
                            onBack = ::back,
                            onOpenPage = { open(Screen.Viewer(top.book, it)) },
                        )
                        is Screen.Browse -> BrowseScreen(
                            viewModel = bookViewModel,
                            bookId = top.book,
                            chapter = top.chapter,
                            onStudy = { open(Screen.Study(top.book, it)) },
                            onBack = ::back,
                        )
                        is Screen.Chapters -> ChapterListScreen(
                            viewModel = bookViewModel,
                            bookId = top.book,
                            onStudy = { open(Screen.Study(top.book, it)) },
                            onBrowse = { open(Screen.Browse(top.book, it)) },
                            onBack = ::back,
                            onManage = { open(Screen.Manage(top.book, it)) },
                        )
                    }
                }
            }
            if (showTabs) NavigationBar {
                Tab.entries.forEach {
                    NavigationBarItem(
                        selected = tab == it,
                        onClick = { tab = it },
                        icon = { McqIcon(it.icon, null) },
                        label = { Text(it.label) },
                    )
                }
            }
        }
    }
}
