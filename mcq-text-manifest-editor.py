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
if progress.is_file() and "## Embedded text manifest, warning cleanup, and question editor" in progress.read_text(encoding="utf-8"):
    sections = re.split(rb"(?=diff --git )", patch)
    patch = b"".join(section for section in sections if not section.startswith(b"diff --git a/PROGRESS.md b/PROGRESS.md"))
PATCH_FILE.write_bytes(patch)
subprocess.run(["git", "apply", "--check", "--directory=MCQBooks", str(PATCH_FILE)], check=True)
subprocess.run(["git", "apply", "--directory=MCQBooks", str(PATCH_FILE)], check=True)
print("Applied embedded manifest, text-only warning policy, question editor, and backup changes.")
