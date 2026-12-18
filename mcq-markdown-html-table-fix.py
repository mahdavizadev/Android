#!/usr/bin/env python3
"""Repair Markdown HTML-table expansion in the freshly extracted MCQ Books source."""
from pathlib import Path

ROOT = Path("MCQBooks")
extractor = ROOT / "app/src/main/python/extract_mcq.py"
if not extractor.is_file():
    raise SystemExit(f"Missing Markdown extractor: {extractor}")

source = extractor.read_text(encoding="utf-8")
if "SOURCE_LINE_MAP = []" in source and "Expand every HTML table row without losing rows" in source:
    print("Markdown HTML-table fix is already applied.")
else:
    start = source.find("def normalize_html_tables(lines):")
    end = source.find("\ndef preprocess(path):", start)
    if start < 0 or end < 0:
        raise SystemExit("Could not locate the exact normalize_html_tables function boundaries.")

    replacement = r'''SOURCE_LINE_MAP = []

def normalize_html_tables(lines):
    """Expand every HTML table row without losing rows or original source locations."""
    global SOURCE_LINE_MAP
    text = "\n".join(lines)
    table_re = re.compile(r"<table\b[^>]*>.*?</table>", re.I | re.S)
    matches = list(table_re.finditer(text))
    if not matches:
        SOURCE_LINE_MAP = list(range(1, len(lines) + 1))
        return lines

    output = []
    source_map = []

    def append_original(segment, start_line):
        parts = segment.split("\n")
        if not output:
            output.append(parts[0])
            source_map.append(start_line + 1)
        else:
            output[-1] += parts[0]
        for offset, part in enumerate(parts[1:], 1):
            output.append(part)
            source_map.append(start_line + offset + 1)

    cursor = 0
    for match in matches:
        prefix = text[cursor:match.start()]
        append_original(prefix, text.count("\n", 0, cursor))
        table = match.group(0)
        rows = []
        row_lines = []
        for row_match in re.finditer(r"<tr\b[^>]*>(.*?)</tr\s*>", table, re.I | re.S):
            cells = re.findall(r"<(?:th|td)\b[^>]*>(.*?)</(?:th|td)\s*>", row_match.group(1), re.I | re.S)
            if cells:
                rows.append("| " + " | ".join(_html_cell_text(cell) for cell in cells) + " |")
                row_lines.append(text.count("\n", 0, match.start() + row_match.start()) + 1)

        if rows:
            # A table is block content. Keep any preceding text on its own line.
            if not output:
                output.append(rows[0])
                source_map.append(row_lines[0])
            elif output[-1] == "":
                output[-1] = rows[0]
                source_map[-1] = row_lines[0]
            else:
                output.append(rows[0])
                source_map.append(row_lines[0])
            for row, source_line in zip(rows[1:], row_lines[1:]):
                output.append(row)
                source_map.append(source_line)

        # Force following source text onto a fresh line instead of appending it to the last cell.
        end_line = text.count("\n", 0, match.end()) + 1
        output.append("")
        source_map.append(end_line)
        cursor = match.end()

    append_original(text[cursor:], text.count("\n", 0, cursor))
    if len(source_map) != len(output):
        raise RuntimeError("Markdown source-line map is inconsistent")
    SOURCE_LINE_MAP = source_map
    return output
'''
    source = source[:start] + replacement + source[end:]

    old = '                               source_line_start=o_lo + 1, source_line_end=o_hi))'
    new = '''                               source_line_start=SOURCE_LINE_MAP[o_lo] if o_lo < len(SOURCE_LINE_MAP) else o_lo + 1,
                               source_line_end=SOURCE_LINE_MAP[min(max(o_hi - 1, o_lo), len(SOURCE_LINE_MAP) - 1)] if SOURCE_LINE_MAP else o_hi,
                               source_line_start_index=o_lo, source_line_end_index=max(o_lo, o_hi - 1)))'''
    if source.count(old) != 1:
        raise SystemExit(f"Expected one question source-line constructor; found {source.count(old)}")
    source = source.replace(old, new, 1)

    old = '''            line_start = (previous["source_line_end"] + 1) if previous else (ch["end"] + 1)
            line_end = (following["source_line_start"] - 1) if following else len(lines)
            excerpt = "\\\\\\\\n".join(lines[max(0, line_start - 1):max(0, line_end)])[:5000].strip()
            missing_questions.append(dict(
                chapter_no=ci, chapter_title=ch["title"], number=missing_number,
                after_question=previous["n"] if previous else None,
                before_question=following["n"] if following else None,
                source_line_start=line_start, source_line_end=max(line_start, line_end),
                source_excerpt=excerpt, status="unresolved",
            ))'''
    if source.count(old) != 1:
        # Avoid changing source excerpts if a later compatible extractor revision has moved this block.
        raise SystemExit("Could not locate the exact missing-question source excerpt block.")
    new = '''            line_start_index = previous["source_line_end_index"] + 1 if previous else ch["end"]
            line_end_index = following["source_line_start_index"] - 1 if following else len(lines) - 1
            excerpt = "\\\\\\\\n".join(lines[max(0, line_start_index):max(0, line_end_index + 1)])[:5000].strip()
            line_start = SOURCE_LINE_MAP[line_start_index] if 0 <= line_start_index < len(SOURCE_LINE_MAP) else line_start_index + 1
            line_end = SOURCE_LINE_MAP[line_end_index] if 0 <= line_end_index < len(SOURCE_LINE_MAP) else line_start
            missing_questions.append(dict(
                chapter_no=ci, chapter_title=ch["title"], number=missing_number,
                after_question=previous["n"] if previous else None,
                before_question=following["n"] if following else None,
                source_line_start=line_start, source_line_end=max(line_start, line_end),
                source_excerpt=excerpt, status="unresolved",
            ))'''
    source = source.replace(old, new, 1)

    old = '            table_line_start=ch["start"] + 1, table_line_end=ch["end"],'
    new = '''            table_line_start=SOURCE_LINE_MAP[ch["start"]] if ch["start"] < len(SOURCE_LINE_MAP) else ch["start"] + 1,
            table_line_end=SOURCE_LINE_MAP[min(max(ch["end"] - 1, ch["start"]), len(SOURCE_LINE_MAP) - 1)] if SOURCE_LINE_MAP else ch["end"],'''
    if source.count(old) != 1:
        raise SystemExit(f"Expected one chapter table-line mapping; found {source.count(old)}")
    source = source.replace(old, new, 1)
    extractor.write_text(source, encoding="utf-8")

tests = ROOT / "python_tests/test_markdown_html_table_expansion.py"
tests.write_text(r'''import json
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parents[1] / "app" / "src" / "main" / "python"))
import extract_mcq


def _table(topic: str, count: int) -> str:
    # Deliberately one physical line: this is a common AI/OCR Markdown export shape.
    return (
        "<table><tr><th>Topic</th><th>تعداد سئوالات</th></tr>"
        f"<tr><td>{topic}</td><td>{count}</td></tr>"
        f"<tr><td>تعداد سئوالات: {count}</td><td></td></tr></table>"
    )


def test_single_line_html_chapter_tables_keep_every_row_and_chapter(tmp_path, monkeypatch):
    markdown = f"""# HIV
{_table("HIV", 2)}

## HIV
1- Which finding is associated with HIV infection?
الف) Opportunistic infection
ب) Hypercalcemia
ج) Bradycardia
د) Cataract

2- Which test is used in HIV screening?
الف) ELISA
ب) ECG
ج) EEG
د) Spirometry

# Sepsis
{_table("Sepsis", 1)}

## Sepsis
1- Which finding suggests sepsis?
الف) Fever
ب) Hair loss
ج) Deafness
د) Rash
"""
    source = tmp_path / "Infectious Diseases.md"
    output = tmp_path / "out"
    source.write_text(markdown, encoding="utf-8")
    monkeypatch.setattr(
        sys, "argv",
        ["extract_mcq.py", str(source), "-o", str(output), "--prefix", "ID"],
    )

    extract_mcq.main()

    manifest = json.loads((output / "import_manifest.json").read_text(encoding="utf-8"))
    assert manifest["totals"]["expected"] == 3
    assert manifest["totals"]["found"] == 3
    assert [chapter["title"] for chapter in manifest["chapters"]] == ["HIV", "Sepsis"]
    assert [chapter["found_count"] for chapter in manifest["chapters"]] == [2, 1]
    assert [(q["chapter_title"], q["number"]) for q in manifest["questions"]] == [
        ("HIV", 1), ("HIV", 2), ("Sepsis", 1),
    ]

    # Expanded table rows must not shift the original Markdown line references.
    original_lines = markdown.splitlines()
    for question in manifest["questions"]:
        source_line = original_lines[question["source_line_start"] - 1]
        assert source_line.startswith(f"{question['number']}- ")


def test_html_table_row_expansion_maps_generated_rows_to_original_line(tmp_path):
    source = tmp_path / "inline.md"
    source.write_text(
        "# Chapter\\n<table><tr><th>Topic</th><th>تعداد سئوالات</th></tr>"
        "<tr><td>One</td><td>1</td></tr><tr><td>تعداد سئوالات: 1</td><td></td></tr></table>\\n"
        "1- A question?\\nالف) A\\nب) B\\nج) C\\nد) D\\n",
        encoding="utf-8",
    )
    lines = extract_mcq.preprocess(source)
    rows = [line for line in lines if line.startswith("|")]
    assert len(rows) == 3
    assert rows[0].startswith("| Topic |")
    assert rows[1].startswith("| One |")
    assert rows[2].startswith("| تعداد سئوالات")
    assert len(extract_mcq.SOURCE_LINE_MAP) == len(lines)
    assert extract_mcq.SOURCE_LINE_MAP[1:4] == [2, 2, 2]
''', encoding="utf-8")
print("Applied Markdown HTML-table expansion and added focused regression tests.")
