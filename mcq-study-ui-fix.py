from pathlib import Path
import re

root = Path("MCQBooks/app/src/main/java/com/mcqbooks/study/ui/study")
study = root / "StudyScreen.kt"
source = study.read_text(encoding="utf-8")
replacements = [
    (
        '    var chrome by rememberSaveable { mutableStateOf(true) }\n    var chromeTick by remember { mutableIntStateOf(0) }\n',
        '',
        1,
        "remove timed chrome state",
    ),
    (
        '    val showChrome = chrome && !zoomed\n',
        '    // Study controls are persistent: never auto-hide them after inactivity or a tap.\n    val showChrome = true\n',
        1,
        "keep study controls visible",
    ),
    (
        '    // The chrome fades away after a few quiet seconds; a tap on the question brings it back.\n'
        '    LaunchedEffect(chrome, chromeTick, menuOpen, jumpOpen) {\n'
        '        if (chrome && !menuOpen && !jumpOpen) {\n'
        '            delay(4000)\n'
        '            chrome = false\n'
        '        }\n'
        '    }\n',
        '',
        1,
        "remove auto-hide timer",
    ),
    (
        '                onTap = {\n'
        '                    chrome = !chrome\n'
        '                    chromeTick++\n'
        '                },\n',
        '                onTap = {},\n',
        1,
        "prevent tap-to-hide",
    ),
]
for old, new, expected, label in replacements:
    count = source.count(old)
    if count != expected:
        raise SystemExit(f"StudyScreen: expected {expected} occurrence(s) for {label}, found {count}")
    source = source.replace(old, new, expected)
count = len(re.findall(r"^\s*chromeTick\+\+\s*$", source, flags=re.MULTILINE))
if count != 4:
    raise SystemExit(f"StudyScreen: expected 4 remaining chromeTick increments, found {count}")
source = re.sub(r"^\s*chromeTick\+\+\s*\n", "", source, flags=re.MULTILINE)
study.write_text(source, encoding="utf-8")

text_file = root / "TextQuestionContent.kt"
source = text_file.read_text(encoding="utf-8")
imports = [
    ('import androidx.compose.foundation.layout.fillMaxWidth\n', 'import androidx.compose.foundation.layout.fillMaxWidth\nimport androidx.compose.foundation.layout.heightIn\n'),
    ('import androidx.compose.material3.MaterialTheme\n', 'import androidx.compose.material3.MaterialTheme\nimport androidx.compose.material3.Surface\n'),
    ('import androidx.compose.ui.graphics.Color\n', 'import androidx.compose.foundation.background\nimport androidx.compose.foundation.shape.RoundedCornerShape\n'),
]
for old, new in imports:
    if source.count(old) != 1:
        raise SystemExit(f"TextQuestionContent: import anchor missing or duplicated: {old.strip()}")
    source = source.replace(old, new, 1)
start = source.index('    val size = textSize.questionSp()\n')
end_marker = '\n}\n\nprivate object MarkdownQuestionCache'
end = source.index(end_marker, start)
new_content = '''    val size = textSize.questionSp()
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.surfaceContainerLowest)
            .padding(horizontal = 16.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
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
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "QUESTION  \${value.number}",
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
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = colors.surface,
                    contentColor = colors.onSurface,
                    shape = RoundedCornerShape(17.dp),
                    tonalElevation = 1.dp,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 13.dp),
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
                            color = colors.onSurface,
                            fontSize = size.sp,
                            lineHeight = (size * 1.5f).sp,
                            fontFamily = FontFamily.SansSerif,
                            style = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Content),
                            modifier = Modifier.weight(1f),
                        )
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
    }'''
source = source[:start] + new_content + source[end:]
text_file.write_text(source, encoding="utf-8")
print("Applied persistent study controls and structured JSON question styling.")
