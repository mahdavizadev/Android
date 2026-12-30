package com.mcqbooks.study.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.mcqbooks.study.R
import com.mcqbooks.study.ui.theme.Dimens

/** A long form as a whole screen: Cancel on top, one scrolling column, the main button at the bottom. */
@Composable
fun FullScreenForm(title: String, onClose: () -> Unit, bottom: @Composable () -> Unit, content: @Composable () -> Unit) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().imePadding()) {
                McqTopBar(
                    title = { Text(title, maxLines = 2) },
                    navigationIcon = { McqTextButton(onClick = onClose) { Text(stringResource(R.string.common_cancel)) } },
                )
                Column(
                    Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(Dimens.md),
                    verticalArrangement = Arrangement.spacedBy(Dimens.sm),
                ) { content() }
                Column(Modifier.fillMaxWidth().padding(Dimens.md)) { bottom() }
            }
        }
    }
}

/** The heading of one numbered step in a form. */
@Composable
fun StepTitle(number: Int, text: String) {
    Row(Modifier.padding(top = Dimens.sm), horizontalArrangement = Arrangement.spacedBy(Dimens.sm)) {
        Text("$number.", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        Text(text, style = MaterialTheme.typography.titleMedium)
    }
}
