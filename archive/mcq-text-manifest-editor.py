# CI diagnostic follow-up: retain the generated test report for the stable-qid regression.
#!/usr/bin/env python3
"""Apply the embedded-manifest and text-question-editor patch to the CI-extracted MCQBooks tree."""
from pathlib import Path
import base64
import lzma
import re
import subprocess

ROOT = Path(__file__).resolve().parent
PARTS = [ROOT / "mcq-text-manifest-editor.patch.xz.b64"] + [
    ROOT / f"mcq-text-manifest-editor.patch.{index:02}.b64" for index in range(2, 7)
]
PATCH_FILE = ROOT / "mcq-text-manifest-editor.patch"
encoded = "".join(part.read_text(encoding="ascii").strip() for part in PARTS)
patch = lzma.decompress(base64.b64decode(encoded, validate=True))
progress = ROOT / "MCQBooks" / "PROGRESS.md"
sections = re.split(rb"(?=diff --git )", patch)
patch = b"".join(section for section in sections if not section.startswith(b"diff --git a/PROGRESS.md b/PROGRESS.md"))
PATCH_FILE.write_bytes(patch)
subprocess.run(["git", "apply", "--check", "--directory=MCQBooks", str(PATCH_FILE)], check=True)
subprocess.run(["git", "apply", "--directory=MCQBooks", str(PATCH_FILE)], check=True)
if progress.is_file() and "## Embedded text manifest, warning cleanup, and question editor" not in progress.read_text(encoding="utf-8"):
    with progress.open("a", encoding="utf-8") as handle:
        handle.write("\n\n## Embedded text manifest, warning cleanup, and question editor\n- The optional manifest is parsed from questions_answers.json; invalid manifests warn and fall back to validation_report.txt counts. Unknown keys and optional printed-page fields are ignored.\n- Expected-count priority is manual values, embedded manifest, then validation report. Manual values, including explicit clears, use existing book metadata; no Room schema change is needed.\n- Text chapter cards show found / expected, with a below-expected summary that opens the affected chapters. Text books use a direct expected-count editor instead of PDF page management.\n- Text-only crop checks, PDF page/re-cut actions, the PDF re-cut empty-book hint, and missing-answer warning chips are suppressed. Skipped records, inferred answers, chapter mismatches, and extractor review flags remain.\n- The text question editor supports stem, four Persian options, source, answer, add, and delete. Renumbering preserves qids and study history; deletions are soft-deleted.\n- Local edit overrides and deletion tombstones survive re-import. Progress backups include edited text source, overrides, expected counts, and manual-count metadata.\n- Tests cover manifest parsing, priorities, zero-question chapters, renumbering, qid stability, crop suppression, and backup round-trip. Physical-device behavior still requires phone testing.\n")
print("Applied embedded manifest, text-only warning policy, question editor, and backup changes.")
