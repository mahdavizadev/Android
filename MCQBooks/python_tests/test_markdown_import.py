import json
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parents[1] / "app" / "src" / "main" / "python"))
import extract_mcq


def test_html_table_and_appendix_are_importable(tmp_path, monkeypatch):
    markdown = """# Pulmonology

<table>
<tr><th>Topic</th><th>تعداد سئوالات</th></tr>
<tr><td>Asthma</td><td>1</td></tr>
<tr><td>تعداد سئوالات: 1</td><td></td></tr>
</table>

## Asthma
1- Which finding is typical in bronchial asthma?
الف) Wheezing
ب) Bradycardia
ج) Hypothermia
د) Jaundice

## ضمیمه
تعداد سئوالات 1
### Board exam
1- Which symptom may occur in pulmonary embolism?
الف) Pleuritic pain
ب) Hair loss
ج) Deafness
د) Rash
"""
    source = tmp_path / "Pulmonology.md"
    output = tmp_path / "out"
    source.write_text(markdown, encoding="utf-8")
    monkeypatch.setattr(sys, "argv", ["extract_mcq.py", str(source), "-o", str(output), "--prefix", "PULM"])

    extract_mcq.main()

    data = json.loads((output / "import_manifest.json").read_text(encoding="utf-8"))
    assert data["totals"]["expected"] == 1
    assert data["totals"]["found"] == 1
    assert data["totals"]["appendix_found"] == 1
    assert [q["chapter_title"] for q in data["questions"]] == ["Pulmonology", "ضمیمه"]
    assert (output / "questions_answers.json").is_file()
    assert (output / "validation_report.txt").is_file()


def test_missing_answers_are_not_review_alarms_but_suspicious_stems_are(tmp_path, monkeypatch):
    markdown = """# Cardiology

| Topic | تعداد سئوالات |
|---|---:|
| ECG | 2 |
| تعداد سئوالات: 2 | |

## ECG
1- What is the ECG finding?
الف) ST elevation
ب) ST depression
ج) Normal ECG
د) Tall T waves

2- ECG?
الف) Option A
ب) Option B
ج) Option C
د) Option D
"""
    source = tmp_path / "Cardiology.md"
    output = tmp_path / "out"
    source.write_text(markdown, encoding="utf-8")
    monkeypatch.setattr(sys, "argv", ["extract_mcq.py", str(source), "-o", str(output)])

    extract_mcq.main()

    data = json.loads((output / "import_manifest.json").read_text(encoding="utf-8"))
    missing = next(q for q in data["questions"] if q["number"] == 1)
    suspicious = next(q for q in data["questions"] if q["number"] == 2)
    assert missing["answer"] is None
    assert missing["review_kind"] == "accepted"
    assert "answer_missing" not in missing["flags"]
    assert suspicious["review_kind"] == "suspicious"
    assert "suspicious_stem" in suspicious["flags"][0].split(";")
    assert data["totals"]["without_answer"] == 2
    assert data["totals"]["suspicious_questions"] == 1
    review_csv = (output / "needs_review.csv").read_text(encoding="utf-8-sig")
    assert "answer_missing" not in review_csv
