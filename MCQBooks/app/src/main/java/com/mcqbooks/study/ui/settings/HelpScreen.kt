package com.mcqbooks.study.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.mcqbooks.study.R
import com.mcqbooks.study.ui.common.BackButton
import com.mcqbooks.study.ui.common.McqTopBar
import com.mcqbooks.study.ui.theme.Dimens

private val TOPICS = listOf(
    R.string.help_final70_title to R.array.help_final70,
    R.string.help_bars_title to R.array.help_bars,
    R.string.help_lines_title to R.array.help_lines,
    R.string.help_menu_title to R.array.help_menu,
    R.string.help_app_title to R.array.help_app,
    R.string.help_backup_title to R.array.help_backup,
)

/** Plain instructions, one topic open at a time. */
@Composable
fun HelpScreen(onClose: () -> Unit) {
    var open by rememberSaveable { mutableStateOf(0) }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize()) {
                McqTopBar(navigationIcon = { BackButton(onClose) }, title = { Text(stringResource(R.string.help_title)) })
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Dimens.md)) {
                    TOPICS.forEachIndexed { index, (title, body) ->
                        Text(
                            stringResource(title),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.fillMaxWidth().clickable { open = if (open == index) -1 else index }
                                .heightIn(min = 48.dp).padding(vertical = 12.dp),
                        )
                        if (open == index) Column(Modifier.padding(bottom = Dimens.md), verticalArrangement = Arrangement.spacedBy(Dimens.sm)) {
                            stringArrayResource(body).forEach { Text(it, style = MaterialTheme.typography.bodyLarge) }
                        }
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}
