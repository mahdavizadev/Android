"""Deterministic synthetic book pages for the extractor tests (no real book content, nothing to download).

The pages follow the two layouts extract.py understands, at a size where one column is ~700 px wide:
  pill  : dashed coloured separator, black oval inside a coloured pill = the answer
  boxes : solid dark line with a centre dot as separator, four square boxes (one tinted) = the answer
Each page has a right and a left column (Persian reading order: right first).
"""
import random

import cv2
import numpy as np

SIZE = {"pill": (1818, 2571), "boxes": (1707, 2414)}          # (width, height)
TOP = {"pill": 0.093, "boxes": 0.075}
BOTTOM = {"pill": 0.927, "boxes": 0.945}
COLW = 700
WORDS = ("what is the most likely cause of this finding in a patient with fever and rash "
         "which of the following drugs treats it best choose one answer below").split()
INK = (35, 35, 35)


def blank(style):
    w, h = SIZE[style]
    return np.full((h, w, 3), 255, np.uint8)


def _line_of_text(img, x, y, rnd, width):
    words, text = [], ""
    while True:
        w = rnd.choice(WORDS)
        trial = (text + " " + w).strip()
        if cv2.getTextSize(trial, cv2.FONT_HERSHEY_SIMPLEX, 0.9, 2)[0][0] > width:
            break
        text = trial
    cv2.putText(img, text, (x, y), cv2.FONT_HERSHEY_SIMPLEX, 0.9, INK, 2, cv2.LINE_8)


def _text(img, x, y, n, rnd, width=600, step=36):
    for i in range(n):
        _line_of_text(img, x, y + i * step, rnd, width)
    return y + n * step


def _pill_separator(img, x0, y):
    for x in range(x0 + 20, x0 + 640, 20):                       # dashes: 12 px on, 8 px off
        cv2.line(img, (x, y), (x + 11, y), (180, 120, 240), 3, cv2.LINE_8)


def _pill_answer(img, x0, y, k):
    """k = 0..3: position of the black oval (0 is the leftmost = letter د)."""
    cv2.rectangle(img, (x0 + 10, y), (x0 + 250, y + 46), (210, 190, 255), -1)
    cx = x0 + 10 + int(round(COLW * (0.047 + 0.072 * k)))
    cv2.ellipse(img, (cx, y + 23), (18, 16), 0, 0, 360, (0, 0, 0), -1)


def _box_separator(img, x0, y):
    cv2.line(img, (x0 + 20, y), (x0 + 680, y), (60, 40, 120), 3, cv2.LINE_8)
    cv2.circle(img, (x0 + 350, y), 6, (60, 40, 120), -1)


def _box_answer(img, x0, y, k):
    """Four 60 px boxes at 72 px pitch, side lines at mid height, box k tinted."""
    w, h, pitch, first = 60, 36, 72, 212
    for i in range(4):
        x = x0 + first + i * pitch
        if i == k:
            cv2.rectangle(img, (x, y), (x + w, y + h), (190, 215, 250), -1)
        cv2.rectangle(img, (x, y), (x + w, y + h), (60, 40, 120), 3)
    mid = y + h // 2
    cv2.line(img, (x0 + 110, mid), (x0 + 200, mid), (60, 40, 120), 3)
    cv2.line(img, (x0 + 500, mid), (x0 + 600, mid), (60, 40, 120), 3)


def column_x(style, side):
    """Left x (page pixels) of the content in the right / left column. The gutter is at W/2."""
    w, _ = SIZE[style]
    cw = int(w * (0.385 if style == "pill" else 0.410))
    gx = w // 2
    return gx + 30 if side == "right" else gx - cw + 30


def draw_block(img, style, side, y, answer_k, lines=5, rnd=None):
    """stem, separator, a line of explanation, answer bar. Returns the y where the next block may start."""
    rnd = rnd or random.Random(1)
    x0 = column_x(style, side) - 30 + (0 if side == "right" else 0)
    x0 = column_x(style, side) - 30
    y = _text(img, x0 + 30, y + 30, lines, rnd)
    sep_y = y + 12
    (_pill_separator if style == "pill" else _box_separator)(img, x0, sep_y)
    y = _text(img, x0 + 30, sep_y + 40, 1, rnd, width=400)
    ans_y = y + 20
    (_pill_answer if style == "pill" else _box_answer)(img, x0, ans_y, answer_k)
    return ans_y + 46 + 40


def draw_stem_only(img, style, side, y, lines, rnd):
    x0 = column_x(style, side) - 30
    return _text(img, x0 + 30, y + 30, lines, rnd)


def draw_opener(img, style):
    """Tall flat box in the upper part of the page, like a chapter 'Preview' box."""
    w, h = img.shape[1], img.shape[0]
    fill = (232, 232, 232) if style == "pill" else (245, 245, 245)
    cv2.rectangle(img, (int(w * .12), int(h * .20)), (int(w * .88), int(h * .42)), fill, -1)
    cv2.putText(img, "Preview", (int(w * .45), int(h * .30)), cv2.FONT_HERSHEY_SIMPLEX, 1.6, INK, 3)
    return int(h * .42)


def make_page(style, right, left, opener=False, seed=0, spill=None):
    """right / left: lists of answer positions 0..3, one entry per question block in that column.

    spill=(lines_bottom_right, lines_top_left): after the right column's blocks a stem begins
    (no separator) and continues at the top of the left column, which then ends it with a separator."""
    rnd = random.Random(seed)
    img = blank(style)
    w, h = img.shape[1], img.shape[0]
    top = int(h * TOP[style]) + 20
    after = (draw_opener(img, style) + int(h * (0.025 if style == "pill" else 0.055)) + 20) if opener else top
    for side, ks in (("right", right), ("left", left)):
        y = after if opener else top
        if side == "left" and spill:
            y = _text(img, column_x(style, "left"), y + 30, spill[1], rnd)
            x0 = column_x(style, "left") - 30
            (_pill_separator if style == "pill" else _box_separator)(img, x0, y + 12)
            y += 52
            (_pill_answer if style == "pill" else _box_answer)(img, x0, y, 1)
            y += 46 + 40
        for k in ks:
            y = draw_block(img, style, side, y, k, rnd=rnd)
            assert y < h * BOTTOM[style], "test layout overflows the column"
        if side == "right" and spill:
            draw_stem_only(img, style, "right", y, spill[0], rnd)
    return img


def text_page(style, seed=0):
    """Plain page of text: no separators, no answer bars (cover, contents, or an unsupported layout)."""
    rnd = random.Random(seed)
    img = blank(style)
    h = img.shape[0]
    for side in ("right", "left"):
        _text(img, column_x(style, side), int(h * TOP[style]) + 60, 40, rnd, width=560, step=40)
    return img


def write_folder(folder, pages):
    folder.mkdir(parents=True, exist_ok=True)
    for i, img in enumerate(pages):
        ok, buf = cv2.imencode(".png", img)
        assert ok
        (folder / f"page{i + 1:03d}.png").write_bytes(buf.tobytes())
    return folder
