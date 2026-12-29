package com.mcqbooks.study.ui.study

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
import androidx.compose.ui.text.font.FontFamily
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
    correctAnswerLabel: String? = null,
    answerRevealed: Boolean = false,
    onOptionSelected: (String, Boolean) -> Unit = { _, _ -> },
    onHasOptions: (Boolean) -> Unit = {},
    fallback: @Composable () -> Unit,
) {
    var question by remember(sidecar, questionId) { mutableStateOf<DisplayQuestion?>(null) }
    var loaded by remember(sidecar, questionId) { mutableStateOf(false) }
    LaunchedEffect(sidecar, questionId, bookDir) {
        question = withContext(Dispatchers.IO) { readQuestion(sidecar, bookDir, questionId) }
        loaded = true
        onHasOptions(question?.options?.isNotEmpty() == true)
    }
    val value = question
    if (!loaded || value == null) {
        fallback()
        return
    }

    val size = textSize.questionSp()
    val colors = MaterialTheme.colorScheme
    var selectedOptionLabel by remember(questionId) { mutableStateOf<String?>(null) }
    val hasKey = !correctAnswerLabel.isNullOrBlank()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.surfaceContainerLowest)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (value.chapterTitle.isNotBlank()) {
            Surface(
                color = colors.secondaryContainer.copy(alpha = 0.72f),
                contentColor = colors.onSecondaryContainer,
                shape = RoundedCornerShape(50),
            ) {
                Text(
                    text = value.chapterTitle,
                    fontSize = (size * 0.76f).sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = FontFamily.SansSerif,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                )
            }
        }

        // Render the JSON stem as a reading card rather than raw serialized text.
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = colors.surfaceContainerHigh,
            contentColor = colors.onSurface,
            shape = RoundedCornerShape(22.dp),
            tonalElevation = 1.dp,
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = "QUESTION  ${value.number}",
                    color = colors.primary,
                    fontSize = (size * 0.68f).sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.1.sp,
                    fontFamily = FontFamily.SansSerif,
                )
                Text(
                    text = value.stem,
                    color = colors.onSurface,
                    fontSize = size.sp,
                    lineHeight = (size * 1.55f).sp,
                    fontWeight = FontWeight.Medium,
                    fontFamily = FontFamily.SansSerif,
                    style = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Content),
                )
            }
        }

        if (value.options.isNotEmpty()) {
            Text(
                text = "OPTIONS",
                color = colors.onSurfaceVariant,
                fontSize = (size * 0.68f).sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.1.sp,
                fontFamily = FontFamily.SansSerif,
                modifier = Modifier.padding(start = 4.dp, top = 2.dp),
            )
        }
        value.options.forEach { option ->
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                val isCorrect = correctAnswerLabel.matchesOption(option.label)
                val isSelected = selectedOptionLabel == option.label
                val showCorrect = (answerRevealed || selectedOptionLabel != null) && isCorrect
                val optionBackground = when {
                    isSelected && !hasKey -> colors.secondaryContainer
                    isSelected && !isCorrect -> colors.errorContainer
                    showCorrect -> androidx.compose.ui.graphics.Color(0xFFDDF3E5)
                    else -> colors.surface
                }
                val optionForeground = when {
                    isSelected && !hasKey -> colors.onSecondaryContainer
                    isSelected && !isCorrect -> colors.onErrorContainer
                    showCorrect -> androidx.compose.ui.graphics.Color(0xFF145C32)
                    else -> colors.onSurface
                }
                Surface(
                    modifier = Modifier.fillMaxWidth().clickable(enabled = !answerRevealed && selectedOptionLabel == null) {
                        selectedOptionLabel = option.label
                        onOptionSelected(option.label, isCorrect)
                    },
                    color = optionBackground,
                    contentColor = optionForeground,
                    shape = RoundedCornerShape(17.dp),
                    tonalElevation = if (isSelected || showCorrect) 2.dp else 1.dp,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Surface(
                            color = colors.primaryContainer,
                            contentColor = colors.onPrimaryContainer,
                            shape = RoundedCornerShape(11.dp),
                            modifier = Modifier.heightIn(min = 34.dp),
                        ) {
                            Text(
                                text = option.label,
                                fontSize = (size * 0.78f).sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.SansSerif,
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
                            )
                        }
                        Text(
                            text = option.text,
                            color = optionForeground,
                            fontSize = size.sp,
                            lineHeight = (size * 1.38f).sp,
                            fontFamily = FontFamily.SansSerif,
                            style = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Content),
                            modifier = Modifier.weight(1f),
                        )
                        if (showCorrect || (isSelected && !isCorrect && hasKey)) {
                            Surface(
                                color = if (showCorrect) androidx.compose.ui.graphics.Color(0xFFC7EBD4) else colors.error,
                                contentColor = if (showCorrect) androidx.compose.ui.graphics.Color(0xFF145C32) else colors.onError,
                                shape = RoundedCornerShape(50),
                            ) {
                                Text(
                                    text = if (showCorrect) "✓" else "✕",
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
        if (value.source.isNotBlank()) {
            Text(
                text = value.source,
                color = colors.onSurfaceVariant,
                fontSize = (size * 0.72f).sp,
                lineHeight = (size * 1.2f).sp,
                fontFamily = FontFamily.SansSerif,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
            )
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
        DisplayQuestion(
            number = root.optInt("number", 1),
            chapterTitle = root.optString("chapter_title"),
            stem = root.optString("question"),
            options = options,
            source = root.optString("source"),
        ).takeIf { it.stem.isNotBlank() }
    }.getOrNull()
    return fromSidecar ?: MarkdownQuestionCache.find(bookDir, questionId)
}
