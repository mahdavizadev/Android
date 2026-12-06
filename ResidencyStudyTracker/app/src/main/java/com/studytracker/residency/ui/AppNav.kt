package com.studytracker.residency.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.studytracker.residency.R
import com.studytracker.residency.data.AppContainer
import com.studytracker.residency.ui.exams.ExamsScreen
import com.studytracker.residency.ui.anki.AnkiScreen
import com.studytracker.residency.ui.imports.ImportScreen
import com.studytracker.residency.ui.log.LogScreen
import com.studytracker.residency.ui.progress.ProgressScreen
import com.studytracker.residency.ui.settings.SettingsScreen
import com.studytracker.residency.ui.subjects.SubjectsScreen
import com.studytracker.residency.ui.theme.LocalAppColors
import com.studytracker.residency.ui.theme.appTween
import com.studytracker.residency.ui.today.TodayScreen
import com.studytracker.residency.ui.onboarding.OnboardingScreen

/** Navigation route names. The four tabs are in [tabs]; Settings and Import are pushed on top. */
object Routes {
    const val TODAY = "today"
    const val PROGRESS = "progress"
    const val EXAMS = "exams"
    const val LOG = "log"
    const val ANKI = "anki"
    const val SUBJECTS = "subjects"
    const val SETTINGS = "settings"
    const val IMPORT = "import"

    val tabs: List<String> = listOf(TODAY, PROGRESS, SUBJECTS, EXAMS, LOG, ANKI)
}

private data class TabItem(
    val route: String,
    @StringRes val label: Int,
    @DrawableRes val icon: Int
)

private val TabItems = listOf(
    TabItem(Routes.TODAY, R.string.tab_today, R.drawable.ic_today),
    TabItem(Routes.PROGRESS, R.string.tab_progress, R.drawable.ic_progress),
    TabItem(Routes.SUBJECTS, R.string.tab_subjects, R.drawable.ic_subjects),
    TabItem(Routes.EXAMS, R.string.tab_exams, R.drawable.ic_exams),
    TabItem(Routes.LOG, R.string.tab_log, R.drawable.ic_log),
    TabItem(Routes.ANKI, R.string.tab_anki, R.drawable.ic_anki)
)

/**
 * Root navigation. A bottom NavigationBar with exactly four tabs (Today, Progress, Exams, Log);
 * tab state is saved and restored when switching. Settings opens from each tab's top bar icon,
 * Import opens from Settings. Starts on Today.
 *
 * Insets: tab screens only need AppTopBar (status bar); the bottom bar and the keyboard are
 * handled here. Settings and Import are shown without the bottom bar and get the navigation bar
 * inset from this file.
 */
@Composable
fun AppNav(container: AppContainer, modifier: Modifier = Modifier) {
    val plan by remember(container) { container.repo.config }.collectAsStateWithLifecycle(initialValue = null)
    if (plan == null) {
        OnboardingScreen(container = container, onComplete = {})
        return
    }
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val route = backStackEntry?.destination?.route
    val showBottomBar = route == null || route in Routes.tabs
    val colors = LocalAppColors.current
    val swipeThreshold = with(LocalDensity.current) { 72.dp.toPx() }

    val navigateToTab: (String) -> Unit = { target ->
        navController.navigate(target) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    val openSettings: () -> Unit = {
        navController.navigate(Routes.SETTINGS) { launchSingleTop = true }
    }

    Scaffold(
        modifier = modifier,
        containerColor = colors.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            AnimatedVisibility(
                visible = showBottomBar,
                enter = expandVertically(appTween()) + fadeIn(appTween()),
                exit = shrinkVertically(appTween()) + fadeOut(appTween())
            ) {
                AppBottomBar(navController = navController, currentRoute = route)
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Routes.TODAY,
            modifier = Modifier
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .imePadding()
                .pointerInput(route) {
                    val activeRoute = route
                    if (activeRoute != null && activeRoute in Routes.tabs) {
                        var dragDistance = 0f
                        detectHorizontalDragGestures(
                            onHorizontalDrag = { change, amount ->
                                change.consume()
                                dragDistance += amount
                            },
                            onDragEnd = {
                                val currentIndex = Routes.tabs.indexOf(activeRoute)
                                if (kotlin.math.abs(dragDistance) >= swipeThreshold && currentIndex >= 0) {
                                    val targetIndex = if (dragDistance < 0) currentIndex + 1 else currentIndex - 1
                                    Routes.tabs.getOrNull(targetIndex)?.let(navigateToTab)
                                }
                                dragDistance = 0f
                            },
                            onDragCancel = { dragDistance = 0f }
                        )
                    }
                },
            enterTransition = { fadeIn(appTween()) },
            exitTransition = { fadeOut(appTween()) },
            popEnterTransition = { fadeIn(appTween()) },
            popExitTransition = { fadeOut(appTween()) }
        ) {
            composable(Routes.TODAY) {
                TodayScreen(container = container, onOpenSettings = openSettings)
            }
            composable(Routes.PROGRESS) {
                ProgressScreen(container = container, onOpenSettings = openSettings)
            }
            composable(Routes.SUBJECTS) {
                SubjectsScreen(container = container, onOpenSettings = openSettings)
            }
            composable(Routes.EXAMS) {
                ExamsScreen(container = container, onOpenSettings = openSettings)
            }
            composable(Routes.LOG) {
                LogScreen(container = container, onOpenSettings = openSettings)
            }
            composable(Routes.ANKI) {
                AnkiScreen(onOpenSettings = openSettings)
            }
            composable(
                route = Routes.SETTINGS,
                enterTransition = { slideInHorizontally(appTween()) { it / 4 } + fadeIn(appTween()) },
                exitTransition = { slideOutHorizontally(appTween()) { -it / 4 } + fadeOut(appTween()) },
                popEnterTransition = { slideInHorizontally(appTween()) { -it / 4 } + fadeIn(appTween()) },
                popExitTransition = { slideOutHorizontally(appTween()) { it / 4 } + fadeOut(appTween()) }
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(colors.background)
                        .navigationBarsPadding()
                ) {
                    SettingsScreen(
                        container = container,
                        onBack = { navController.popBackStack() },
                        onOpenImport = {
                            navController.navigate(Routes.IMPORT) { launchSingleTop = true }
                        }
                    )
                }
            }
            composable(
                route = Routes.IMPORT,
                enterTransition = { slideInHorizontally(appTween()) { it / 4 } + fadeIn(appTween()) },
                exitTransition = { slideOutHorizontally(appTween()) { -it / 4 } + fadeOut(appTween()) },
                popEnterTransition = { slideInHorizontally(appTween()) { -it / 4 } + fadeIn(appTween()) },
                popExitTransition = { slideOutHorizontally(appTween()) { it / 4 } + fadeOut(appTween()) }
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(colors.background)
                        .navigationBarsPadding()
                ) {
                    ImportScreen(
                        container = container,
                        onBack = { navController.popBackStack() }
                    )
                }
            }
        }
    }
}

@Composable
private fun AppBottomBar(navController: NavHostController, currentRoute: String?) {
    val colors = LocalAppColors.current
    Column(modifier = Modifier.background(colors.surface)) {
        HorizontalDivider(thickness = 1.dp, color = colors.outline)
        NavigationBar(
            containerColor = colors.surface,
            contentColor = colors.text,
            tonalElevation = 0.dp
        ) {
            TabItems.forEach { item ->
                NavigationBarItem(
                    selected = currentRoute == item.route,
                    onClick = {
                        navController.navigate(item.route) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    icon = {
                        Icon(
                            painter = painterResource(item.icon),
                            contentDescription = null
                        )
                    },
                    label = { Text(stringResource(item.label)) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = colors.text,
                        selectedTextColor = colors.text,
                        indicatorColor = colors.outline,
                        unselectedIconColor = colors.muted,
                        unselectedTextColor = colors.muted
                    )
                )
            }
        }
    }
}
