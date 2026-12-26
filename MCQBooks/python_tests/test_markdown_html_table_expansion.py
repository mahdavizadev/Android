import json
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
        "# Chapter\n<table><tr><th>Topic</th><th>تعداد سئوالات</th></tr>"
        "<tr><td>One</td><td>1</td></tr><tr><td>تعداد سئوالات: 1</td><td></td></tr></table>\n"
        "1- A question?\nالف) A\nب) B\nج) C\nد) D\n",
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
