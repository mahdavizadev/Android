import json
import pathlib
import sys

import pytest

HERE = pathlib.Path(__file__).resolve().parent
sys.path.insert(0, str(HERE))
sys.path.insert(0, str(HERE.parent / "app" / "src" / "main" / "python"))   # the REAL module the app ships

import extract  # noqa: E402
import synth  # noqa: E402


class Sink:
    """Stands in for the Kotlin ProgressSink / CancelFlag objects Chaquopy passes in."""

    def __init__(self, cancel_after=None, fail=False):
        self.calls, self.cancel_after, self.fail = [], cancel_after, fail

    def onProgress(self, page, total, questions):
        self.calls.append((page, total, questions))
        if self.fail:
            raise ValueError("ui went away")

    def isCancelled(self):
        return self.cancel_after is not None and len(self.calls) >= self.cancel_after


@pytest.fixture
def cut(tmp_path):
    """cut(pages, style='auto', **kw) -> (result dict, book.json dict, book folder)"""
    counter = {"n": 0}

    def run(pages, style="auto", name="book", lib=None, progress=None, cancel=None):
        counter["n"] += 1
        src = synth.write_folder(tmp_path / f"src{counter['n']}", pages)
        lib = lib or tmp_path / f"lib{counter['n']}"
        raw = extract.run_book(str(src), str(lib), name, progress=progress, cancel=cancel, style=style)
        out = lib / name
        book = json.loads((out / "book.json").read_text(encoding="utf-8"))
        return json.loads(raw), book, out

    return run


def assert_consistent(book):
    """Every question's chapter equals the chapter of its page (the app derives it from the page)."""
    pages = book["pages"]
    for q in book["questions"]:
        page = q["source"][0]["page_index"]
        assert q["chapter"] == pages[page]["chapter"], (q["id"], q["chapter"], pages[page])
