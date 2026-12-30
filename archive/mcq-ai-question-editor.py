#!/usr/bin/env python3
from pathlib import Path
import base64
import lzma
import subprocess

root = Path(__file__).resolve().parent
encoded = (root / "mcq-ai-question-editor.patch.xz.b64").read_text(encoding="ascii").strip()
patch = lzma.decompress(base64.b64decode(encoded, validate=True))
patch_file = root / "mcq-ai-question-editor.patch"
patch_file.write_bytes(patch)
subprocess.run(["git", "apply", "--check", "--directory=MCQBooks", str(patch_file)], check=True)
subprocess.run(["git", "apply", "--directory=MCQBooks", str(patch_file)], check=True)
print("Added before/after insertion and strict AI JSON import to the text question editor.")
