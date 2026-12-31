package com.mcqbooks.study.ui.study

import androidx.compose.foundation.layout.Box
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalWindowInfo
import com.mcqbooks.study.data.exam.answerKey
import com.mcqbooks.study.data.exam.isExamStar
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.text.style.TextAlign
import com.mcqbooks.study.ui.theme.Dimens
import com.mcqbooks.study.ui.common.McqIcon
import com.mcqbooks.study.R
import com.mcqbooks.study.ui.theme.status
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mcqbooks.study.data.settings.QuestionTextSize
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

private data class DisplayOption(val label: String, val text: String)
private data class DisplayQuestion(
    val number: Int,
    val chapterTitle: String,
    val stem: String,
    val options: List<DisplayOption>,
    val source: String,
    val pictures: List<File> = emptyList(),
)

internal fun QuestionTextSize.questionSp(): Float = when (this) {
    QuestionTextSize.COMPACT -> 16f
    QuestionTextSize.COMFORTABLE -> 19f
    QuestionTextSize.LARGE -> 23f
}

internal fun QuestionTextSize.answerSp(): Float = when (this) {
    QuestionTextSize.COMPACT -> 24f
    QuestionTextSize.COMFORTABLE -> 30f
    QuestionTextSize.LARGE -> 36f
}

@Composable
internal fun TextQuestionContent(
    sidecar: File,
    questionId: String,
    bookDir: File,
    textSize: QuestionTextSize,
    /** The number Jump and Odd / Even use, so the card shows the same one. */
    number: Int = 0,
    correctAnswerLabel: String? = null,
    answerRevealed: Boolean = false,
    onOptionSelected: (String, Boolean) -> Unit = { _, _ -> },
    onHasOptions: (Boolean) -> Unit = {},
    /** Runs before the text is read, to create a missing text file. */
    prepare: suspend () -> Unit = {},
    fallback: @Composable () -> Unit,
) {
    var question by remember(sidecar, questionId) { mutableStateOf<DisplayQuestion?>(null) }
    var loaded by remember(sidecar, questionId) { mutableStateOf(false) }
    LaunchedEffect(sidecar, questionId, bookDir) {
        question = withContext(Dispatchers.IO) {
            prepare()
            readQuestion(sidecar, bookDir, questionId)
        }
        loaded = true
        onHasOptions(question?.options?.isNotEmpty() == true)
    }
    val value = question
    if (!loaded || value == null) {
        fallback()
        return
    }

    val size = textSize.questionSp()
    val line = (if (size <= 16f) 28 else if (size <= 19f) 34 else 40).sp
    val colors = MaterialTheme.colorScheme
    var selectedOptionLabel by remember(questionId) { mutableStateOf<String?>(null) }
    val hasKey = !correctAnswerLabel.isNullOrBlank()
    // Persian reads right to left, English left to right.
    val rightToLeft = remember(value) { isRightToLeftQuestion(listOf(value.stem) + value.options.map { it.text }) }
    val align = if (rightToLeft) TextAlign.Right else TextAlign.Left
    fun sideOf(text: String) =
        if (rightToLeft && hasRightToLeftLetters(text)) TextDirection.Rtl
        else if (rightToLeft) TextDirection.Ltr
        else TextDirection.Content
    CompositionLocalProvider(LocalLayoutDirection provides if (rightToLeft) LayoutDirection.Rtl else LayoutDirection.Ltr) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.background)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = colors.surface,
                contentColor = colors.onSurface,
                shape = RoundedCornerShape(Dimens.corner),
                border = BorderStroke(1.dp, colors.outlineVariant),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = listOf("Question ${if (number > 0) number else value.number}", value.chapterTitle)
                            .filter { it.isNotBlank() }
                            .joinToString(" · "),
                        color = colors.onSurfaceVariant,
                        style = MaterialTheme.typography.labelMedium,
                    )
                    Text(
                        text = value.stem,
                        fontSize = size.sp,
                        lineHeight = line,
                        fontWeight = FontWeight.Medium,
                        style = MaterialTheme.typography.bodyLarge.copy(textDirection = sideOf(value.stem)),
                        textAlign = align,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            value.pictures.forEach { picture ->
                Box(Modifier.fillMaxWidth().background(Color.White)) {
                    BookImage(file = picture, decodeWidth = LocalWindowInfo.current.containerSize.width.coerceAtLeast(1) * 2)
                }
            }

            value.options.forEach { option ->
                val status = MaterialTheme.status
                // Exam questions number their options 1-4; their saved answer may also carry the text.
                val isCorrect = if (option.label.all(Char::isDigit)) {
                    answerKey(correctAnswerLabel, value.options.map { it.label }) == option.label
                } else correctAnswerLabel.matchesOption(option.label)
                val isSelected = selectedOptionLabel == option.label
                val showCorrect = (answerRevealed || selectedOptionLabel != null) && isCorrect
                val showWrong = isSelected && !isCorrect && hasKey
                val optionBackground = when {
                    isSelected && !hasKey -> colors.secondaryContainer
                    showWrong -> colors.errorContainer
                    showCorrect -> status.successContainer
                    else -> colors.surface
                }
                val optionForeground = when {
                    isSelected && !hasKey -> colors.onSecondaryContainer
                    showWrong -> colors.onErrorContainer
                    showCorrect -> status.onSuccessContainer
                    else -> colors.onSurface
                }
                val edge = when {
                    showWrong -> colors.error
                    showCorrect -> status.success
                    else -> colors.outlineVariant
                }
                Surface(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .clickable(enabled = !answerRevealed && selectedOptionLabel == null) {
                            selectedOptionLabel = option.label
                            onOptionSelected(option.label, isCorrect)
                        },
                    color = optionBackground,
                    contentColor = optionForeground,
                    shape = RoundedCornerShape(Dimens.cornerSm),
                    border = BorderStroke(1.dp, edge),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = option.label,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (showCorrect || showWrong) optionForeground else colors.primary,
                        )
                        Text(
                            text = option.text,
                            fontSize = size.sp,
                            lineHeight = line,
                            style = MaterialTheme.typography.bodyLarge.copy(textDirection = sideOf(option.text)),
                            textAlign = align,
                            modifier = Modifier.weight(1f),
                        )
                        if (showCorrect || showWrong) {
                            McqIcon(
                                if (showCorrect) R.drawable.ic_check else R.drawable.ic_close,
                                if (showCorrect) "Right" else "Wrong",
                                Modifier.size(20.dp),
                                if (showCorrect) status.success else colors.error,
                            )
                        }
                    }
                }
            }
            if (value.source.isNotBlank()) {
                Text(
                    text = value.source,
                    color = colors.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Content),
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                )
            }
        }
    }
}


private fun String?.matchesOption(optionLabel: String): Boolean {
    if (this.isNullOrBlank()) return false
    val raw = Regex("(?i)(الف|ب|ج|د|[A-D])").find(this)?.value?.uppercase() ?: trim().uppercase()
    val normalized = when (raw) {
        "A", "الف" -> "الف"
        "B", "ب" -> "ب"
        "C", "ج" -> "ج"
        "D", "د" -> "د"
        else -> raw
    }
    return normalized == optionLabel.trim().uppercase()
}

private object MarkdownQuestionCache {
    private var cachedPath: String? = null
    private var cachedModified: Long = -1L
    private var cachedQuestions: Map<String, DisplayQuestion> = emptyMap()

    @Synchronized
    fun find(bookDir: File, questionId: String): DisplayQuestion? {
        val source = File(bookDir, "questions_answers.json")
        if (!source.isFile) return null
        if (cachedPath != source.absolutePath || cachedModified != source.lastModified()) {
            cachedQuestions = runCatching {
                val rows = JSONObject(source.readText(Charsets.UTF_8)).optJSONArray("questions")
                    ?: return@runCatching emptyMap()
                buildMap {
                    for (index in 0 until rows.length()) {
                        val row = rows.optJSONObject(index) ?: continue
                        val id = row.optString("qid")
                        val stem = row.optString("question")
                        if (id.isBlank() || stem.isBlank()) continue
                        val options = listOf(
                            "option_a" to "الف", "option_b" to "ب",
                            "option_c" to "ج", "option_d" to "د",
                        ).mapNotNull { (key, label) ->
                            row.optString(key).takeIf { it.isNotBlank() }?.let { DisplayOption(label, it) }
                        }
                        put(
                            id,
                            DisplayQuestion(
                                number = row.optInt("number", 1),
                                chapterTitle = row.optString("chapter_title"),
                                stem = stem,
                                options = options,
                                source = row.optString("source"),
                            ),
                        )
                    }
                }
            }.getOrDefault(emptyMap())
            cachedPath = source.absolutePath
            cachedModified = source.lastModified()
        }
        return cachedQuestions[questionId]
    }
}

private fun readQuestion(sidecar: File, bookDir: File, questionId: String): DisplayQuestion? {
    val fromSidecar = runCatching {
        val root = JSONObject(sidecar.readText(Charsets.UTF_8))
        if (root.optString("qid") != questionId) return@runCatching null
        val optionsJson = root.optJSONArray("options")
        val options = buildList {
            if (optionsJson != null) for (index in 0 until optionsJson.length()) {
                val option = optionsJson.optJSONObject(index) ?: continue
                val label = option.optString("label").trim()
                val text = option.optString("text").trim()
                if (label.isNotBlank() && text.isNotBlank()) add(DisplayOption(label, text))
            }
        }
        val list = root.optJSONArray("pictures")
        val pictures = (0 until (list?.length() ?: 0)).map { File(bookDir, list!!.getString(it)) }
        val source = root.optString("source")
        DisplayQuestion(
            number = root.optInt("number", 1),
            chapterTitle = root.optString("chapter_title"),
            stem = root.optString("question"),
            options = options,
            // An exam question's source is only its id in the bank.
            source = if (isExamStar(questionId) && source == questionId.removePrefix("exam_")) "" else source,
            pictures = pictures,
        ).takeIf {
            // With a picture missing, or no options, the saved picture of an exam question shows more.
            it.stem.isNotBlank() && pictures.all(File::isFile) && (!isExamStar(questionId) || options.isNotEmpty())
        }
    }.getOrNull()
    return fromSidecar ?: MarkdownQuestionCache.find(bookDir, questionId)
}
