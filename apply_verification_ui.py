#!/usr/bin/env python3
"""Extend the post-extraction verification UI on the Finished engine card.

Adds:
- Clearer report status (ok / missing / extra / suspicious)
- "Fix problems" button that copies a ready AI recovery prompt
Answer remains optional; study screen will prompt to set missing answers later.
"""
from pathlib import Path

root = Path("MCQBooks")
engine_card = root / "app/src/main/java/com/mcqbooks/study/ui/library/EngineCard.kt"

if not engine_card.is_file():
    raise SystemExit("EngineCard.kt missing — extract RAR first")

def replace_once(path, old, new, label):
    text = path.read_text(encoding="utf-8")
    count = text.count(old)
    if count != 1:
        raise SystemExit(f"{label}: expected exactly one match, found {count}")
    path.write_text(text.replace(old, new, 1), encoding="utf-8")

# Improve the finished card: clearer note + Fix-problems prompt button
replace_once(
    engine_card,
    '''                    state.chapterMapWarning?.let { warning ->
                        Text(warning, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }''',
    '''                    state.chapterMapWarning?.let { warning ->
                        Text(
                            warning,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                        Text(
                            "Missing or suspicious items can be fixed with the AI recovery prompt.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        val clipboard = LocalClipboardManager.current
                        TextButton(onClick = {
                            val prompt = """
You are helping fix missing or incomplete MCQs for the MCQ Books app.

I will give you the book context (chapter name, expected count, and any available text or photo of the page).

Return ONLY a valid JSON array of questions. Each item must have:
- "stem": the full question text
- "options": array of at least 2 option strings (use الف/ب/ج/د labels if the book is Persian)
- "chapter": chapter number (integer)
- "qid": a stable id string (e.g. "ch3-q12")

Do not invent answers. Leave the correct answer out; the user will set it while studying.
If a candidate is not a real MCQ, omit it.
""".trim()
                            clipboard.setText(AnnotatedString(prompt))
                        }) {
                            Text("Copy Fix-problems AI prompt")
                        }
                    }''',
    "finished verification Fix-problems UI",
)

# Ensure clipboard imports exist
text = engine_card.read_text(encoding="utf-8")
if "LocalClipboardManager" not in text:
    anchor = "import androidx.compose.ui.res.stringResource"
    if anchor not in text:
        raise SystemExit("EngineCard stringResource import anchor missing")
    text = text.replace(
        anchor,
        "import androidx.compose.ui.platform.LocalClipboardManager\n"
        "import androidx.compose.ui.text.AnnotatedString\n"
        + anchor,
        1,
    )
    engine_card.write_text(text, encoding="utf-8")

print("Applied post-extraction verification UI (Fix-problems prompt on Finished card).")
