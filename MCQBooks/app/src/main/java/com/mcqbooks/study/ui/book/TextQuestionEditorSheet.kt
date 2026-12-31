package com.mcqbooks.study.ui.book

import androidx.compose.ui.res.stringResource
import com.mcqbooks.study.ui.common.McqButton
import com.mcqbooks.study.ui.common.StepTitle
import com.mcqbooks.study.ui.common.FullScreenForm
import androidx.compose.ui.platform.LocalContext
import com.mcqbooks.study.ui.common.McqOutlinedButton
import com.mcqbooks.study.ui.common.McqTextButton
import com.mcqbooks.study.ui.common.McqDialog
import com.mcqbooks.study.ui.common.McqBottomSheet
import com.mcqbooks.study.ui.common.IconLabel
import com.mcqbooks.study.R
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import org.json.JSONObject
import com.mcqbooks.study.data.repo.ChapterSummary
import com.mcqbooks.study.ui.theme.Dimens
import com.mcqbooks.study.data.exam.PERSIAN_LABELS
import com.mcqbooks.study.data.exam.answerKey
import com.mcqbooks.study.data.exam.editorLabels
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TextQuestionEditorSheet(
    viewModel: BookViewModel,
    bookId: Long,
    chapters: List<ChapterSummary>,
    initialQuestionId: String? = null,
    onDismiss: () -> Unit,
) {
    var rows by remember { mutableStateOf<List<AuditQuestion>>(emptyList()) }
    var selectedChapter by rememberSaveable { mutableStateOf<Int?>(null) }
    var editing by remember { mutableStateOf<AuditQuestion?>(null) }
    var adding by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<AuditQuestion?>(null) }
    var renumberFollowing by rememberSaveable { mutableStateOf(true) }
    var stem by rememberSaveable { mutableStateOf("") }
    var labels by rememberSaveable { mutableStateOf(PERSIAN_LABELS) }
    var texts by rememberSaveable { mutableStateOf(List(4) { "" }) }
    var source by rememberSaveable { mutableStateOf("") }
    var chapterTitle by rememberSaveable { mutableStateOf("") }
    var answer by rememberSaveable { mutableStateOf<String?>(null) }
    var numberText by rememberSaveable { mutableStateOf("") }
    var answerMenu by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var aiJson by rememberSaveable { mutableStateOf("") }
    var aiImportOpen by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    suspend fun reload() { rows = viewModel.allTextQuestions(bookId) }
    /** Puts a question (or an empty new one) into the form. */
    fun fill(question: AuditQuestion?) {
        stem = question?.stem.orEmpty()
        source = question?.source.orEmpty()
        labels = question?.let { editorLabels(it.options, it.answerLabel) } ?: PERSIAN_LABELS
        texts = labels.map { label -> question?.options?.firstOrNull { it.first == label }?.second.orEmpty() }
        answer = answerKey(question?.answerLabel, labels)
    }
    LaunchedEffect(bookId, initialQuestionId) {
        reload()
        val target = initialQuestionId?.let { id -> rows.firstOrNull { it.questionId == id } }
        if (target != null) {
            selectedChapter = target.chapter
            editing = target
            fill(target)
            chapterTitle = target.chapterTitle
        }
    }

    McqBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = Dimens.md).padding(bottom = Dimens.lg),
            verticalArrangement = Arrangement.spacedBy(Dimens.sm),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (selectedChapter != null) McqTextButton(onClick = { selectedChapter = null }) { Text(stringResource(R.string.t_all_chapters)) }
                Text(stringResource(R.string.t_edit_questions), style = MaterialTheme.typography.titleLarge)
            }
            if (selectedChapter == null) {
                Text(stringResource(R.string.t_choose_a_chapter_to_view), color = MaterialTheme.colorScheme.onSurfaceVariant)
                LazyColumn(Modifier.heightIn(max = 520.dp), verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                    items(chapters.filter { it.chapter > 0 }, key = { it.chapter }) { chapter ->
                        val count = rows.count { it.chapter == chapter.chapter }
                        Row(Modifier.fillMaxWidth().clickable { selectedChapter = chapter.chapter }.padding(vertical = Dimens.sm), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(stringResource(R.string.v_chapter_2, (chapter.chapter).toString()))
                            Text(stringResource(R.string.v_questions, (count).toString()), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            } else {
                val chapterRows = rows.filter { it.chapter == selectedChapter }.sortedBy { it.number }
                Text(stringResource(R.string.v_chapter_questions, (selectedChapter).toString(), (chapterRows.size).toString()), color = MaterialTheme.colorScheme.onSurfaceVariant)
                fun prepareNewQuestion(number: Int) {
                    fill(null)
                    chapterTitle = chapterRows.firstOrNull()?.chapterTitle.orEmpty()
                    numberText = number.coerceAtLeast(1).toString()
                    error = null; adding = true
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                    McqOutlinedButton(onClick = { prepareNewQuestion((chapterRows.maxOfOrNull { it.number } ?: 0) + 1) }, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.t_add_at_end)) }
                    McqOutlinedButton(onClick = { aiImportOpen = true }, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.t_import_ai_json)) }
                }
                McqOutlinedButton(onClick = { clipboard.setText(AnnotatedString(AI_QUESTION_PROMPT)) }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.t_copy_ai_question_prompt))
                }
                LazyColumn(Modifier.heightIn(max = 480.dp), verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                    items(chapterRows, key = { it.questionId }) { question ->
                        Column(Modifier.fillMaxWidth().padding(vertical = Dimens.xs)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("${question.number}.", style = MaterialTheme.typography.titleSmall)
                                Text(if (question.pictureOnly) stringResource(R.string.t_picture_question) else question.stem, Modifier.weight(1f).padding(horizontal = Dimens.sm), maxLines = 2)
                                McqTextButton(onClick = {
                                    editing = question; fill(question); chapterTitle = question.chapterTitle
                                    error = null
                                }) { Text(stringResource(R.string.t_edit)) }
                                McqTextButton(onClick = { deleting = question; renumberFollowing = true }) { Text(stringResource(R.string.t_delete), color = MaterialTheme.colorScheme.error) }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                                McqTextButton(onClick = { prepareNewQuestion(question.number) }) { IconLabel(R.drawable.ic_add, stringResource(R.string.v_insert_before)) }
                                McqTextButton(onClick = { prepareNewQuestion(question.number + 1) }) { IconLabel(R.drawable.ic_add, stringResource(R.string.v_insert_after)) }
                            }
                        }
                    }
                }
            }
        }
    }

    if (editing != null || adding) {
        FullScreenForm(
            title = if (adding) stringResource(R.string.settings_add_question_title) else stringResource(R.string.editor_edit_title, editing?.number ?: 0),
            onClose = { editing = null; adding = false },
            bottom = {
                McqButton(modifier = Modifier.fillMaxWidth(), enabled = stem.isNotBlank() || editing?.pictureOnly == true, onClick = {
                    val chapter = selectedChapter ?: return@McqButton
                    scope.launch {
                        runCatching {
                            if (adding) viewModel.addTextQuestion(
                                bookId, chapter, numberText.toIntOrNull() ?: throw IllegalArgumentException("Enter a valid question number"),
                                chapterTitle, stem, labels.zip(texts), source, answer,
                            ) else viewModel.updateTextQuestion(
                                bookId, editing!!.questionId, stem,
                                labels.zip(texts), source, answer,
                            )
                        }.onSuccess { editing = null; adding = false; error = null; reload() }
                            .onFailure { error = it.message ?: context.getString(R.string.editor_save_error) }
                    }
                }) { Text(stringResource(R.string.common_save)) }
            },
        ) {
            if (adding) OutlinedTextField(value = numberText, onValueChange = { numberText = it.filter(Char::isDigit).take(5) }, label = { Text(stringResource(R.string.t_question_number)) }, modifier = Modifier.fillMaxWidth())
            if (editing?.pictureOnly == true) Text(stringResource(R.string.t_picture_only_answer))
            else {
                OutlinedTextField(value = stem, onValueChange = { stem = it }, label = { Text(stringResource(R.string.t_question)) }, modifier = Modifier.fillMaxWidth(), minLines = 3)
                labels.forEachIndexed { index, label ->
                    OutlinedTextField(value = texts.getOrElse(index) { "" }, onValueChange = { value -> texts = texts.toMutableList().also { it[index] = value } }, label = { Text(label) }, modifier = Modifier.fillMaxWidth())
                }
                OutlinedTextField(value = source, onValueChange = { source = it }, label = { Text(stringResource(R.string.t_source)) }, modifier = Modifier.fillMaxWidth())
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                McqTextButton(onClick = { answerMenu = true }) { IconLabel(R.drawable.ic_arrow_drop_down, stringResource(R.string.x_correct_answer, answer ?: stringResource(R.string.x_none)), end = true) }
                DropdownMenu(expanded = answerMenu, onDismissRequest = { answerMenu = false }) {
                    DropdownMenuItem(text = { Text(stringResource(R.string.t_none)) }, onClick = { answer = null; answerMenu = false })
                    labels.forEach { letter -> DropdownMenuItem(text = { Text(letter) }, onClick = { answer = letter; answerMenu = false }) }
                }
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
    }

    if (aiImportOpen) {
        FullScreenForm(
            title = stringResource(R.string.ai_title),
            onClose = { aiImportOpen = false; error = null },
            bottom = {
                McqButton(modifier = Modifier.fillMaxWidth(), enabled = aiJson.isNotBlank(), onClick = {
                    val chapter = selectedChapter ?: return@McqButton
                    scope.launch {
                        runCatching {
                            val root = JSONObject(aiJson.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim())
                            require(root.optString("format") == "mcqbooks_question_v1") { "Unsupported format. Copy the MCQ Books prompt and try again." }
                            val questions = root.optJSONArray("questions") ?: error("Missing questions array")
                            require(questions.length() > 0) { "No questions were provided" }
                            val parsedQuestions = (0 until questions.length()).map { index ->
                                val item = questions.optJSONObject(index) ?: error("Question ${index + 1} is not an object")
                                val questionText = item.optString("question").trim()
                                require(questionText.isNotBlank()) { "Question ${index + 1} has no question text" }
                                val optionArray = item.optJSONArray("options") ?: error("Question ${index + 1} has no options")
                                require(optionArray.length() == 4) { "Question ${index + 1} must have exactly four options" }
                                val labels = listOf("الف", "ب", "ج", "د")
                                val parsedOptions = labels.mapIndexed { optionIndex, label ->
                                    val option = optionArray.optJSONObject(optionIndex) ?: error("Question ${index + 1}: option ${optionIndex + 1} must be an object")
                                    val expectedId = listOf("A", "B", "C", "D")[optionIndex]
                                    require(option.optString("id").equals(expectedId, ignoreCase = true)) { "Question ${index + 1}: options must be ordered A, B, C, D" }
                                    val value = option.optString("text").trim()
                                    require(value.isNotBlank()) { "Question ${index + 1}: option $expectedId is empty" }
                                    label to value
                                }
                                val rawAnswer = item.optString("correct_answer").trim().uppercase()
                                val correct = when (rawAnswer) { "A", "الف" -> "الف"; "B", "ب" -> "ب"; "C", "ج" -> "ج"; "D", "د" -> "د"; else -> error("Question ${index + 1}: invalid correct_answer") }
                                Triple(questionText, parsedOptions, correct to item.optString("source").trim())
                            }
                            var nextNumber = (rows.filter { it.chapter == chapter }.maxOfOrNull { it.number } ?: 0) + 1
                            val title = rows.firstOrNull { it.chapter == chapter }?.chapterTitle.orEmpty()
                            parsedQuestions.forEach { (questionText, parsedOptions, answerAndSource) ->
                                viewModel.addTextQuestion(bookId, chapter, nextNumber, title, questionText, parsedOptions, answerAndSource.second, answerAndSource.first)
                                nextNumber++
                            }
                        }.onSuccess { aiJson = ""; aiImportOpen = false; error = null; reload() }
                            .onFailure { error = it.message ?: context.getString(R.string.editor_import_error) }
                    }
                }) { Text(stringResource(R.string.ai_import)) }
            },
        ) {
            StepTitle(1, stringResource(R.string.ai_step1))
            StepTitle(2, stringResource(R.string.ai_step2))
            OutlinedTextField(value = aiJson, onValueChange = { aiJson = it }, label = { Text(stringResource(R.string.t_ai_json_response)) }, modifier = Modifier.fillMaxWidth(), minLines = 8)
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
    }

    deleting?.let { question ->
        McqDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(R.string.v_delete_question, (question.number).toString())) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                    Text(stringResource(R.string.t_the_question_will_disappear_from))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = renumberFollowing, onCheckedChange = { renumberFollowing = it })
                        Text(stringResource(R.string.t_renumber_the_following_questions))
                    }
                }
            },
            confirmButton = {
                McqTextButton(onClick = {
                    scope.launch { viewModel.deleteTextQuestion(bookId, question.questionId, renumberFollowing); deleting = null; reload() }
                }) { Text(stringResource(R.string.t_delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { McqTextButton(onClick = { deleting = null }) { Text(stringResource(R.string.t_cancel)) } },
        )
    }
}


private val AI_QUESTION_PROMPT = """You are creating questions for the MCQ Books Android app. Convert the supplied material into high-quality multiple-choice questions.

OUTPUT RULES:
1. Return ONLY one valid JSON object. No Markdown fences, preface, commentary, or trailing text.
2. Use exactly this top-level structure and format value:
{
  "format": "mcqbooks_question_v1",
  "questions": [
    {
      "question": "Question stem",
      "options": [
        {"id": "A", "text": "First option"},
        {"id": "B", "text": "Second option"},
        {"id": "C", "text": "Third option"},
        {"id": "D", "text": "Fourth option"}
      ],
      "correct_answer": "B",
      "source": "Source/page if supplied, otherwise empty string"
    }
  ]
}
3. Every question MUST have exactly four non-empty options, in A, B, C, D order, with these exact IDs.
4. correct_answer MUST be exactly one of A, B, C, or D.
5. Keep the original language of the material. Preserve Persian text and technical terms accurately.
6. Do not put the answer in the question stem or mark the correct option in its text.
7. Do not invent facts or sources. If no explanation/source is available, use an empty string.
8. Escape quotation marks and newlines correctly so the response is parseable JSON.
9. Include all requested questions in the questions array. Do not omit options or add extra keys.

Now convert the material I provide into this format."""
