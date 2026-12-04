package com.studytracker.residency.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.studytracker.residency.data.AppContainer
import com.studytracker.residency.domain.ThemeMode
import com.studytracker.residency.ui.appViewModel
import com.studytracker.residency.ui.common.LoadingState
import com.studytracker.residency.ui.components.AppTopBar
import com.studytracker.residency.ui.components.PreviewBox
import com.studytracker.residency.ui.components.ResponsiveContent
import com.studytracker.residency.ui.theme.AppDimens

@Composable
fun SettingsScreen(container: AppContainer, onBack: () -> Unit, onOpenImport: () -> Unit) {
    val vm = appViewModel(container) { SettingsViewModel(it) }
    val config by vm.config.collectAsStateWithLifecycle()
    val editor by vm.segmentEditor.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val snack = remember { SnackbarHostState() }

    LaunchedEffect(message) {
        val m = message
        if (m != null) {
            snack.showSnackbar(m)
            vm.consumeMessage()
        }
    }

    val c = config
    SettingsFrame(snackbar = snack, onBack = onBack, loading = c == null) {
        if (c != null) {
            PlanSection(c, vm, onOpenImport)
            RoundsSection(c, vm)
            MocksSection(c, vm)
            GroupsSection(c, editor, vm)
            SubjectsSection(c, vm)
            AppearanceSection(c, vm)
            ReminderSection(c, vm)
            BackupSection(vm, "residency-backup-${container.today()}.json")
        }
    }
}

@Composable
internal fun SettingsFrame(
    snackbar: SnackbarHostState,
    onBack: () -> Unit,
    loading: Boolean,
    body: @Composable ColumnScope.() -> Unit
) {
    Box(Modifier.fillMaxSize()) {
        ResponsiveContent {
            AppTopBar(title = "Settings", onOpenSettings = null, onBack = onBack)
            if (loading) {
                LoadingState(Modifier.weight(1f))
            } else {
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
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
        Box(Modifier.height(360.dp)) { SettingsFrame(remember { SnackbarHostState() }, {}, loading = true) {} }
    }
}

@Preview(showBackground = true, heightDp = 400)
@Composable
private fun SettingsPreviewDark() {
    PreviewBox(ThemeMode.DARK) {
        Box(Modifier.height(360.dp)) { SettingsFrame(remember { SnackbarHostState() }, {}, loading = true) {} }
    }
}
