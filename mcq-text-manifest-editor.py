#!/usr/bin/env python3
"""Apply the embedded-manifest and text-question-editor patch to the CI-extracted MCQBooks tree."""
from pathlib import Path
import base64
import lzma
import subprocess

ROOT = Path(__file__).resolve().parent
PATCH_DATA = ROOT / "mcq-text-manifest-editor.patch.xz.b64"
PATCH_FILE = ROOT / "mcq-text-manifest-editor.patch"
encoded = PATCH_DATA.read_text(encoding="ascii").strip()
patch = lzma.decompress(base64.b64decode(encoded, validate=True))
PATCH_FILE.write_bytes(patch)
subprocess.run(["git", "apply", "--check", "--directory=MCQBooks", str(PATCH_FILE)], check=True)
subprocess.run(["git", "apply", "--directory=MCQBooks", str(PATCH_FILE)], check=True)
print("Applied embedded manifest, text-only warning policy, question editor, and backup changes.")
