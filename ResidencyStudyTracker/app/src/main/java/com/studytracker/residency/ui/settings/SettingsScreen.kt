package com.studytracker.residency.ui.settings

import com.studytracker.residency.ui.components.Collapsible

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.studytracker.residency.R
import com.studytracker.residency.data.AppContainer
import com.studytracker.residency.domain.ThemeMode
import com.studytracker.residency.ui.appViewModel
import com.studytracker.residency.ui.common.LoadingState
import com.studytracker.residency.ui.components.AppCard
import com.studytracker.residency.ui.components.AppTopBar
import com.studytracker.residency.ui.components.PreviewBox
import com.studytracker.residency.ui.components.ResponsiveContent
import com.studytracker.residency.ui.theme.AppDimens
import com.studytracker.residency.ui.theme.AppText
import com.studytracker.residency.ui.theme.LocalAppColors

private enum class SettingsPage(val title: String, val description: String) {
    PLAN("Study plan", "Exam date, pace, rounds, groups and books"),
    DAILY_GOALS("Daily goals", "What counts each day"),
    ANKI("Anki", "Decks, book matching and timer"),
    APP("App", "Today screen, appearance, reminders and backup")
}

@Composable
fun SettingsScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onOpenImport: () -> Unit,
    onOpenAnkiSettings: () -> Unit = {},
    isCurrent: Boolean = true
) {
    val vm = appViewModel(container) { SettingsViewModel(it) }
    val config by vm.config.collectAsStateWithLifecycle()
    val editor by vm.segmentEditor.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val snack = remember { SnackbarHostState() }
    var pageName by rememberSaveable { mutableStateOf<String?>(null) }
    val page = SettingsPage.entries.firstOrNull { it.name == pageName }

    BackHandler(enabled = isCurrent && page != null) { pageName = null }

    LaunchedEffect(message) {
        val m = message
        if (m != null) {
            snack.showSnackbar(m)
            vm.consumeMessage()
        }
    }

    val c = config
    SettingsFrame(
        snackbar = snack,
        title = page?.title ?: "Settings",
        onBack = { if (page != null) pageName = null else onBack() },
        loading = c == null
    ) {
        if (c != null) {
            if (page == null) {
                SettingsPage.entries.forEach { item ->
                    SettingsPageRow(item) {
                        if (item == SettingsPage.ANKI) onOpenAnkiSettings() else pageName = item.name
                    }
                }
            } else {
                when (page) {
                    SettingsPage.PLAN -> {
                        PlanSection(c, vm, onOpenImport)
                        Collapsible("rounds and mock days") {
                            RoundsSection(c, vm)
                            MocksSection(c, vm)
                        }
                        Collapsible("reading groups") { GroupsSection(c, editor, vm) }
                        Collapsible("books and page counts") { SubjectsSection(c, vm) }
                    }
                    SettingsPage.DAILY_GOALS -> DailyGoalsSection(c, container)
                    SettingsPage.ANKI -> Unit
                    SettingsPage.APP -> {
                        TodayDisplaySection()
                        AppearanceSection(c, vm)
                        ReminderSection(c, vm)
                        BackupSection(vm, "residency-backup-${container.today()}.json")
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsPageRow(page: SettingsPage, onClick: () -> Unit) {
    val colors = LocalAppColors.current
    AppCard(contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 60.dp).clickable(onClick = onClick),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(Modifier.size(42.dp), contentAlignment = Alignment.Center) {
                Icon(
                    painter = painterResource(
                        when (page) {
                            SettingsPage.PLAN -> R.drawable.ic_today
                            SettingsPage.DAILY_GOALS -> R.drawable.ic_progress
                            SettingsPage.ANKI -> R.drawable.ic_anki
                            SettingsPage.APP -> R.drawable.ic_settings
                        }
                    ),
                    contentDescription = null,
                    tint = colors.brand,
                    modifier = Modifier.size(25.dp)
                )
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(page.title, style = MaterialTheme.typography.titleMedium)
                Text(page.description, style = AppText.caption, color = colors.muted)
            }
            Text("›", style = MaterialTheme.typography.headlineMedium, color = colors.muted)
        }
    }
}

@Composable
internal fun SettingsFrame(
    snackbar: SnackbarHostState,
    title: String = "Settings",
    onBack: () -> Unit,
    loading: Boolean,
    body: @Composable ColumnScope.() -> Unit
) {
    Box(Modifier.fillMaxSize()) {
        ResponsiveContent {
            AppTopBar(title = title, onOpenSettings = null, onBack = onBack)
            if (loading) {
                LoadingState(Modifier.weight(1f))
            } else {
                Column(
                    Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                        .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(AppDimens.Space * 1.5f)
                ) { body() }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }
}

@Preview(showBackground = true, heightDp = 400)
@Composable
private fun SettingsPreviewLight() {
    PreviewBox(ThemeMode.LIGHT) {
        Box(Modifier.height(360.dp)) { SettingsFrame(remember { SnackbarHostState() }, onBack = {}, loading = true) {} }
    }
}

@Preview(showBackground = true, heightDp = 400)
@Composable
private fun SettingsPreviewDark() {
    PreviewBox(ThemeMode.DARK) {
        Box(Modifier.height(360.dp)) { SettingsFrame(remember { SnackbarHostState() }, onBack = {}, loading = true) {} }
    }
}
