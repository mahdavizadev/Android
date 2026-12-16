#!/usr/bin/env python3
"""Reject unsupported escapes in ordinary Kotlin strings and character literals."""
from __future__ import annotations
import sys
from pathlib import Path

VALID_ESCAPES = set("tbnr'\"\\$u")

def scan(text: str, path: Path) -> list[str]:
    errors: list[str] = []
    n = len(text)

    def skip_block_comment(i: int) -> int:
        depth = 1
        i += 2
        while i < n and depth:
            if text.startswith("/*", i):
                depth += 1
                i += 2
            elif text.startswith("*/", i):
                depth -= 1
                i += 2
            else:
                i += 1
        return i

    def scan_expression(i: int) -> int:
        depth = 1
        while i < n and depth:
            if text.startswith("//", i):
                end = text.find("\n", i + 2)
                i = n if end < 0 else end + 1
            elif text.startswith("/*", i):
                i = skip_block_comment(i)
            elif text.startswith('"""', i):
                end = text.find('"""', i + 3)
                i = n if end < 0 else end + 3
            elif text[i] == '"':
                i = scan_quoted(i, '"')
            elif text[i] == "'":
                i = scan_quoted(i, "'")
            elif text[i] == "{":
                depth += 1
                i += 1
            elif text[i] == "}":
                depth -= 1
                i += 1
            else:
                i += 1
        return i

    def scan_quoted(i: int, quote: str) -> int:
        i += 1
        while i < n:
            ch = text[i]
            if ch == "\\":
                if i + 1 >= n:
                    break
                esc = text[i + 1]
                line = text.count("\n", 0, i) + 1
                if esc == "u":
                    digits = text[i + 2:i + 6]
                    if len(digits) != 4 or any(c not in "0123456789abcdefABCDEF" for c in digits):
                        errors.append(f"{path}:{line}: malformed Unicode escape")
                    i += 6
                    continue
                if esc not in VALID_ESCAPES:
                    errors.append(f"{path}:{line}: invalid Kotlin escape \\{esc}")
                i += 2
                continue
            if quote == '"' and ch == "$" and i + 1 < n and text[i + 1] == "{":
                i = scan_expression(i + 2)
                continue
            if ch == quote:
                return i + 1
            i += 1
        return i

    i = 0
    while i < n:
        if text.startswith("//", i):
            end = text.find("\n", i + 2)
            i = n if end < 0 else end + 1
        elif text.startswith("/*", i):
            i = skip_block_comment(i)
        elif text.startswith('"""', i):
            end = text.find('"""', i + 3)
            i = n if end < 0 else end + 3
        elif text[i] == '"':
            i = scan_quoted(i, '"')
        elif text[i] == "'":
            i = scan_quoted(i, "'")
        else:
            i += 1
    return errors

def main() -> int:
    roots = [Path(arg) for arg in sys.argv[1:]] or [Path("MCQBooks")]
    files = [file for root in roots for file in root.rglob("*.kt")]
    errors = []
    for file in files:
        errors.extend(scan(file.read_text(encoding="utf-8", errors="replace"), file))
    if errors:
        print("Kotlin escape validation FAILED:")
        print("\n".join(f"  {item}" for item in errors))
        return 1
    print(f"Kotlin escape validation OK ({len(files)} Kotlin files)")
    return 0

if __name__ == "__main__":
    raise SystemExit(main())
