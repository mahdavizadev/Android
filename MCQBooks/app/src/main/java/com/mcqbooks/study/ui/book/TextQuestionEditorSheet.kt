package com.mcqbooks.study.ui.book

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
import kotlinx.coroutines.launch

private val answerChoices = listOf("الف", "ب", "ج", "د")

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
    var optionA by rememberSaveable { mutableStateOf("") }
    var optionB by rememberSaveable { mutableStateOf("") }
    var optionC by rememberSaveable { mutableStateOf("") }
    var optionD by rememberSaveable { mutableStateOf("") }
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

    suspend fun reload() { rows = viewModel.allTextQuestions(bookId) }
    LaunchedEffect(bookId, initialQuestionId) {
        reload()
        val target = initialQuestionId?.let { id -> rows.firstOrNull { it.questionId == id } }
        if (target != null) {
            selectedChapter = target.chapter
            editing = target
            stem = target.stem
            optionA = target.options.firstOrNull { it.first == "الف" }?.second.orEmpty()
            optionB = target.options.firstOrNull { it.first == "ب" }?.second.orEmpty()
            optionC = target.options.firstOrNull { it.first == "ج" }?.second.orEmpty()
            optionD = target.options.firstOrNull { it.first == "د" }?.second.orEmpty()
            source = target.source
            chapterTitle = target.chapterTitle
            answer = answerChoices.firstOrNull { target.answerLabel?.startsWith(it) == true }
        }
    }

    McqBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = Dimens.md).padding(bottom = Dimens.lg),
            verticalArrangement = Arrangement.spacedBy(Dimens.sm),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (selectedChapter != null) McqTextButton(onClick = { selectedChapter = null }) { Text("All chapters") }
                Text("Edit questions", style = MaterialTheme.typography.titleLarge)
            }
            if (selectedChapter == null) {
                Text("Choose a chapter to view and edit its questions.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                LazyColumn(Modifier.heightIn(max = 520.dp), verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                    items(chapters.filter { it.chapter > 0 }, key = { it.chapter }) { chapter ->
                        val count = rows.count { it.chapter == chapter.chapter }
                        Row(Modifier.fillMaxWidth().clickable { selectedChapter = chapter.chapter }.padding(vertical = Dimens.sm), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Chapter ${chapter.chapter}")
                            Text("$count questions", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            } else {
                val chapterRows = rows.filter { it.chapter == selectedChapter }.sortedBy { it.number }
                Text("Chapter $selectedChapter · ${chapterRows.size} questions", color = MaterialTheme.colorScheme.onSurfaceVariant)
                fun prepareNewQuestion(number: Int) {
                    stem = ""; optionA = ""; optionB = ""; optionC = ""; optionD = ""; source = ""; answer = null
                    chapterTitle = chapterRows.firstOrNull()?.chapterTitle.orEmpty()
                    numberText = number.coerceAtLeast(1).toString()
                    error = null; adding = true
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                    McqOutlinedButton(onClick = { prepareNewQuestion((chapterRows.maxOfOrNull { it.number } ?: 0) + 1) }, modifier = Modifier.weight(1f)) { Text("＋ Add at end") }
                    McqOutlinedButton(onClick = { aiImportOpen = true }, modifier = Modifier.weight(1f)) { Text("Import AI JSON") }
                }
                McqOutlinedButton(onClick = { clipboard.setText(AnnotatedString(AI_QUESTION_PROMPT)) }, modifier = Modifier.fillMaxWidth()) {
                    Text("Copy AI question prompt")
                }
                LazyColumn(Modifier.heightIn(max = 480.dp), verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                    items(chapterRows, key = { it.questionId }) { question ->
                        Column(Modifier.fillMaxWidth().padding(vertical = Dimens.xs)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("${question.number}.", style = MaterialTheme.typography.titleSmall)
                                Text(question.stem, Modifier.weight(1f).padding(horizontal = Dimens.sm), maxLines = 2)
                                McqTextButton(onClick = {
                                    editing = question; stem = question.stem
                                    optionA = question.options.firstOrNull { it.first == "الف" }?.second.orEmpty()
                                    optionB = question.options.firstOrNull { it.first == "ب" }?.second.orEmpty()
                                    optionC = question.options.firstOrNull { it.first == "ج" }?.second.orEmpty()
                                    optionD = question.options.firstOrNull { it.first == "د" }?.second.orEmpty()
                                    source = question.source; chapterTitle = question.chapterTitle
                                    answer = answerChoices.firstOrNull { question.answerLabel?.startsWith(it) == true }
                                    error = null
                                }) { Text("Edit") }
                                McqTextButton(onClick = { deleting = question; renumberFollowing = true }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                                McqTextButton(onClick = { prepareNewQuestion(question.number) }) { IconLabel(R.drawable.ic_add, "Insert before") }
                                McqTextButton(onClick = { prepareNewQuestion(question.number + 1) }) { IconLabel(R.drawable.ic_add, "Insert after") }
                            }
                        }
                    }
                }
            }
        }
    }

    if (editing != null || adding) {
        McqDialog(
            onDismissRequest = { editing = null; adding = false },
            title = { Text(if (adding) "Add question" else "Edit question ${editing?.number}") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                    if (adding) OutlinedTextField(value = numberText, onValueChange = { numberText = it.filter(Char::isDigit).take(5) }, label = { Text("Question number") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = stem, onValueChange = { stem = it }, label = { Text("Question") }, modifier = Modifier.fillMaxWidth(), minLines = 3)
                    OutlinedTextField(value = optionA, onValueChange = { optionA = it }, label = { Text("الف") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = optionB, onValueChange = { optionB = it }, label = { Text("ب") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = optionC, onValueChange = { optionC = it }, label = { Text("ج") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = optionD, onValueChange = { optionD = it }, label = { Text("د") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = source, onValueChange = { source = it }, label = { Text("Source") }, modifier = Modifier.fillMaxWidth())
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        McqTextButton(onClick = { answerMenu = true }) { IconLabel(R.drawable.ic_arrow_drop_down, "Correct answer: ${answer ?: "None"}", end = true) }
                        DropdownMenu(expanded = answerMenu, onDismissRequest = { answerMenu = false }) {
                            DropdownMenuItem(text = { Text("None") }, onClick = { answer = null; answerMenu = false })
                            answerChoices.forEach { letter -> DropdownMenuItem(text = { Text(letter) }, onClick = { answer = letter; answerMenu = false }) }
                        }
                    }
                    error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                McqTextButton(onClick = {
                    val chapter = selectedChapter ?: return@McqTextButton
                    scope.launch {
                        runCatching {
                            if (adding) viewModel.addTextQuestion(
                                bookId, chapter, numberText.toIntOrNull() ?: throw IllegalArgumentException("Enter a valid question number"),
                                chapterTitle, stem, listOf("الف" to optionA, "ب" to optionB, "ج" to optionC, "د" to optionD), source, answer,
                            ) else viewModel.updateTextQuestion(
                                bookId, editing!!.questionId, stem,
                                listOf("الف" to optionA, "ب" to optionB, "ج" to optionC, "د" to optionD), source, answer,
                            )
                        }.onSuccess { editing = null; adding = false; error = null; reload() }
                            .onFailure { error = it.message ?: "Could not save question" }
                    }
                }, enabled = stem.isNotBlank()) { Text("Save") }
            },
            dismissButton = { McqTextButton(onClick = { editing = null; adding = false }) { Text("Cancel") } },
        )
    }

    if (aiImportOpen) {
        McqDialog(
            onDismissRequest = { aiImportOpen = false },
            title = { Text("Import AI-generated questions") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                    Text("Paste the JSON returned by your AI. Questions are inserted starting at the next available number.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    OutlinedTextField(value = aiJson, onValueChange = { aiJson = it }, label = { Text("AI JSON response") }, modifier = Modifier.fillMaxWidth(), minLines = 8)
                    error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                McqTextButton(onClick = {
                    val chapter = selectedChapter ?: return@McqTextButton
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
                            .onFailure { error = it.message ?: "Could not import AI questions" }
                    }
                }, enabled = aiJson.isNotBlank()) { Text("Import questions") }
            },
            dismissButton = { McqTextButton(onClick = { aiImportOpen = false; error = null }) { Text("Cancel") } },
        )
    }

    deleting?.let { question ->
        McqDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete question ${question.number}?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                    Text("The question will disappear from study and browsing. Its study history will be kept.")
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = renumberFollowing, onCheckedChange = { renumberFollowing = it })
                        Text("Renumber the following questions")
                    }
                }
            },
            confirmButton = {
                McqTextButton(onClick = {
                    scope.launch { viewModel.deleteTextQuestion(bookId, question.questionId, renumberFollowing); deleting = null; reload() }
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { McqTextButton(onClick = { deleting = null }) { Text("Cancel") } },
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
