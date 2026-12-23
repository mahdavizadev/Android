"""Chaquopy entry points. Kotlin calls these functions through the shared contract."""
import json
from pathlib import Path
import extract
import chapter_map


def run_book(input_path, library_dir, name, provider=None, progress=None, cancel=None, chapter_map_json=None):
    """Cut a PDF (provider) or a folder of page pictures into question cards.
    Writes library_dir/name/book.json (format 2) and images/. Returns JSON text. Raises on failure
    (extract.Cancelled when cancel.isCancelled() turned true)."""
    raw = extract.run_book(str(input_path), str(library_dir), str(name),
                           provider=provider, progress=progress, cancel=cancel)
    if not chapter_map_json:
        return raw
    result = json.loads(raw)
    book_dir = Path(library_dir) / str(name)
    report = chapter_map.apply_chapter_map(book_dir, chapter_map_json)
    result["chapter_map_report"] = report
    mismatches = [str(c["chapter_name"]) + ": " + str(c["actual"]) + "/" + str(c["expected"]) for c in report["chapters"] if c["actual"] != c["expected"]]
    if mismatches or report["unassigned_questions"]:
        result["chapter_map_warning"] = "Chapter count mismatch (actual/expected): " + "; ".join(mismatches)
        if report["unassigned_questions"]:
            result["chapter_map_warning"] += "; unassigned questions: " + str(report["unassigned_questions"])
    result["report"] = (result.get("report", "") + "\nAI chapter map: "
        + str(report["actual_total"]) + " extracted / "
        + str(report["expected_total"]) + " expected; "
        + str(report["unassigned_questions"]) + " unassigned.")
    return json.dumps(result, ensure_ascii=False)


def run_markdown_import(source_path, output_dir, prefix="Q"):
    """Run the standalone Markdown MCQ extractor on a selected source file."""
    import sys
    import extract_mcq

    output = Path(output_dir)
    output.mkdir(parents=True, exist_ok=True)
    old_argv = sys.argv
    try:
        sys.argv = ["extract_mcq.py", str(source_path), "-o", str(output), "--prefix", str(prefix)]
        extract_mcq.main()
    finally:
        sys.argv = old_argv

    manifest = output / "import_manifest.json"
    questions = output / "questions_answers.json"
    if not manifest.is_file() or not questions.is_file():
        raise RuntimeError("Markdown extractor did not produce its import manifest and questions JSON")
    return json.dumps({
        "questions": str(questions),
        "manifest": str(manifest),
        "report": str(output / "validation_report.txt"),
        "review": str(output / "needs_review.csv"),
    }, ensure_ascii=False)


def cut_manual(input_path, book_dir, page_index, box, answer_box, provider=None):
    """Cut one question drawn by the user. Returns JSON text {"id","image","answer","answer_image"}."""
    return extract.cut_manual(str(input_path), str(book_dir), int(page_index), box, answer_box,
                              provider=provider)
