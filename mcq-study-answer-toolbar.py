from pathlib import Path

root = Path("MCQBooks/app/src/main/java/com/mcqbooks/study/ui/study")
study = root / "StudyScreen.kt"
s = study.read_text(encoding="utf-8")

def once(source, old, new, label):
    count = source.count(old)
    if count != 1:
        raise SystemExit(f"{label}: expected one occurrence, found {count}")
    return source.replace(old, new, 1)

# Move the existing Previous / Answer / Next bar from the bottom to the upper-right.
start = s.find("        // Bottom: thumb-zone bar with Previous, Show answer, Next.")
end = s.find("\n    }\n\n    if (jumpOpen)", start)
if start < 0 or end < 0:
    raise SystemExit("Could not locate the existing navigation bar")
bar = s[start:end]
bar = bar.replace(
    "// Bottom: thumb-zone bar with Previous, Show answer, Next.",
    "// Fixed upper-right navigation and answer controls.",
)
bar = once(
    bar,
    "modifier = Modifier.align(Alignment.BottomCenter),",
    "modifier = Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(top = 52.dp, end = Dimens.sm),",
    "move toolbar to upper right",
)
bar = once(
    bar,
    ".navigationBarsPadding()\n                    .padding(horizontal = Dimens.md, vertical = Dimens.sm),",
    ".padding(horizontal = Dimens.xs, vertical = Dimens.xs),",
    "remove bottom navigation inset",
)
bar = bar.replace("modifier = Modifier.size(56.dp)", "modifier = Modifier.size(44.dp)")
bar = bar.replace(".height(56.dp)", ".height(44.dp)")
s = s[:start] + bar + s[end:]

s = once(
    s,
    "    val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 68.dp",
    "    val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 116.dp",
    "reserve space for top controls",
)
s = once(
    s,
    "    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 104.dp",
    "    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 12.dp",
    "free bottom content space",
)
# The answer should remain directly below the question, not trigger an automatic jump to the bottom.
auto = (
    "    // Bring the answer into view below a tall question.\n"
    "    LaunchedEffect(revealed, answerLoads) {\n"
    "        if (revealed && scale.floatValue == 1f) {\n"
    "            delay(250)\n"
    "            vertical.animateScrollTo(vertical.maxValue)\n"
    "        }\n"
    "    }\n\n"
)
s = once(s, auto, "", "remove automatic answer scrolling")
s = s.replace("import kotlinx.coroutines.delay\n", "")
s = s.replace("import androidx.compose.runtime.mutableIntStateOf\n", "")
s = once(s, "    var answerLoads by remember { mutableIntStateOf(0) }\n", "", "remove answer load state")
s = once(s, "                onLoaded = { answerLoads++ },\n", "", "remove answer callback")
s = once(
    s,
    "    textSize: QuestionTextSize,\n    onLoaded: () -> Unit,\n) {\n",
    "    textSize: QuestionTextSize,\n) {\n",
    "simplify answer block",
)
s = once(
    s,
    "BookImage(file = answerImage, decodeWidth = decodeWidth, onLoaded = onLoaded)",
    "BookImage(file = answerImage, decodeWidth = decodeWidth)",
    "remove answer callback from image",
)
s = s.replace("import androidx.compose.animation.slideOutVertically\n", "")
s = s.replace("import androidx.compose.material3.FilledTonalIconButton\n", "")
study.write_text(s, encoding="utf-8")

content = root / "TextQuestionContent.kt"
s = content.read_text(encoding="utf-8")
s = once(
    s,
    "    textSize: QuestionTextSize,\n    fallback: @Composable () -> Unit,\n) {",
    "    textSize: QuestionTextSize,\n    correctAnswerLabel: String? = null,\n    fallback: @Composable () -> Unit,\n) {",
    "pass correct answer label",
)
s = once(s, ".padding(horizontal = 12.dp, vertical = 20.dp),",
         ".padding(horizontal = 12.dp, vertical = 10.dp),", "compact outer padding")
s = once(s, "verticalArrangement = Arrangement.spacedBy(14.dp),",
         "verticalArrangement = Arrangement.spacedBy(8.dp),", "compact outer spacing")
s = once(s, ".padding(horizontal = 18.dp, vertical = 20.dp),",
         ".padding(horizontal = 14.dp, vertical = 12.dp),", "compact question card")
s = once(s, "verticalArrangement = Arrangement.spacedBy(10.dp),",
         "verticalArrangement = Arrangement.spacedBy(6.dp),", "compact question spacing")
s = once(s, ".padding(horizontal = 14.dp, vertical = 13.dp),",
         ".padding(horizontal = 10.dp, vertical = 7.dp),", "compact option cards")
old = '''                        Text(
                            text = option.text,
                            color = colors.onSurface,
                            fontSize = size.sp,
                            lineHeight = (size * 1.5f).sp,
                            fontFamily = FontFamily.SansSerif,
                            style = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Content),
                            modifier = Modifier.weight(1f),
                        )'''
new = '''                        Text(
                            text = option.text,
                            color = colors.onSurface,
                            fontSize = size.sp,
                            lineHeight = (size * 1.38f).sp,
                            fontFamily = FontFamily.SansSerif,
                            style = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Content),
                            modifier = Modifier.weight(1f),
                        )
                        if (correctAnswerLabel.matchesOption(option.label)) {
                            Surface(
                                color = androidx.compose.ui.graphics.Color(0xFFE2F4E8),
                                contentColor = androidx.compose.ui.graphics.Color(0xFF168344),
                                shape = RoundedCornerShape(50),
                            ) {
                                Text(
                                    text = "✓",
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                )
                            }
                        }'''
s = once(s, old, new, "show green check beside correct option")
helper = '''
private fun String?.matchesOption(optionLabel: String): Boolean {
    if (this.isNullOrBlank()) return false
    val raw = trim().substringBefore(')').substringBefore(' ').trim().uppercase()
    val normalized = when (raw) {
        "A", "الف" -> "الف"
        "B", "ب" -> "ب"
        "C", "ج" -> "ج"
        "D", "د" -> "د"
        else -> raw
    }
    return normalized == optionLabel.trim().uppercase()
}

'''
s = once(s, "private object MarkdownQuestionCache {",
         helper + "private object MarkdownQuestionCache {", "normalize answer labels")
content.write_text(s, encoding="utf-8")
print("Applied upper-right answer/navigation controls and green correct-option marker.")
