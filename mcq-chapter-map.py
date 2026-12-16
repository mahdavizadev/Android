"""Apply a versioned AI chapter map to extractor book.json output + simple post-extraction verification."""
import json
from pathlib import Path


class ChapterMapError(ValueError):
    pass


def validate_chapter_map(raw, page_count):
    data = json.loads(raw) if isinstance(raw, str) else raw
    if not isinstance(data, dict) or data.get("schema_version") != 1:
        raise ChapterMapError("Unsupported or missing schema_version (expected 1).")
    if data.get("pdf_page_count") != page_count:
        raise ChapterMapError(
            f"PDF page count mismatch: AI map says {data.get('pdf_page_count')}, actual PDF has {page_count} pages."
        )
    chapters = data.get("chapters")
    if not isinstance(chapters, list) or not chapters:
        raise ChapterMapError("The AI map must contain a non-empty chapters array.")
    total = data.get("total_questions")
    if not isinstance(total, int) or isinstance(total, bool) or total < 0:
        raise ChapterMapError("total_questions must be a non-negative integer.")
    seen = set()
    ranges = []
    expected_sum = 0
    normalized = []
    for item in chapters:
        if not isinstance(item, dict):
            raise ChapterMapError("Each chapter must be an object.")
        number = item.get("chapter_number")
        name = item.get("chapter_name")
        start = item.get("start_pdf_page")
        end = item.get("end_pdf_page")
        count = item.get("expected_question_count")
        if not isinstance(number, int) or isinstance(number, bool) or number < 1 or number in seen:
            raise ChapterMapError("Chapter numbers must be unique positive integers.")
        if not isinstance(name, str) or not name.strip():
            raise ChapterMapError(f"Chapter {number} needs a non-empty chapter_name.")
        if not all(isinstance(v, int) and not isinstance(v, bool) for v in (start, end, count)):
            raise ChapterMapError(f"Chapter {number}: page limits and expected_question_count must be integers.")
        if start < 1 or end < start or end > page_count:
            raise ChapterMapError(f"Chapter {number} has an invalid PDF page range.")
        if count < 0:
            raise ChapterMapError(f"Chapter {number} has a negative expected question count.")
        first = item.get("first_question_number")
        last = item.get("last_question_number")
        if (first is None) != (last is None):
            raise ChapterMapError(f"Chapter {number}: provide both first_question_number and last_question_number, or neither.")
        if first is not None and (not isinstance(first, int) or not isinstance(last, int) or first < 1 or last < first):
            raise ChapterMapError(f"Chapter {number}: invalid printed question-number range.")
        seen.add(number)
        ranges.append((start, end, number))
        expected_sum += count
        normalized.append(dict(
            chapter_number=number, chapter_name=name.strip(),
            start_pdf_page=start, end_pdf_page=end,
            expected_question_count=count,
            first_question_number=first, last_question_number=last,
        ))
    if sorted(seen) != list(range(1, len(seen) + 1)):
        raise ChapterMapError("Chapter numbers must be sequential starting at 1.")
    ranges.sort()
    for previous, current in zip(ranges, ranges[1:]):
        if current[0] <= previous[1]:
            raise ChapterMapError(f"Chapter page ranges overlap (chapters {previous[2]} and {current[2]}).")
    if expected_sum != total:
        raise ChapterMapError(f"Chapter expected counts sum to {expected_sum}, but total_questions is {total}.")
    return dict(data, chapters=normalized)


def is_valid_mcq(question):
    """Simple shape check: real MCQ needs a stem and at least 2 options.
    Answer is optional (user sets it while studying).
    """
    if not isinstance(question, dict):
        return False, "not an object"
    stem = (question.get("stem") or question.get("text") or question.get("question") or "").strip()
    if not stem:
        return False, "empty stem"
    options = question.get("options") or question.get("choices") or []
    if not isinstance(options, list):
        return False, "options not a list"
    real_options = [o for o in options if (isinstance(o, str) and o.strip()) or (isinstance(o, dict) and (o.get("text") or "").strip())]
    if len(real_options) < 2:
        return False, f"only {len(real_options)} option(s)"
    return True, "ok"


def apply_chapter_map(book_dir, raw_map):
    book_file = Path(book_dir) / "book.json"
    data = json.loads(book_file.read_text(encoding="utf-8"))
    pages = data.get("pages")
    questions = data.get("questions")
    if not isinstance(pages, list) or not isinstance(questions, list):
        raise ChapterMapError("Extractor output is missing pages or questions.")
    chapter_map = validate_chapter_map(raw_map, len(pages))
    page_chapters = [0] * len(pages)
    names = {}
    for chapter in chapter_map["chapters"]:
        number = chapter["chapter_number"]
        names[str(number)] = chapter["chapter_name"]
        for page_no in range(chapter["start_pdf_page"], chapter["end_pdf_page"] + 1):
            page_chapters[page_no - 1] = number
    for index, page in enumerate(pages):
        if isinstance(page, dict):
            page["chapter"] = page_chapters[index]
    actual = {str(c["chapter_number"]): 0 for c in chapter_map["chapters"]}
    unassigned = 0
    suspicious = []
    for q_index, question in enumerate(questions):
        source = question.get("source") or []
        page_index = None
        if source and isinstance(source[0], dict):
            page_index = source[0].get("page_index")
        if not isinstance(page_index, int) or page_index < 0 or page_index >= len(page_chapters):
            question["chapter"] = 0
            unassigned += 1
            continue
        chapter_no = page_chapters[page_index]
        question["chapter"] = chapter_no
        if chapter_no:
            actual[str(chapter_no)] += 1
        else:
            unassigned += 1
        ok, reason = is_valid_mcq(question)
        question["is_valid_mcq"] = ok
        if not ok:
            suspicious.append({
                "index": q_index,
                "qid": question.get("qid") or question.get("id"),
                "chapter": chapter_no,
                "reason": reason,
            })
            question["suspicious"] = True
            question["suspicious_reason"] = reason
        else:
            question["suspicious"] = False
    old_chapters = data.get("chapters") or {}
    chapters_out = {}
    for chapter in chapter_map["chapters"]:
        key = str(chapter["chapter_number"])
        old = old_chapters.get(key, {}) if isinstance(old_chapters, dict) else {}
        chapters_out[key] = {
            "preview": old.get("preview"),
            "page": chapter["start_pdf_page"] - 1,
            "name": chapter["chapter_name"],
        }
    data["chapters"] = chapters_out
    chapter_reports = []
    for c in chapter_map["chapters"]:
        key = str(c["chapter_number"])
        expected = c["expected_question_count"]
        found = actual[key]
        chapter_reports.append({
            "chapter_number": c["chapter_number"],
            "chapter_name": c["chapter_name"],
            "expected": expected,
            "actual": found,
            "difference": found - expected,
            "status": "ok" if found == expected else ("missing" if found < expected else "extra"),
        })
    report = {
        "schema_version": 2,
        "expected_total": chapter_map["total_questions"],
        "actual_total": len(questions),
        "unassigned_questions": unassigned,
        "suspicious_count": len(suspicious),
        "suspicious": suspicious,
        "chapters": chapter_reports,
        "has_problems": any(r["status"] != "ok" for r in chapter_reports) or unassigned > 0 or len(suspicious) > 0,
    }
    data["chapter_map"] = chapter_map
    data["chapter_count_report"] = report
    book_file.write_text(json.dumps(data, ensure_ascii=False, separators=(",", ":")), encoding="utf-8")
    return report
