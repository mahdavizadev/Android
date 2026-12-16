#!/usr/bin/env python3
"""Apply the on-device Markdown importer and source-search patch to MCQBooks."""
import base64
import lzma
import subprocess
from pathlib import Path, PurePosixPath

ROOT = Path("MCQBooks")
PATCH_PARTS = sorted(Path(".").glob("mcq-markdown.patch.xz.b64.*"))
if not ROOT.is_dir():
    raise SystemExit("MCQBooks source folder is missing; extract MCQ Books.rar first")
if not PATCH_PARTS:
    raise SystemExit("Markdown source patch is missing")

try:
    encoded = "".join(path.read_text(encoding="ascii").strip() for path in PATCH_PARTS)
    patch_text = lzma.decompress(base64.b64decode(encoded, validate=True)).decode("utf-8")
except Exception as exc:
    raise SystemExit(f"Could not decode Markdown source patch: {exc}")

for line in patch_text.splitlines():
    if line.startswith(("--- ", "+++ ")):
        raw_path = line[4:].split("\t", 1)[0].split(" ", 1)[0]
        if raw_path == "/dev/null":
            continue
        path = PurePosixPath(raw_path[2:] if raw_path.startswith(("a/", "b/")) else raw_path)
        if path.is_absolute() or ".." in path.parts:
            raise SystemExit(f"Unsafe path in Markdown source patch: {raw_path}")

result = subprocess.run(
    ["patch", "-p1", "-d", str(ROOT), "--batch", "--forward"],
    input=patch_text,
    text=True,
    capture_output=True,
)
if result.returncode != 0:
    raise SystemExit("Could not apply Markdown source patch:\n" + result.stdout + result.stderr)

required = [
    ROOT / "app/src/main/python/extract_mcq.py",
    ROOT / "app/src/main/java/com/mcqbooks/study/data/importer/MarkdownSearchIndex.kt",
    ROOT / "app/src/main/java/com/mcqbooks/study/ui/library/QuestionSearchDialog.kt",
    ROOT / "app/src/test/java/com/mcqbooks/study/data/importer/MarkdownSearchIndexTest.kt",
]
missing = [str(path) for path in required if not path.is_file()]
if missing:
    raise SystemExit("Markdown patch incomplete; missing: " + ", ".join(missing))
print("Applied on-device Markdown import and source-search patch.")
