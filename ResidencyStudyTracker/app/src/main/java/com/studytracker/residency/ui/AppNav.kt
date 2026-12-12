package com.studytracker.residency.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Alignment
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
import com.studytracker.residency.ui.anki.AnkiDashboardScreen
import com.studytracker.residency.ui.anki.PaceMonitorSettingsScreen
import com.studytracker.residency.ui.imports.ImportScreen
import com.studytracker.residency.ui.log.LogScreen
import com.studytracker.residency.ui.progress.ProgressScreen
import com.studytracker.residency.ui.settings.SettingsScreen
import com.studytracker.residency.ui.theme.LocalAppColors
import com.studytracker.residency.ui.theme.appTween
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.studytracker.residency.ui.today.TodayScreen
import com.studytracker.residency.ui.onboarding.OnboardingScreen

/** Navigation route names. The four tabs are in [tabs]; Settings and Import are pushed on top. */
object Routes {
    const val TODAY = "today"
    const val PROGRESS = "progress"
    const val EXAMS = "exams"
    const val LOG = "log"
    const val ANKI = "anki"
    const val ANKI_TIMER_SETTINGS = "anki_timer_settings"
    const val ANKI_SETTINGS = "anki_settings"
    const val SUBJECTS = "subjects"
    const val SETTINGS = "settings"
    const val IMPORT = "import"

    val tabs: List<String> = listOf(TODAY, ANKI, PROGRESS, EXAMS, LOG)
}

private sealed interface StartupState {
    data object Loading : StartupState
    data object NoPlan : StartupState
    data object Ready : StartupState
    data class Unreadable(val message: String) : StartupState
}

private data class TabItem(
    val route: String,
    @StringRes val label: Int,
    @DrawableRes val icon: Int
)

/** +1 for moving forward through the tab row, -1 for moving backward, 0 otherwise. */
private fun tabMotionDirection(fromRoute: String?, toRoute: String?): Int {
    val from = Routes.tabs.indexOf(fromRoute)
    val to = Routes.tabs.indexOf(toRoute)
    return if (from < 0 || to < 0 || from == to) 0 else if (to > from) 1 else -1
}

private val TabItems = listOf(
    TabItem(Routes.TODAY, R.string.tab_today, R.drawable.ic_today),
    TabItem(Routes.ANKI, R.string.tab_anki, R.drawable.ic_anki),
    TabItem(Routes.PROGRESS, R.string.tab_progress, R.drawable.ic_progress),
    TabItem(Routes.EXAMS, R.string.tab_exams, R.drawable.ic_exams),
    TabItem(Routes.LOG, R.string.tab_log, R.drawable.ic_log)
)

/**
 * Root navigation. A bottom NavigationBar with five tabs (Today, Anki, Progress, Exams, Log);
 * tab state is saved and restored when switching. Settings opens from each tab's top bar icon,
 * Import opens from Settings. Starts on Today.
 *
 * Insets: tab screens only need AppTopBar (status bar); the bottom bar and the keyboard are
 * handled here. Settings and Import are shown without the bottom bar and get the navigation bar
 * inset from this file.
 */
@Composable
fun AppNav(container: AppContainer, modifier: Modifier = Modifier) {
    var startup by remember(container) { mutableStateOf<StartupState>(StartupState.Loading) }
    val startupScope = androidx.compose.runtime.rememberCoroutineScope()
    val checkStartup: () -> Unit = {
        startup = StartupState.Loading
        startupScope.launch {
            startup = try {
                if (!container.hasPlan()) StartupState.NoPlan
                else {
                    container.verifyExistingPlan()
                    StartupState.Ready
                }
            } catch (e: Exception) {
                StartupState.Unreadable(e.message ?: "The saved plan or reading log could not be read.")
            }
        }
    }
    LaunchedEffect(container) { checkStartup() }
    when (val state = startup) {
        StartupState.Loading -> {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Checking your saved study data…") }
            return
        }
        StartupState.NoPlan -> {
            OnboardingScreen(container = container, onComplete = { startup = StartupState.Ready })
            return
        }
        is StartupState.Unreadable -> {
            StartupRecoveryScreen(container, state.message, checkStartup) { startup = StartupState.Ready }
            return
        }
        StartupState.Ready -> Unit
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
            // Restrained directional motion keeps tab changes responsive and professional.
            enterTransition = {
                val direction = tabMotionDirection(initialState.destination.route, targetState.destination.route)
                if (direction == 0) fadeIn(tween(durationMillis = 180))
                else slideInHorizontally(tween(durationMillis = 220)) { width -> direction * (width / 5) } +
                    fadeIn(tween(durationMillis = 180, delayMillis = 20), initialAlpha = 0.92f)
            },
            exitTransition = {
                val direction = tabMotionDirection(initialState.destination.route, targetState.destination.route)
                if (direction == 0) fadeOut(tween(durationMillis = 160))
                else slideOutHorizontally(tween(durationMillis = 220)) { width -> -direction * (width / 5) } +
                    fadeOut(tween(durationMillis = 160))
            },
            popEnterTransition = {
                val direction = tabMotionDirection(initialState.destination.route, targetState.destination.route)
                if (direction == 0) fadeIn(tween(durationMillis = 180))
                else slideInHorizontally(tween(durationMillis = 220)) { width -> direction * (width / 5) } +
                    fadeIn(tween(durationMillis = 180, delayMillis = 20), initialAlpha = 0.92f)
            },
            popExitTransition = {
                val direction = tabMotionDirection(initialState.destination.route, targetState.destination.route)
                if (direction == 0) fadeOut(tween(durationMillis = 160))
                else slideOutHorizontally(tween(durationMillis = 220)) { width -> -direction * (width / 5) } +
                    fadeOut(tween(durationMillis = 160))
            }
        ) {
            composable(Routes.TODAY) {
                TodayScreen(container = container, onOpenSettings = openSettings)
            }
            composable(Routes.PROGRESS) {
                ProgressScreen(container = container, onOpenSettings = openSettings)
            }
            composable(Routes.EXAMS) {
                ExamsScreen(container = container, onOpenSettings = openSettings)
            }
            composable(Routes.LOG) {
                LogScreen(container = container, onOpenSettings = openSettings)
            }
            composable(Routes.ANKI) {
                AnkiDashboardScreen(
                    onOpenSettings = openSettings,
                    onAssignParentCards = {
                        navController.navigate(Routes.ANKI_SETTINGS) { launchSingleTop = true }
                    }
                )
            }
            composable(
                route = Routes.ANKI_SETTINGS,
                enterTransition = { slideInHorizontally(appTween()) { it / 4 } + fadeIn(appTween()) },
                exitTransition = { slideOutHorizontally(appTween()) { -it / 4 } + fadeOut(appTween()) },
                popEnterTransition = { slideInHorizontally(appTween()) { -it / 4 } + fadeIn(appTween()) },
                popExitTransition = { slideOutHorizontally(appTween()) { it / 4 } + fadeOut(appTween()) }
            ) {
                Box(Modifier.fillMaxSize().background(colors.background).navigationBarsPadding()) {
                    AnkiScreen(
                        onOpenSettings = openSettings,
                        onOpenTimerSettings = { navController.navigate(Routes.ANKI_TIMER_SETTINGS) { launchSingleTop = true } },
                        settingsOnly = true,
                        onBack = { navController.popBackStack() }
                    )
                }
            }
            composable(
                route = Routes.ANKI_TIMER_SETTINGS,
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
                    PaceMonitorSettingsScreen(onBack = { navController.popBackStack() })
                }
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
                        isCurrent = route == Routes.SETTINGS,
                        onOpenImport = {
                            navController.navigate(Routes.IMPORT) { launchSingleTop = true }
                        },
                        onOpenAnkiSettings = {
                            navController.navigate(Routes.ANKI_SETTINGS) { launchSingleTop = true }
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
                        indicatorColor = colors.highlight,
                        unselectedIconColor = colors.muted,
                        unselectedTextColor = colors.muted
                    )
                )
            }
        }
    }
}


@Composable
private fun StartupRecoveryScreen(
    container: AppContainer,
    message: String,
    onRetry: () -> Unit,
    onRecovered: () -> Unit
) {
    val context = LocalContext.current
    var status by remember { mutableStateOf<String?>(null) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                status = "Restoring backup…"
                try {
                    val json = withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                            ?: throw IllegalStateException("Could not open the selected backup file.")
                    }
                    withContext(Dispatchers.IO) {
                        (context.applicationContext as com.studytracker.residency.ResidencyApp)
                            .container.repo.importBackupJson(json)
                    }
                    onRecovered()
                } catch (e: Exception) {
                    status = "Restore failed: ${e.message ?: "invalid backup"}"
                }
            }
        }
    }
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.Start
    ) {
        Text("Your saved data needs recovery", style = androidx.compose.material3.MaterialTheme.typography.headlineSmall)
        Text(
            "Rounds detected a problem reading the existing plan or log. It will not send you through onboarding or replace your study history with an empty log.",
            modifier = Modifier.padding(top = 12.dp)
        )
        Text(message, modifier = Modifier.padding(top = 8.dp))
        status?.let { Text(it, modifier = Modifier.padding(top = 8.dp)) }
        Button(
            onClick = {
                scope.launch {
                    status = "Restoring the latest on-device snapshot…"
                    try {
                        withContext(Dispatchers.IO) { container.restoreLatestAutomaticBackup() }
                        onRecovered()
                    } catch (e: Exception) {
                        status = "Automatic restore failed: ${e.message ?: "no usable snapshot"}"
                    }
                }
            },
            modifier = Modifier.fillMaxWidth().padding(top = 20.dp)
        ) { Text("Restore latest on-device snapshot") }
        OutlinedButton(
            onClick = { importLauncher.launch(arrayOf("application/json", "*/*")) },
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
        ) { Text("Choose an external backup") }
        OutlinedButton(onClick = onRetry, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
            Text("Try again")
        }
        Text(
            "Choose the JSON backup you exported earlier. Restoring replaces the unreadable local data with the backup.",
            modifier = Modifier.padding(top = 12.dp)
        )
    }
}
