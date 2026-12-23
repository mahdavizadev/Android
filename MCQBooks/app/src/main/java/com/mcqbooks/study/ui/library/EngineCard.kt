package com.mcqbooks.study.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import com.mcqbooks.study.R
import com.mcqbooks.study.engine.EngineState
import com.mcqbooks.study.engine.FailReason
import com.mcqbooks.study.ui.common.PillTone
import com.mcqbooks.study.ui.common.SoftProgress
import com.mcqbooks.study.ui.common.StatusPill
import com.mcqbooks.study.ui.theme.Dimens

/**
 * Progress, result or failure of the extraction engine. Shows nothing while the engine is idle.
 * [onOpenBook] is null where opening the finished book makes no sense (already inside it).
 */
@Composable
fun EngineCard(
    state: EngineState,
    onCancel: () -> Unit,
    onDismiss: () -> Unit,
    onOpenBook: ((Long) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    if (state is EngineState.Idle) return
    var showLog by rememberSaveable { mutableStateOf(false) }
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(Dimens.corner),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Column(
            modifier = Modifier.padding(Dimens.lg),
            verticalArrangement = Arrangement.spacedBy(Dimens.sm),
        ) {
            when (state) {
                EngineState.Idle -> Unit

                is EngineState.Running -> {
                    Text(
                        text = stringResource(R.string.ui_engine_running, state.bookName),
                        style = MaterialTheme.typography.titleMedium.copy(textDirection = TextDirection.Content),
                    )
                    SoftProgress(
                        fraction = if (state.pageCount <= 0) 0f else state.page.toFloat() / state.pageCount,
                    )
                    Text(
                        text = stringResource(
                            R.string.ui_engine_page,
                            state.page,
                            state.pageCount,
                            state.questions,
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        text = stringResource(R.string.import_keep_open),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) }
                    }
                }

                is EngineState.Finished -> {
                    StatusPill(
                        text = if (state.chapterMapWarning == null) stringResource(R.string.ui_engine_done_pill) else "Chapter count check",
                        icon = if (state.chapterMapWarning == null) R.drawable.ic_ui_check else R.drawable.ic_ui_warning,
                        tone = if (state.chapterMapWarning == null) PillTone.Success else PillTone.Warning,
                    )
                    Text(
                        text = stringResource(R.string.ui_engine_done, state.bookName, state.questions),
                        style = MaterialTheme.typography.titleMedium.copy(textDirection = TextDirection.Content),
                    )
                    state.chapterMapWarning?.let { warning ->
                        Text(warning, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        Text("Copy Fix-problems AI prompt below, or use Settings recover.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        val clip = androidx.compose.ui.platform.LocalClipboardManager.current
                        TextButton(onClick = { clip.setText(androidx.compose.ui.text.AnnotatedString("Return a JSON array of MCQs. Each: stem, options (>=2), chapter, qid. No answers.")) }) { Text("Copy Fix-problems AI prompt") }
                    }
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextButton(onClick = onDismiss) { Text(stringResource(R.string.dismiss)) }
                        if (onOpenBook != null) {
                            Button(
                                onClick = {
                                    onOpenBook(state.bookId)
                                    onDismiss()
                                },
                                shape = RoundedCornerShape(Dimens.cornerSm),
                            ) { Text(stringResource(R.string.ui_engine_open)) }
                        }
                    }
                }

                is EngineState.Failed -> {
                    // A scan that finished but found nothing is a warning with its diagnostics shown
                    // right away, not a crash log hidden behind a button, and never a green success.
                    val empty = state.reason != FailReason.Error
                    StatusPill(
                        text = stringResource(if (empty) R.string.ui_engine_empty_pill else R.string.ui_engine_failed_pill),
                        icon = R.drawable.ic_ui_warning,
                        tone = if (empty) PillTone.Warning else PillTone.Danger,
                    )
                    Text(
                        text = stringResource(
                            if (empty) R.string.ui_engine_empty else R.string.ui_engine_failed,
                            state.bookName,
                        ),
                        style = MaterialTheme.typography.titleMedium.copy(textDirection = TextDirection.Content),
                    )
                    if (empty) {
                        Text(
                            text = stringResource(
                                if (state.reason == FailReason.NoQuestionsKept) {
                                    R.string.ui_engine_empty_kept
                                } else {
                                    R.string.ui_engine_empty_unchanged
                                },
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    if (showLog || empty) {
                        Text(
                            text = state.log,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 220.dp)
                                .verticalScroll(rememberScrollState()),
                        )
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        if (!empty) {
                            TextButton(onClick = { showLog = !showLog }) {
                                Text(
                                    stringResource(
                                        if (showLog) R.string.ui_engine_hide_log else R.string.ui_engine_show_log,
                                    ),
                                )
                            }
                        }
                        TextButton(onClick = onDismiss) { Text(stringResource(R.string.dismiss)) }
                    }
                }
            }
        }
    }
}
