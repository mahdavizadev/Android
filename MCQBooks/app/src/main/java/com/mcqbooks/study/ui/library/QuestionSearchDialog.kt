package com.mcqbooks.study.ui.library

import com.mcqbooks.study.R
import androidx.compose.ui.res.stringResource
import com.mcqbooks.study.ui.common.McqTextButton
import com.mcqbooks.study.ui.common.McqDialog
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import com.mcqbooks.study.data.importer.QuestionSearchResult
import com.mcqbooks.study.data.importer.SearchMatchKind
import com.mcqbooks.study.ui.theme.Dimens

@Composable
internal fun QuestionSearchDialog(
    state: QuestionSearchState,
    onQueryChange: (String) -> Unit,
    onResultClick: (QuestionSearchResult) -> Unit,
    onRecoverClick: (QuestionSearchResult) -> Unit,
    onDismiss: () -> Unit,
) {
    McqDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.t_search_book_questions)) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 540.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Dimens.sm),
            ) {
                OutlinedTextField(
                    value = state.query,
                    onValueChange = onQueryChange,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text(stringResource(R.string.t_keywords_from_the_physical_book)) },
                    placeholder = { Text(stringResource(R.string.t_persian_or_english_terms)) },
                )
                state.recoveryMessage?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary) }
                when {
                    state.query.isBlank() -> Text(
                        "Searches the original Markdown text, extracted questions, and source passages around expected questions that were missed.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    state.searching -> Text(stringResource(R.string.t_searching), style = MaterialTheme.typography.bodySmall)
                    state.results.isEmpty() -> Text(
                        "No matches found. This searches original Markdown books imported into the app.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    else -> {
                        Text("${state.results.size} matches", style = MaterialTheme.typography.labelLarge)
                        state.results.forEach { result ->
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                            ) {
                                Column(
                                    modifier = Modifier.padding(Dimens.sm),
                                    verticalArrangement = Arrangement.spacedBy(Dimens.xs),
                                ) {
                                    Text(result.bookName, style = MaterialTheme.typography.titleSmall)
                                    val label = when (result.kind) {
                                        SearchMatchKind.EXTRACTED -> "Extracted question #${result.questionNumber}"
                                        SearchMatchKind.MISSING_SLOT -> "Possible missed question #${result.questionNumber}"
                                        SearchMatchKind.SOURCE_ONLY -> "Source text · not linked to an extracted question"
                                    }
                                    Text(
                                        label,
                                        color = if (result.kind == SearchMatchKind.MISSING_SLOT) MaterialTheme.colorScheme.error
                                            else MaterialTheme.colorScheme.primary,
                                        style = MaterialTheme.typography.labelMedium,
                                    )
                                    if (result.chapterTitle.isNotBlank()) {
                                        Text(result.chapterTitle, style = MaterialTheme.typography.bodySmall)
                                    } else if (result.chapter != null) {
                                        Text("Chapter ${result.chapter}", style = MaterialTheme.typography.bodySmall)
                                    }
                                    Text("Source line ${result.lineNumber}", style = MaterialTheme.typography.labelSmall)
                                    Text(
                                        result.excerpt,
                                        style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Content),
                                        maxLines = 6,
                                    )
                                    androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                                        McqTextButton(onClick = { onResultClick(result) }) { Text(stringResource(R.string.t_open_book)) }
                                        if (result.kind == SearchMatchKind.MISSING_SLOT) {
                                            McqTextButton(onClick = { onRecoverClick(result) }) { Text(stringResource(R.string.t_recover_from_source)) }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { McqTextButton(onClick = onDismiss) { Text(stringResource(R.string.t_close)) } },
    )
}
