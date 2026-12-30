package com.mcqbooks.study.ui.book

import com.mcqbooks.study.R
import androidx.compose.ui.res.stringResource
import com.mcqbooks.study.ui.common.McqButton
import com.mcqbooks.study.ui.common.McqOutlinedButton
import com.mcqbooks.study.ui.common.McqTextButton
import com.mcqbooks.study.ui.common.McqDialog
import com.mcqbooks.study.ui.common.McqBottomSheet
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.mcqbooks.study.ui.theme.Dimens
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookAuditSheet(viewModel: BookViewModel, bookId: Long, onDismiss: () -> Unit) {
    var rows by remember { mutableStateOf<List<AuditQuestion>>(emptyList()) }
    var selected by remember { mutableStateOf<Set<String>>(emptySet()) }
    var edit by remember { mutableStateOf<AuditQuestion?>(null) }
    var stem by remember { mutableStateOf("") }
    var optionA by remember { mutableStateOf("") }
    var optionB by remember { mutableStateOf("") }
    var optionC by remember { mutableStateOf("") }
    var optionD by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    suspend fun reload() { rows = viewModel.auditQuestions(bookId); selected = emptySet() }
    LaunchedEffect(bookId) { reload() }

    McqBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = Dimens.md).padding(bottom = Dimens.lg), verticalArrangement = Arrangement.spacedBy(Dimens.sm)) {
            Text(stringResource(R.string.t_book_verification), style = MaterialTheme.typography.titleLarge)
            Text(stringResource(R.string.v_questions_need_review_missing_answers, (rows.size).toString()), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                Checkbox(checked = rows.isNotEmpty() && selected.size == rows.size, onCheckedChange = { selected = if (it) rows.map { q -> q.questionId }.toSet() else emptySet() })
                Text(stringResource(R.string.t_select_all))
                Text(stringResource(R.string.v_selected, (selected.size).toString()), style = MaterialTheme.typography.bodySmall)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Dimens.sm)) {
                McqButton(onClick = { scope.launch { viewModel.acceptAuditQuestions(bookId, selected); reload() } }, enabled = selected.isNotEmpty()) { Text(stringResource(R.string.t_accept_selected)) }
                McqOutlinedButton(onClick = { scope.launch { viewModel.rejectAuditQuestions(bookId, selected); reload() } }, enabled = selected.isNotEmpty()) { Text(stringResource(R.string.t_reject_selected)) }
            }
            if (rows.isEmpty()) {
                Text(stringResource(R.string.t_no_suspicious_questions_remain_in), modifier = Modifier.padding(vertical = Dimens.lg), color = MaterialTheme.colorScheme.primary)
            } else {
                LazyColumn(modifier = Modifier.heightIn(max = 520.dp), verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                    items(rows, key = { it.questionId }) { q ->
                        Column(Modifier.fillMaxWidth().padding(vertical = Dimens.xs)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked = q.questionId in selected, onCheckedChange = { checked -> selected = if (checked) selected + q.questionId else selected - q.questionId })
                                Column(Modifier.weight(1f)) {
                                    Text(stringResource(R.string.v_chapter_question, (q.chapter).toString(), (q.number).toString()), style = MaterialTheme.typography.titleSmall)
                                    Text(q.flags.joinToString(" · "), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                                }
                                McqTextButton(enabled = q.stem.isNotBlank(), onClick = { edit = q; stem = q.stem; optionA = q.options.firstOrNull { it.first == "الف" }?.second.orEmpty(); optionB = q.options.firstOrNull { it.first == "ب" }?.second.orEmpty(); optionC = q.options.firstOrNull { it.first == "ج" }?.second.orEmpty(); optionD = q.options.firstOrNull { it.first == "د" }?.second.orEmpty() }) { Text(stringResource(R.string.t_edit)) }
                            }
                            if (q.stem.isNotBlank()) Text(q.stem, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(start = 52.dp, end = Dimens.sm))
                        }
                    }
                }
            }
        }
    }

    edit?.let { q ->
        McqDialog(
            onDismissRequest = { edit = null },
            title = { Text(stringResource(R.string.v_edit_question, (q.number).toString())) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                    OutlinedTextField(value = stem, onValueChange = { stem = it }, label = { Text(stringResource(R.string.t_question)) }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = optionA, onValueChange = { optionA = it }, label = { Text("الف") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = optionB, onValueChange = { optionB = it }, label = { Text("ب") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = optionC, onValueChange = { optionC = it }, label = { Text("ج") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = optionD, onValueChange = { optionD = it }, label = { Text("د") }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                McqTextButton(onClick = {
                    edit = null
                    scope.launch {
                        viewModel.updateAuditQuestion(bookId, q.questionId, stem, listOf("الف" to optionA, "ب" to optionB, "ج" to optionC, "د" to optionD))
                        reload()
                    }
                }, enabled = stem.isNotBlank()) { Text(stringResource(R.string.t_save_edit)) }
            },
            dismissButton = { McqTextButton(onClick = { edit = null }) { Text(stringResource(R.string.t_cancel)) } },
        )
    }
}
