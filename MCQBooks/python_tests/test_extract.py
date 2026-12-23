"""Regression tests for the real extractor (app/src/main/python/extract.py), run on synthetic pages.

The main bug: Book started 'idle' and ignored every detection until a chapter Preview box was
recognised, so a book without one was scanned completely and yielded zero questions."""
import json

import pytest

import extract
import synth
from conftest import Sink, assert_consistent

STYLES = ["pill", "boxes"]
LETTERS = extract.LETTERS            # index 0..3 -> letter of the bar position: k=0 is the leftmost box = د


def letter(k):
    return LETTERS[3 - k]


def answers(book):
    return [q["answer"] for q in book["questions"]]


# ------------------------------------------------------------------ the bug: no chapter opener
@pytest.mark.parametrize("style", STYLES)
def test_book_without_chapter_opener_still_yields_questions(cut, style):
    pages = [synth.text_page(style),                                   # cover / contents
             synth.make_page(style, [0, 1, 2, 3], [3, 2, 1], seed=1),
             synth.make_page(style, [1, 2], [0, 0, 3], seed=2)]
    res, book, out = cut(pages)
    assert res["ok"] is True and res["status"] == "ok"
    assert res["questions"] == len(book["questions"]) == 12
    assert res["style"] == style and res["style_confidence"] == "high"
    image_files = list((out / "images").iterdir())
    assert image_files and all(path.suffix == ".png" for path in image_files)
    assert answers(book) == [letter(k) for k in [0, 1, 2, 3, 3, 2, 1, 1, 2, 0, 0, 3]]
    assert res["openers"] == 0 and book["chapters"] == {}


@pytest.mark.parametrize("style", STYLES)
def test_no_opener_book_is_one_consistent_chapter(cut, style):
    pages = [synth.make_page(style, [0, 1], [2], seed=3), synth.make_page(style, [3], [0, 1], seed=4)]
    _, book, _ = cut(pages)
    assert {q["chapter"] for q in book["questions"]} == {1}
    assert [p["chapter"] for p in book["pages"]] == [1, 1]          # not 0: Kotlin copies this onto questions
    assert [q["number"] for q in book["questions"]] == [1, 2, 3, 4, 5, 6]
    assert [q["legacy_id"] for q in book["questions"]][:2] == ["ch01_q001", "ch01_q002"]
    assert_consistent(book)


@pytest.mark.parametrize("style", STYLES)
def test_unmarked_right_column_is_not_glued_to_first_left_column_question(cut, style):
    """Unmarked furniture in the earlier right column must not contaminate the first MCQ."""
    import random

    page = synth.blank(style)
    h = page.shape[0]
    top = int(h * synth.TOP[style]) + 20
    rnd = random.Random(17)
    synth.draw_stem_only(page, style, "right", top, 8, rnd)
    synth.draw_block(page, style, "left", top, 2, rnd=rnd)

    _, book, _ = cut([page], style=style)
    assert len(book["questions"]) == 1
    assert [s["page_index"] for s in book["questions"][0]["source"]] == [0]
    assert not any("spans columns" in f for f in book["questions"][0]["flags"])


@pytest.mark.parametrize("style", STYLES)
def test_cover_page_is_not_glued_onto_the_first_question(cut, style):
    pages = [synth.text_page(style, 1), synth.text_page(style, 2), synth.make_page(style, [0], [], seed=5)]
    _, book, _ = cut(pages)
    first = book["questions"][0]
    assert [s["page_index"] for s in first["source"]] == [2]
    assert not any("spans columns" in f for f in first["flags"])


# ------------------------------------------------------------------ chapter openers keep working
@pytest.mark.parametrize("style", STYLES)
def test_chapter_openers_set_boundaries_and_restart_numbering(cut, style):
    pages = [synth.text_page(style),
             synth.make_page(style, [0, 1], [2], opener=True, seed=1),       # chapter 1 opens
             synth.make_page(style, [3, 2], [1], seed=2),
             synth.make_page(style, [0], [1, 2], opener=True, seed=3),       # chapter 2 opens
             synth.make_page(style, [2], [3], seed=4)]
    res, book, out = cut(pages)
    assert res["openers"] == 2 and res["ok"]
    assert [p["chapter"] for p in book["pages"]] == [0, 1, 1, 2, 2]        # before chapter 1 stays 0
    by_ch = {c: [q for q in book["questions"] if q["chapter"] == c] for c in (1, 2)}
    assert [len(by_ch[1]), len(by_ch[2])] == [6, 5] and len(book["questions"]) == 11
    assert [q["number"] for q in by_ch[1]] == [1, 2, 3, 4, 5, 6]
    assert [q["number"] for q in by_ch[2]] == [1, 2, 3, 4, 5]
    assert sorted(book["chapters"]) == ["1", "2"]
    assert [book["chapters"][c]["page"] for c in ("1", "2")] == [1, 3]
    for c in book["chapters"].values():
        assert (out / c["preview"]).is_file()
    assert_consistent(book)


@pytest.mark.parametrize("style", STYLES)
def test_questions_before_the_first_opener_are_chapter_zero(cut, style):
    """A missed chapter-1 opener must not hide that chapter's questions; they sit in 'Before chapter 1'."""
    pages = [synth.make_page(style, [0, 1], [2], seed=1),
             synth.make_page(style, [3], [1], seed=2),
             synth.make_page(style, [2], [0], opener=True, seed=3),
             synth.make_page(style, [1], [], seed=4)]
    res, book, _ = cut(pages)
    assert [p["chapter"] for p in book["pages"]] == [0, 0, 1, 1]
    pre = [q for q in book["questions"] if q["chapter"] == 0]
    assert len(pre) == 5 and [q["number"] for q in pre] == [1, 2, 3, 4, 5]
    assert all(q["legacy_id"] is None for q in pre)            # would collide with chapter 1's old ids
    assert len([q for q in book["questions"] if q["chapter"] == 1]) == 3
    assert any("before the first chapter opener" in w for w in res["warnings"])
    assert_consistent(book)


# ------------------------------------------------------------------ order, pages, columns
@pytest.mark.parametrize("style", STYLES)
def test_reading_order_is_right_column_then_left_across_pages(cut, style):
    pages = [synth.make_page(style, [0, 1], [2, 3], seed=1), synth.make_page(style, [1], [2], seed=2)]
    _, book, _ = cut(pages)
    seq = [(q["source"][0]["page_index"], 0 if (q["source"][0]["box"][0] + q["source"][0]["box"][2]) / 2 > .5 else 1)
           for q in book["questions"]]
    assert seq == [(0, 0), (0, 0), (0, 1), (0, 1), (1, 0), (1, 1)]
    ids = [q["id"] for q in book["questions"]]
    assert ids == sorted(ids) and len(set(ids)) == len(ids)
    assert all(i.startswith("p000") for i in ids)


@pytest.mark.parametrize("style", STYLES)
def test_question_spanning_right_bottom_to_left_top(cut, style):
    pages = [synth.make_page(style, [0, 1, 2], [3], seed=1, spill=(3, 3))]
    _, book, _ = cut(pages)
    spanning = [q for q in book["questions"] if len(q["source"]) == 2]
    assert len(spanning) == 1
    q = spanning[0]
    assert any("spans columns" in f for f in q["flags"])
    right, left = q["source"]
    centre = lambda b: (b[0] + b[2]) / 2
    assert centre(right["box"]) > .5 > centre(left["box"])    # right column piece first
    assert q["answer"] == letter(1)
    assert len(book["questions"]) == 5


# ------------------------------------------------------------------ zero results are failures
@pytest.mark.parametrize("style", STYLES)
def test_blank_book_is_an_explicit_failure(cut, style):
    pages = [synth.blank(style) for _ in range(4)]
    res, book, out = cut(pages)
    assert res["ok"] is False and res["status"] == "no_questions" and res["questions"] == 0
    assert res["style_confidence"] == "none"
    assert "NO QUESTIONS DETECTED" in res["report"] and "Pages: 4" in res["report"]
    assert "No page had any separator" in res["report"]
    assert (out / "diagnostics.txt").is_file() and (out / "diagnostics.json").is_file()
    assert book["questions"] == [] and len(book["pages"]) == 4        # pages stay usable for manual cutting
    assert book["diagnostics"]["status"] == "no_questions"


def test_unsupported_layout_is_an_explicit_failure(cut):
    res, book, _ = cut([synth.text_page("pill", s) for s in range(5)])
    assert res["ok"] is False and res["questions"] == 0
    assert res["separators"] == 0 and res["answer_bars"] == 0
    assert "probably not supported" in res["report"]
    assert any("only the default" in w for w in res["warnings"])


def test_zero_result_never_touches_an_existing_book(cut, tmp_path):
    """Re-running on a failing scan must leave the old book.json and its images alone."""
    good = [synth.make_page("pill", [0, 1], [2], seed=1)]
    lib = tmp_path / "shared"
    res, book, out = cut(good, lib=lib)
    assert res["ok"]
    before = (out / "book.json").read_bytes()
    images = sorted(p.name for p in (out / "images").iterdir())
    res2, _, _ = cut([synth.blank("pill") for _ in range(2)], lib=lib)
    assert res2["ok"] is False
    assert (out / "book.json").read_bytes() == before
    assert sorted(p.name for p in (out / "images").iterdir()) == images


def test_no_pages_raises(tmp_path):
    (tmp_path / "empty").mkdir()
    with pytest.raises(RuntimeError, match="No pages"):
        extract.run_book(str(tmp_path / "empty"), str(tmp_path / "lib"), "x")


# ------------------------------------------------------------------ style choice and confidence
@pytest.mark.parametrize("style", STYLES)
def test_choose_style_is_confident_on_real_evidence(style, tmp_path):
    pages = extract.Pages(synth.write_folder(tmp_path / "p", [
        synth.text_page(style), synth.make_page(style, [0, 1, 2], [3, 2], seed=1)]))
    info = extract.choose_style(pages)
    assert info["style"] == style and info["confidence"] == "high"
    other = "boxes" if style == "pill" else "pill"
    assert info["evidence"][other] == 0 and info["evidence"][style] >= 10


def test_choose_style_blank_is_none_not_a_silent_pill(tmp_path):
    pages = extract.Pages(synth.write_folder(tmp_path / "p", [synth.blank("boxes")] * 3))
    info = extract.choose_style(pages)
    assert info["confidence"] == "none" and info["note"]
    assert info["scores"] == {k: dict(answers=0, separators=0) for k in extract.STYLES}


def test_choose_style_weak_evidence_is_low(tmp_path):
    pages = extract.Pages(synth.write_folder(tmp_path / "p", [synth.make_page("boxes", [2], [], seed=1)]))
    info = extract.choose_style(pages)
    assert info["style"] == "boxes" and info["confidence"] == "low"


def test_style_is_sampled_across_the_whole_book(tmp_path, monkeypatch):
    """Evidence only in the last pages (long front matter) must still select the right style.
    The old code looked at the first 16 pages only."""
    monkeypatch.setattr(extract, "STYLE_SAMPLE", 4)
    pages = [synth.text_page("boxes", i) for i in range(9)] + [synth.make_page("boxes", [0, 1, 2], [3], seed=9)]
    book = extract.Pages(synth.write_folder(tmp_path / "p", pages))
    assert extract.choose_style(book)["style"] == "boxes"
    assert extract.guess_style(book) == "boxes"


def test_forced_style_is_reported_as_such(cut):
    res, book, _ = cut([synth.make_page("pill", [0], [1], seed=1)], style="pill")
    assert res["ok"] and res["style_confidence"] == "forced"
    assert book["diagnostics"]["style_scores"] is None


# ------------------------------------------------------------------ progress and diagnostics
@pytest.mark.parametrize("style", STYLES)
def test_progress_and_diagnostics_agree(cut, style):
    pages = [synth.make_page(style, [0, 1], [2], seed=1), synth.text_page(style),
             synth.make_page(style, [3, 2], [1, 0], opener=True, seed=2)]
    sink = Sink()
    res, book, out = cut(pages, progress=sink)
    assert [c[0] for c in sink.calls] == [1, 2, 3] and {c[1] for c in sink.calls} == {3}
    qs = [c[2] for c in sink.calls]
    assert qs == sorted(qs) and qs[-1] == res["questions"] == 7
    d = book["diagnostics"]
    full = json.loads((out / "diagnostics.json").read_text(encoding="utf-8"))
    assert d["pages"] == 3 and d["questions"] == 7 and d["chapter_openers"] == 1 and d["opener_pages"] == [3]
    assert d["separators"] == d["answer_bars"] == 7
    assert [r[4] for r in full["per_page"]] == [3, 0, 4]                # questions created per page
    assert sum(r[1] for r in full["per_page"]) == d["separators"]
    assert sum(r[2] for r in full["per_page"]) == d["answer_bars"]
    assert d["style"] == style and d["style_confidence"] == "high"
    assert d["questions_without_answer"] == 0 and d["skipped_pieces"] >= 0
    assert "Pages: 3" in res["report"] and "Questions: 7" in res["report"]
    assert len(res["report"]) <= 1800


def test_progress_callback_failure_is_reported_not_hidden(cut):
    sink = Sink(fail=True)
    res, book, _ = cut([synth.make_page("pill", [0], [1], seed=1), synth.make_page("pill", [2], [], seed=2)],
                       progress=sink)
    assert res["ok"] and len(sink.calls) == 2                 # the scan carried on
    assert any("progress callback failed" in w and "ui went away" in w for w in res["warnings"])


def test_cancel_stops_the_scan(cut):
    pages = [synth.make_page("pill", [0], [1], seed=i) for i in range(3)]
    flag = Sink(cancel_after=1)            # Kotlin's CancelFlag: turns true after the first page was reported
    with pytest.raises(extract.Cancelled):
        cut(pages, style="pill", progress=flag, cancel=flag)
    assert len(flag.calls) == 1            # and the scan really stopped there


def test_runaway_stem_memory_is_bounded(cut, monkeypatch):
    """A long run of pages without separators must not pile up page crops until the phone runs out of memory."""
    monkeypatch.setattr(extract, "MAX_STEM_PIECES", 3)
    pages = [synth.make_page("pill", [0], [], seed=1)] + [synth.text_page("pill", i) for i in range(3)]
    res, book, _ = cut(pages, style="pill")
    assert res["ok"] and book["diagnostics"]["stem_overflow"] > 0
    assert any("stem piece" in w for w in book["diagnostics"]["warnings"])


# ------------------------------------------------------------------ manual cutting is untouched
def test_manual_cut_still_works_on_a_cut_book(cut, tmp_path):
    style = "pill"
    pages = [synth.make_page(style, [0], [], seed=1)]
    _, book, out = cut(pages, style=style)
    src = tmp_path / "src1"
    W, H = synth.SIZE[style]
    top = int(H * synth.TOP[style]) + 20
    x0 = synth.column_x(style, "right") - 30
    ans_y = top + 318
    box = [(x0 + 20) / W, (top + 20) / H, (x0 + 650) / W, (top + 230) / H]
    abox = [(x0 + 5) / W, (ans_y - 4) / H, (x0 + 260) / W, (ans_y + 50) / H]
    got = json.loads(extract.cut_manual(str(src), str(out), 0, box, abox))
    assert got["id"].startswith("m0000_0_") and got["answer"] == letter(0)
    assert (out / got["image"]).is_file() and (out / got["answer_image"]).is_file()
    assert json.loads(extract.cut_manual(str(src), str(out), 0, box, None))["answer"] is None


def test_manual_images_survive_a_recut_of_the_same_folder(cut, tmp_path):
    lib = tmp_path / "keep"
    pages = [synth.make_page("pill", [0, 1], [], seed=1)]
    _, _, out = cut(pages, style="pill", lib=lib)
    manual = out / "images" / "m0000_0_0500.png"
    manual.write_bytes(b"x")
    cut(pages, style="pill", lib=lib)
    assert manual.is_file()
