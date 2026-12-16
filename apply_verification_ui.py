#!/usr/bin/env python3
"""Extend the post-extraction verification UI on the Finished engine card.

Adds a short note + one-tap "Copy Fix-problems AI prompt" when chapterMapWarning is present.
Answer remains optional; user sets answers while studying.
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

text = engine_card.read_text(encoding="utf-8")

# Always ensure the two imports exist (idempotent).
if "LocalClipboardManager" not in text:
    # Prefer inserting after the last existing androidx.compose.ui import.
    import_line = "import androidx.compose.ui.platform.LocalClipboardManager\n"
    if "import androidx.compose.ui.platform." in text:
        # insert after the last platform import if any, else after first ui import
        lines = text.splitlines(keepends=True)
        last_ui = max(i for i, ln in enumerate(lines) if ln.startswith("import androidx.compose.ui."))
        lines.insert(last_ui + 1, import_line)
        text = "".join(lines)
    else:
        text = "import androidx.compose.ui.platform.LocalClipboardManager\n" + text

if "AnnotatedString" not in text:
    import_line = "import androidx.compose.ui.text.AnnotatedString\n"
    lines = text.splitlines(keepends=True)
    last_ui = max((i for i, ln in enumerate(lines) if ln.startswith("import androidx.compose.ui.")), default=-1)
    if last_ui >= 0:
        lines.insert(last_ui + 1, import_line)
        text = "".join(lines)
    else:
        text = "import androidx.compose.ui.text.AnnotatedString\n" + text

engine_card.write_text(text, encoding="utf-8")

# Improve the finished card: clearer note + Fix-problems prompt button
old_block = '''                    state.chapterMapWarning?.let { warning ->
                        Text(warning, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }'''

new_block = '''                    state.chapterMapWarning?.let { warning ->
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
                    }'''

replace_once(engine_card, old_block, new_block, "finished verification Fix-problems UI")
print("Applied post-extraction verification UI (Fix-problems prompt on Finished card).")
