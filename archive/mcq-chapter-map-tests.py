import json
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "app" / "src" / "main" / "python"))
from chapter_map import ChapterMapError, apply_chapter_map, validate_chapter_map


def sample():
    return {
        "schema_version": 1, "book_title": "Test", "pdf_page_count": 4,
        "total_questions": 3,
        "chapters": [
            {"chapter_number": 1, "chapter_name": "A", "start_pdf_page": 1, "end_pdf_page": 2, "expected_question_count": 2},
            {"chapter_number": 2, "chapter_name": "B", "start_pdf_page": 3, "end_pdf_page": 4, "expected_question_count": 1},
        ],
    }


def test_valid_map_and_counts():
    assert validate_chapter_map(sample(), 4)["total_questions"] == 3


def test_rejects_page_count_mismatch():
    try:
        validate_chapter_map(sample(), 5)
    except ChapterMapError as error:
        assert "page count mismatch" in str(error)
    else:
        assert False


def test_rejects_overlapping_ranges():
    data = sample()
    data["chapters"][1]["start_pdf_page"] = 2
    try:
        validate_chapter_map(data, 4)
    except ChapterMapError as error:
        assert "overlap" in str(error)
    else:
        assert False


def test_rejects_expected_total_mismatch():
    data = sample()
    data["chapters"][0]["expected_question_count"] = 1
    try:
        validate_chapter_map(data, 4)
    except ChapterMapError as error:
        assert "sum" in str(error)
    else:
        assert False


def test_assigns_by_first_source_page_and_reports_actual(tmp_path):
    (tmp_path / "book.json").write_text(json.dumps({
        "format": 2,
        "pages": [{"name": f"{i}.png", "chapter": 1} for i in range(4)],
        "chapters": {"1": {"preview": "images/old.png", "page": 0}},
        "questions": [
            {"id": "q1", "chapter": 1, "source": [{"page_index": 0}]},
            {"id": "q2", "chapter": 1, "source": [{"page_index": 2}]},
            {"id": "q3", "chapter": 1, "source": [{"page_index": 3}]},
        ],
    }), encoding="utf-8")
    report = apply_chapter_map(tmp_path, sample())
    result = json.loads((tmp_path / "book.json").read_text(encoding="utf-8"))
    assert [p["chapter"] for p in result["pages"]] == [1, 1, 2, 2]
    assert [q["chapter"] for q in result["questions"]] == [1, 2, 2]
    assert report["chapters"][0]["actual"] == 1
    assert report["chapters"][0]["expected"] == 2
    assert result["chapters"]["1"]["preview"] == "images/old.png"
