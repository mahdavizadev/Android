from pathlib import Path

root = Path("MCQBooks/app/src/main/java/com/mcqbooks/study")
study = root / "ui/study/StudyScreen.kt"
s = study.read_text(encoding="utf-8")

# Keep Previous and Next in the upper-right toolbar, but remove the redundant
# Show Answer button. Structured options reveal correctness when tapped.
start = s.find("                    Button(\n                        onClick = {", s.find("// Fixed upper-right navigation and answer controls."))
end = s.find("                    FilledTonalIconButton(\n                        onClick = {", start + 1)
if start < 0 or end < 0:
    raise SystemExit("Could not locate the central Show Answer toolbar button")
s = s[:start] + s[end:]

# The toolbar is now shorter; keep the question closer to the top.
old = "val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 116.dp"
new = "val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 68.dp"
if s.count(old) != 1:
    raise SystemExit("Could not locate the study top inset")
s = s.replace(old, new, 1)

# Tapping an option must count as visiting the question in round tracking.
old = "onOptionSelected = { _ -> },"
new = "onOptionSelected = { _ -> viewModel.markSeen(question) },"
if s.count(old) != 1:
    raise SystemExit("Could not locate the option-selection callback")
s = s.replace(old, new, 1)
study.write_text(s, encoding="utf-8")

# Keep the round summary visible, but tuck the per-chapter breakdown behind
# an explicit Show more control so the session sheet is less crowded.
sheet = root / "ui/book/SessionSheet.kt"
s = sheet.read_text(encoding="utf-8")
old = "    var starEvents by remember { mutableStateOf(emptyList<com.mcqbooks.study.data.db.StarEventEntity>()) }"
new = old + "\n    var showMore by rememberSaveable { mutableStateOf(false) }"
if s.count(old) != 1:
    raise SystemExit("Could not locate SessionSheet state declarations")
s = s.replace(old, new, 1)

old = '''                coverage.chapters.forEach { chapter ->
                    if (chapter.selected > 0) {
                        Text(
                            "Chapter ${chapter.chapter}: ${chapter.visited}/${chapter.selected} · ${chapter.total} total",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }'''
new = '''                if (coverage.chapters.any { it.selected > 0 }) {
                    OutlinedButton(
                        onClick = { showMore = !showMore },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 40.dp),
                    ) {
                        Text(if (showMore) "Show less" else "Show more")
                    }
                    if (showMore) {
                        coverage.chapters.forEach { chapter ->
                            if (chapter.selected > 0) {
                                Text(
                                    "Chapter ${chapter.chapter}: ${chapter.visited}/${chapter.selected} · ${chapter.total} total",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }'''
if s.count(old) != 1:
    raise SystemExit("Could not locate the chapter coverage details")
s = s.replace(old, new, 1)
sheet.write_text(s, encoding="utf-8")
print("Removed Show Answer, kept upper-right navigation, and collapsed chapter breakdown.")
