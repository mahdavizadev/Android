#!/usr/bin/env python3
"""Step 1: cut QB-series books into question images + answers. Offline, no AI, no OCR.

On the phone this module is driven by bridge.py (Chaquopy): run_book() / cut_manual().
Desktop:  python extract.py <folder_of_page_images | book.pdf> <library_dir> --name "Dermatology"
Needs:  numpy + opencv-python(-headless)   (desktop PDF input also needs pymupdf)
Writes book.json FORMAT 2 (ids p0045_0_0412, sortKey order is derived by the app).

Logic: pages are read right column, then left column. In every chapter:
  question = from the previous answer bar (or chapter start) to the next separator line
  answer   = the first answer bar after that separator
"""
import argparse, html, json, math, os, re, sys
from pathlib import Path
import cv2
import numpy as np

LETTERS = ["الف", "ب", "ج", "د"]
COLW = 700                      # every column is rescaled to this width for detection
MAX_STEM_PIECES = 8             # a question never spans more column pieces than this; bounds memory
STYLE_SAMPLE = 24               # pages (spread over the whole book) used to choose the layout style
STYLE_SAMPLE_WIDE = 120         # wider second look when the first sample shows no evidence at all
STYLES = {                      # body top/bottom, column width (fractions of the page), chapter gap
    "pill":  dict(top=0.093, bottom=0.927, colw=0.385, gap=0.025),   # round الف ب ج د bar
    "boxes": dict(top=0.075, bottom=0.945, colw=0.410, gap=0.055),   # square boxes (radiology)
}


# ---------------------------------------------------------------- input
def natural(p):
    return [int(t) if t.isdigit() else t for t in re.split(r"(\d+)", p.name)]


class Cancelled(Exception):
    pass


def _to_bytes(arr):
    """Java byte[] (Chaquopy jarray) or bytes -> bytes."""
    try:
        return bytes(arr)
    except Exception:
        return bytes((int(v) & 0xFF) for v in arr)


class Pages:
    """Pages of a book: a Kotlin PageProvider (PDF on the phone), a PDF (desktop) or a folder of pictures."""

    def __init__(self, src, dpi=200, provider=None):
        self.src, self.dpi, self.cache, self.provider = Path(src), dpi, {}, provider
        self.doc, self.files = None, []
        if provider is not None:
            self.names = []
            for i in range(int(provider.count())):
                nm = str(provider.name(i) or "")
                self.names.append(nm or f"p{i+1:04d}")
        elif self.src.suffix.lower() == ".pdf":
            import fitz
            self.doc = fitz.open(self.src)
            self.names = [f"p{i+1:04d}" for i in range(len(self.doc))]
        else:
            self.files = sorted((p for p in self.src.iterdir()
                                 if p.suffix.lower() in (".png", ".jpg", ".jpeg", ".png")), key=natural)
            self.names = [p.name for p in self.files]

    def __len__(self):
        return len(self.names)

    def __getitem__(self, i):
        if i not in self.cache:
            if len(self.cache) > 5:
                self.cache.pop(next(iter(self.cache)))
            if self.provider is not None:
                data = _to_bytes(self.provider.renderPng(i, self.dpi))
                img = cv2.imdecode(np.frombuffer(data, np.uint8), cv2.IMREAD_COLOR)
            elif self.doc is not None:
                pix = self.doc[i].get_pixmap(dpi=self.dpi, alpha=False)
                a = np.frombuffer(pix.samples, np.uint8).reshape(pix.height, pix.width, 3)
                img = cv2.cvtColor(a, cv2.COLOR_RGB2BGR)
            else:   # imdecode handles Persian file names
                img = cv2.imdecode(np.fromfile(str(self.files[i]), np.uint8), cv2.IMREAD_COLOR)
            if img is None:
                raise RuntimeError(f"cannot read page {i}")
            self.cache[i] = img
        return self.cache[i]


# ---------------------------------------------------------------- layout
def channels(img):
    """(colourfulness, brightness). max-min is used because HSV saturation is noisy on X-rays."""
    chroma = img.max(axis=2) - img.min(axis=2)
    return chroma, cv2.cvtColor(img, cv2.COLOR_BGR2GRAY)


def find_gutter(img, st):
    H, W = img.shape[:2]
    _, g = channels(img[int(H * st["top"]):int(H * st["bottom"])])
    ink = np.convolve((g < 170).mean(axis=0), np.ones(9) / 9, mode="same")
    lo, hi = int(W * .40), int(W * .60)
    seg = ink[lo:hi]
    good = np.flatnonzero(seg <= seg.min() + 0.004)
    runs = np.split(good, np.flatnonzero(np.diff(good) > 1) + 1)
    best = max(runs, key=len)
    return lo + int(best[len(best) // 2])


def columns(img, st):
    """Right column first (Persian reading order). Boxes are (x0, y0, x1, y1) in pixels."""
    H, W = img.shape[:2]
    gx, cw = find_gutter(img, st), int(W * st["colw"])
    y0, y1 = int(H * st["top"]), int(H * st["bottom"])
    return [(gx, y0, min(W, gx + cw), y1), (max(0, gx - cw), y0, gx, y1)]


def outer_edge(img, box, right):
    """Where the column's ink really ends on the outer side (stops before page ornaments)."""
    W = img.shape[1]
    x0, y0, x1, y1 = box
    _, g = channels(img[y0:y1])
    empty = (g < 170).mean(axis=0) < 0.002
    step, x = (1, x0 + int(W * .36)) if right else (-1, x1 - int(W * .36))
    limit = min(W - 1, x0 + int(W * .44)) if right else max(0, x1 - int(W * .44))
    gap, need = 0, max(6, int(W * .006))
    while x != limit and gap < need:
        gap = gap + 1 if empty[min(max(x, 0), W - 1)] else 0
        x += step
    return int(min(max(x, 0), W))


def chapter_box_bottom(img, style):
    """A chapter opener has a tall 'Preview' box. Both of its side margins are one even light fill."""
    H, W = img.shape[:2]
    chroma, g = channels(img)
    ok = np.ones(H, bool)
    for x0, x1 in ((.14, .19), (.84, .865)):
        gs, cs = g[:, int(W * x0):int(W * x1)], chroma[:, int(W * x0):int(W * x1)]
        if style == "pill":      # flat grey box
            med = np.median(gs, axis=1)
            ok &= (med > 220) & (med < 244) & (np.median(cs, axis=1) < 14)
        else:                    # scanned, faintly textured box
            ok &= (gs < 253).mean(axis=1) > 0.7
    ok = cv2.morphologyEx(ok.astype(np.uint8), cv2.MORPH_CLOSE, np.ones((int(H * .02), 1), np.uint8)).ravel()
    edges = np.diff(np.concatenate(([0], ok.astype(np.int8), [0])))
    for a, b in zip(np.flatnonzero(edges == 1), np.flatnonzero(edges == -1)):
        if H * .15 < a < H * .40 and H * .18 < b - a and b < H * .65:
            return int(b)
    return None


# ---------------------------------------------------------------- detectors (on one column)
def find_separators(mask, style):
    """Dashed lines (pink/blue books) or solid lines with a centre dot (radiology)."""
    col = mask.astype(np.uint8) * 255
    j = cv2.dilate(col, np.ones((5, 1), np.uint8))            # tolerate slightly tilted pages
    j = cv2.morphologyEx(j, cv2.MORPH_CLOSE, np.ones((1, 27), np.uint8))
    j = cv2.morphologyEx(j, cv2.MORPH_OPEN, np.ones((1, 45), np.uint8))
    n, lab, stats, _ = cv2.connectedComponentsWithStats(j)
    out = []
    for i in range(1, n):
        x, y, w, h, _ = stats[i]
        if w < COLW * 0.62 or h > 36:
            continue
        sub = (col[y:y + h, x:x + w] > 0) & (lab[y:y + h, x:x + w] == i)
        on = sub.any(axis=0)
        edges = np.diff(np.concatenate(([0], on.astype(np.int8), [0])))
        lengths = np.flatnonzero(edges == -1) - np.flatnonzero(edges == 1)
        thick = (col[max(0, y - 10):y + h + 10, x:x + w] > 0).sum(axis=0)    # keeps the whole dot
        base = np.median(thick[thick > 0])
        mid = thick[int(w * .35):int(w * .65)]
        # base/std tests reject lines of bold text, which also look "broken" horizontally
        dashed = (len(lengths) >= 14 and 5 <= np.median(lengths) <= 45 and h <= 22
                  and base <= 9 and lengths.std() < 0.6 * np.median(lengths))
        bump = (mid >= max(2 * base, base + 5)).sum()
        dotted_centre = on.mean() > 0.9 and h <= 22 and base <= 10 and 4 <= bump <= 45
        if dashed if style == "pill" else dotted_centre:
            out.append(("sep", y, y + h))
    return out


def find_pill_answers(img, S, V):
    """A solid black oval inside a long coloured pill."""
    dark = ((V < 90) & (S < 200)).astype(np.uint8) * 255
    outlines, _ = cv2.findContours(dark, cv2.RETR_EXTERNAL, cv2.CHAIN_APPROX_SIMPLE)
    cv2.drawContours(dark, outlines, -1, 255, -1)          # fill the white letter inside the oval
    dark = cv2.morphologyEx(dark, cv2.MORPH_OPEN, cv2.getStructuringElement(cv2.MORPH_ELLIPSE, (19, 19)))
    col = cv2.morphologyEx((S > 45).astype(np.uint8) * 255, cv2.MORPH_CLOSE, np.ones((5, 5), np.uint8))
    _, lab, cstats, _ = cv2.connectedComponentsWithStats(col)
    n, _, stats, cent = cv2.connectedComponentsWithStats(dark)
    out = []
    for i in range(1, n):
        x, y, w, h, area = stats[i]
        if not (25 <= w <= 60 and 22 <= h <= 52 and area > 0.6 * w * h):
            continue
        ring = lab[max(0, y - 6):y + h + 6, max(0, x - 6):x + w + 6]
        ids = ring[ring > 0]
        if not ids.size:
            continue
        px, py, pw, ph, _ = cstats[np.bincount(ids).argmax()]
        if pw < COLW * 0.3 or ph > 80:
            continue
        pos = (cent[i][0] - px) / COLW          # د≈.047  ج≈.119  ب≈.191  الف≈.263
        k = int(round((pos - 0.047) / 0.072))
        if 0 <= k <= 3:
            out.append(("ans", py, py + ph, LETTERS[3 - k], (px, py, px + int(COLW * .41), py + ph)))
    return out


def runs(row):
    e = np.diff(np.concatenate(([0], row.astype(np.int8), [0])))
    return list(zip(np.flatnonzero(e == 1), np.flatnonzero(e == -1)))


def four_slots(row_runs):
    """Left edges of the four boxes, inferred from any three in a row. The tinted box may merge
    with the side line, so of all possible alignments the one centred in the column wins."""
    boxes = [(a, b) for a, b in row_runs if 45 <= b - a <= 85]
    for i in range(len(boxes) - 2):
        x = [a for a, _ in boxes[i:i + 3]]
        d1, d2 = x[1] - x[0], x[2] - x[1]
        w = int(np.median([b - a for a, b in boxes[i:i + 3]]))
        pitch = min(d1, d2)
        if not (w <= pitch <= w + 20 and max(d1, d2) - pitch <= 10):
            continue
        pitch = (d1 + d2) / 2
        first = min((x[0] - pitch, x[0]), key=lambda f: abs(f + (3 * pitch + w) / 2 - COLW / 2))
        yield [int(first + n * pitch) for n in range(4)], w


def find_box_answers(img, S, V):
    """[د][ج][ب][الف] squares: find their top and bottom edges; the tinted square is the answer."""
    mask = ((S > 14) | (V < 212)).astype(np.uint8)
    thick = cv2.dilate(mask, np.ones((5, 1), np.uint8))
    thick = cv2.morphologyEx(thick, cv2.MORPH_CLOSE, np.ones((1, 5), np.uint8))
    out, y = [], 4
    while y < img.shape[0] - 60:
        found = None
        for starts, w in four_slots(runs(thick[y])):
            if starts[0] < COLW * .15 or starts[3] + w > COLW * .85:
                continue
            inner = [slice(max(0, x + 8), x + w - 8) for x in starts]
            for h in range(26, 50, 2):
                edges = [sum(thick[r, sl].mean() > .85 for sl in inner) for r in (y, y + h)]
                middle = sum(thick[y + h // 2, sl].mean() > .9 for sl in inner)
                # the solid side lines of the bar run at mid-height; ordinary text never has them
                sides = (slice(max(0, starts[0] - 70), max(1, starts[0] - 25)),
                         slice(starts[3] + w + 25, starts[3] + w + 70))
                lined = all(thick[y + h // 2 - 4:y + h // 2 + 5, sl].any(axis=0).mean() > .85 for sl in sides)
                if lined and min(edges) >= 3 and middle <= 1:
                    found = (starts, w, h, inner)
                    break
            if found:
                break
        if not found:
            y += 2
            continue
        starts, w, h, inner = found
        fill = [np.median(S[y + 8:y + h - 4, sl]) for sl in inner]
        k = int(np.argmax(fill))                 # left → right is  د ج ب الف
        ok = fill[k] > 14 and sorted(fill)[-2] < fill[k] * 0.7
        x0, x1 = max(0, starts[0] - 25), min(COLW, starts[3] + w + 25)
        out.append(("ans", y - 6, y + h + 10, LETTERS[3 - k] if ok else None, (x0, y - 6, x1, y + h + 10)))
        y += h + 30
    return out


def find_banners(S, sat):
    """Section headers / tinted blocks: rows that are mostly coloured."""
    rows = ((S > sat).mean(axis=1) > 0.6).astype(np.uint8)
    rows = cv2.morphologyEx(rows, cv2.MORPH_CLOSE, np.ones((17, 1), np.uint8)).ravel()   # text inside
    edges = np.diff(np.concatenate(([0], rows.astype(np.int8), [0])))
    return [("banner", a, b) for a, b in zip(np.flatnonzero(edges == 1), np.flatnonzero(edges == -1))
            if b - a >= 28]


def detect(img, box, style):
    x0, y0, x1, y1 = box
    crop = img[y0:y1, x0:x1]
    scale = COLW / crop.shape[1]
    crop = cv2.resize(crop, (COLW, int(crop.shape[0] * scale)), interpolation=cv2.INTER_CUBIC)
    S, V = channels(crop)
    finder = find_pill_answers if style == "pill" else find_box_answers
    # radiology lines are dark maroon with little colour in the JPEG, so darkness counts too
    line_mask = S > 45 if style == "pill" else (S > 20) | (V < 190)
    events = find_separators(line_mask, style) + finder(crop, S, V) + find_banners(S, 10 if style == "pill" else 35)
    return crop, sorted(events, key=lambda e: e[1])


def _sample_indices(n, k):
    """k page indices spread evenly over the whole book (front matter alone must not decide)."""
    if n <= k:
        return list(range(n))
    return sorted({int(round(i * (n - 1) / (k - 1))) for i in range(k)})


def score_styles(pages, indices, cancel=None):
    """Detector evidence per style: how many answer bars and separators each style finds."""
    score = {name: dict(answers=0, separators=0) for name in STYLES}
    for i in indices:
        if cancel is not None and cancel.isCancelled():
            raise Cancelled("cancelled")
        img = pages[i]
        for name, st in STYLES.items():
            for box in columns(img, st):
                for e in detect(img, box, name)[1]:
                    if e[0] == "ans":
                        score[name]["answers"] += 1
                    elif e[0] == "sep":
                        score[name]["separators"] += 1
    return score


def choose_style(pages, cancel=None):
    """Pick pill or boxes from detector evidence and say how far that choice can be trusted.

    confidence: "high"  - one style clearly dominates;
                "low"   - weak or ambiguous evidence (both styles found things, or very little);
                "none"  - neither style matched anything; 'pill' is only a default, not a finding.
    """
    n = len(pages)
    idx = _sample_indices(n, STYLE_SAMPLE)
    score = score_styles(pages, idx, cancel)
    ev = {k: v["answers"] + v["separators"] for k, v in score.items()}
    if sum(ev.values()) == 0 and n > len(idx):          # nothing in the sample: look at more pages
        more = [i for i in _sample_indices(n, STYLE_SAMPLE_WIDE) if i not in set(idx)]
        extra = score_styles(pages, more, cancel)
        for k in score:
            for f in score[k]:
                score[k][f] += extra[k][f]
        idx = sorted(set(idx) | set(more))
        ev = {k: v["answers"] + v["separators"] for k, v in score.items()}
    best = max(STYLES, key=lambda k: (ev[k], score[k]["answers"], k == "pill"))
    other = [k for k in STYLES if k != best][0]
    win, lose = ev[best], ev[other]
    if win == 0:
        confidence = "none"
        note = (f"Neither style matched anything on {len(idx)} sampled pages; "
                f"'{best}' is only the default, not a detection.")
    elif win >= 6 and lose * 4 <= win:
        confidence, note = "high", ""
    else:
        confidence = "low"
        note = (f"Weak or ambiguous style evidence (pill {ev['pill']}, boxes {ev['boxes']} "
                f"on {len(idx)} sampled pages).")
    return dict(style=best, confidence=confidence, scores=score, evidence=ev,
                sampled=len(idx), note=note)


def guess_style(pages, cancel=None):
    """Style name only (kept for callers that do not need the confidence)."""
    return choose_style(pages, cancel)["style"]


# ---------------------------------------------------------------- assembly
def ink_amount(crop, a, b):
    if b - a < 6:
        return 0
    _, g = channels(crop[a:b])
    return int((g < 140).sum())


def trim(im):
    _, g = channels(im)
    rows = np.flatnonzero((g < 200).sum(axis=1) > 2)
    if not rows.size:
        return None
    return im[max(0, rows[0] - 8):rows[-1] + 9]


class Book:
    def __init__(self, pages, style, out):
        self.pages, self.style, self.st, self.out = pages, style, STYLES[style], out
        self.questions, self.chapter, self.number = [], 0, 0
        # A book starts inside a question stem. It used to start "idle", which made feed() ignore
        # every event until a chapter-opening Preview box was recognised: a book without one
        # was scanned completely and produced zero questions.
        self.state, self.pieces, self.cur = "stem", [], None
        self.skipped, self.chapters, self.page_chapters, self.ids = [], {}, [], set()
        self.progress, self.cancel = None, None
        self.openers = []                 # page indexes where a chapter opener was recognised
        self.seen_event = False           # becomes True at the first separator / answer bar / opener
        self.page_stats = []              # [page, separators, answer bars, banners, questions created]
        self.counts = dict(sep=0, ans=0, banner=0, blank_pieces=0, stem_overflow=0)
        self.warnings = []

    def reset_question(self):
        self.pieces, self.state = [], "stem"

    def add_piece(self, pi, box, crop, a, b):
        if b - a <= 6:
            return
        img = self.pages[pi]
        k = (box[2] - box[0]) / COLW
        y0, y1 = int(box[1] + a * k), int(box[1] + b * k)
        right = box[0] > img.shape[1] * .3
        edge = outer_edge(img, box, right)
        xbox = (box[0], y0, edge, y1) if right else (edge, y0, box[2], y1)
        if len(self.pieces) >= MAX_STEM_PIECES:      # runaway stem (missed separators): bound memory
            self.pieces.pop(0)
            self.counts["stem_overflow"] += 1
        self.pieces.append((pi, xbox, a, b, img[y0:y1, xbox[0]:xbox[2]].copy()))

    def save(self, name, im, quality=92):
        ok, buf = cv2.imencode(".png", im, [cv2.IMWRITE_WEBP_QUALITY, quality])
        if not ok:
            raise RuntimeError("webp encode failed: " + name)
        (self.out / "images" / name).write_bytes(buf.tobytes())
        return "images/" + name

    def note_skip(self, reason, pi, im):
        if len(self.skipped) >= 300 or im is None or not im.size:
            return
        name = f"skip{len(self.skipped) + 1:03d}.png"
        self.skipped.append(dict(reason=reason, page=self.pages.names[pi], image=self.save(name, im, 80)))

    def save_preview(self, pi, img, opener):
        crop = img[:max(60, min(opener, img.shape[0]))]
        if crop.shape[1] > 900:
            k = 900 / crop.shape[1]
            crop = cv2.resize(crop, (900, int(crop.shape[0] * k)), interpolation=cv2.INTER_AREA)
        self.chapters[str(self.chapter)] = dict(
            preview=self.save(f"ch{self.chapter:02d}_preview.png", crop, 80), page=pi)

    def close_stem(self):
        parts, src, first = [], [], None
        for pi, box, a, b, im in self.pieces:
            t = trim(im)
            H, W = self.pages[pi].shape[:2]
            # drop blanks and slivers of rules (less than one line of text)
            if t is None or len(t) < W * 0.02 or ink_amount(t, 0, len(t)) < 150:
                self.counts["blank_pieces"] += 1
                if t is not None and ink_amount(t, 0, len(t)) >= 60:
                    self.note_skip("piece too small to be a question", pi, im)
                continue
            parts.append(t)
            if first is None:
                first = (pi, box, H, W)
            src.append({"page": self.pages.names[pi], "page_index": pi,
                        "box": [round(box[0] / W, 4), round(box[1] / H, 4),
                                round(box[2] / W, 4), round(box[3] / H, 4)]})
        self.pieces = []
        if not parts:
            return None
        pi, box, H, W = first
        col = 0 if (box[0] + box[2]) / 2 >= W / 2 else 1          # right column is read first
        y = min(999, max(0, int(box[1] * 1000 / H)))
        while f"p{pi:04d}_{col}_{y:04d}" in self.ids and y < 999:
            y += 1
        qid = f"p{pi:04d}_{col}_{y:04d}"
        self.ids.add(qid)
        self.number += 1
        # old-style id, only meaningful inside a numbered chapter (kept so stars survive a re-cut)
        legacy = f"ch{self.chapter:02d}_q{self.number:03d}" if self.chapter >= 1 else None
        width = max(p.shape[1] for p in parts)
        image = np.vstack([cv2.copyMakeBorder(p, 0, 0, 0, width - p.shape[1], cv2.BORDER_CONSTANT,
                                              value=(255, 255, 255)) for p in parts])
        flags = []
        if len(parts) > 1:
            flags.append("spans columns: check for extra or missing content")
        if image.shape[0] < 130:
            flags.append("very short")
        if image.shape[0] > 1100:
            flags.append("very tall")
        q = dict(id=qid, legacy_id=legacy, chapter=self.chapter, number=self.number,
                 image=self.save(qid + ".png", image), answer=None, answer_image=None,
                 flags=flags, source=src, origin="auto")
        self.questions.append(q)
        return q

    def feed(self, pi, box, crop, events, start):
        """Run the state machine over one column."""
        pos = start
        for ev in events:
            kind, a, b = ev[:3]
            if b <= pos:
                continue
            if kind in ("sep", "ans"):
                # Until the first real question marker, pieces accumulated in earlier
                # columns/pages are page furniture. Keep the stem immediately before
                # this marker in the current column, but discard stale earlier pieces.
                if not self.seen_event:
                    self.pieces = []
                self.seen_event = True
            if kind == "banner" and self.state == "stem":
                before = sum(ink_amount(p[4], 0, len(p[4])) for p in self.pieces)
                if before < 400 and (a - pos < 90 or ink_amount(crop, pos, a) < 400):   # header(s)
                    self.pieces, pos = [], b
            elif kind == "sep":
                if self.state == "stem":
                    self.add_piece(pi, box, crop, pos, a - 2)
                    self.cur = self.close_stem()
                    if self.cur:
                        self.state = "answer"
                else:                    # second separator: an answer bar was missed
                    self.add_piece(pi, box, crop, pos, a - 2)
                    self.cur = self.close_stem()
                    if self.cur:
                        self.cur["flags"].append("previous answer bar missed: crop may include explanation")
                pos = b
            elif kind == "ans":
                if self.state == "stem":     # answer bar with no separator before it: never silent
                    self.add_piece(pi, box, crop, pos, a - 2)
                    self.cur = self.close_stem()
                    if self.cur:
                        self.cur["flags"].append("separator missed: crop may include explanation")
                        self.state = "answer"
                if self.state == "answer" and self.cur:
                    _, _, _, letter, (ax0, ay0, ax1, ay1) = ev
                    bar = crop[max(0, ay0):ay1, max(0, ax0):min(COLW, ax1)]
                    self.cur["answer"] = letter
                    self.cur["answer_image"] = self.save(self.cur["id"] + "_a.png", bar)
                self.reset_question()
                self.cur, pos = None, b + 10
        if self.state == "stem":
            self.add_piece(pi, box, crop, pos, crop.shape[0])

    def run(self):
        total = len(self.pages)
        for pi in range(total):
            if self.cancel is not None and self.cancel.isCancelled():
                raise Cancelled("cancelled")
            if not self.seen_event:
                self.pieces = []     # only page furniture so far (cover, contents): forget it, bounds memory
            img = self.pages[pi]
            H = img.shape[0]
            opener = chapter_box_bottom(img, self.style)
            if opener:
                self.chapter += 1
                self.number, self.cur = 0, None
                self.reset_question()
                self.save_preview(pi, img, opener)
                self.openers.append(pi)
                self.seen_event = True
            self.page_chapters.append(self.chapter)
            made, seen = len(self.questions), dict(sep=0, ans=0, banner=0)
            for box in columns(img, self.st):
                crop, events = detect(img, box, self.style)
                for ev in events:
                    seen[ev[0]] += 1
                start = 0
                if opener:
                    start = int(max(0, opener + H * self.st["gap"] - box[1]) * COLW / (box[2] - box[0]))
                self.feed(pi, box, crop, events, min(start, crop.shape[0]))
            for k, v in seen.items():
                self.counts[k] += v
            self.page_stats.append([pi, seen["sep"], seen["ans"], seen["banner"], len(self.questions) - made])
            if self.progress is not None:
                try:
                    self.progress.onProgress(pi + 1, total, len(self.questions))
                except Exception as e:      # never stop the scan for the UI, but never hide it either
                    n = self.counts["progress_errors"] = self.counts.get("progress_errors", 0) + 1
                    if n == 1:
                        self.warnings.append(f"progress callback failed: {type(e).__name__}: {e}")
        self.finish_chapters()
        for q in self.questions:
            if not q["answer"]:
                q["flags"].insert(0, "NO ANSWER")

    def finish_chapters(self):
        """Make page and question chapter numbers agree (the app takes a question's chapter from its page).

        With at least one recognised opener, content before the first one is chapter 0 ("Before
        chapter 1"), exactly as the pages say. With none, the whole book is one chapter, number 1."""
        if self.openers:
            return
        for q in self.questions:
            q["chapter"] = 1
            q["legacy_id"] = f"ch01_q{q['number']:03d}"
        self.page_chapters = [1] * len(self.page_chapters)


def write_review(out, name, questions):
    cards = []
    for q in questions:
        bar = f'<img class="bar" src="{q["answer_image"]}">' if q["answer_image"] else ""
        cards.append(f'<div class="q {"bad" if q["flags"] else ""}"><h3>{q["id"]} — answer: '
                     f'{q["answer"] or "?"}</h3><p>{"; ".join(q["flags"])}</p>'
                     f'<img loading="lazy" src="{q["image"]}"><br>{bar}</div>')
    (out / "review.html").write_text(
        '<!doctype html><meta charset="utf-8"><style>body{font-family:sans-serif;background:#eee}'
        '.q{background:#fff;color:#000;max-width:720px;margin:14px auto;padding:10px;border:3px solid #ddd}'
        '.bad{border-color:orange}img{max-width:100%}.bar{width:300px}p{color:#b50}</style>'
        f'<h2>{html.escape(name)}</h2><label><input type="checkbox" onchange="document.querySelectorAll'
        "('.q:not(.bad)').forEach(e=>e.hidden=this.checked)\"> only flagged</label>" + "".join(cards),
        encoding="utf-8")


def build_diagnostics(pages, book, info):
    """Compact, bounded summary of what the detectors saw. per_page is [page, seps, bars, banners, questions]."""
    qs = book.questions
    reasons = {}
    for k in book.skipped:
        reasons[k["reason"]] = reasons.get(k["reason"], 0) + 1
    warnings = list(book.warnings)
    if info["confidence"] in ("none", "low") and info["note"]:
        warnings.append(info["note"])
    if not book.openers:
        warnings.append("No chapter opener (Preview box) was recognised: all questions are in chapter 1.")
    else:
        pre = sum(q["chapter"] == 0 for q in qs)
        if pre:
            warnings.append(f"{pre} question(s) were found before the first chapter opener "
                            "(shown as 'Before chapter 1').")
        for ch, c in sorted(book.chapters.items(), key=lambda kv: int(kv[0])):
            if not any(q["chapter"] == int(ch) for q in qs):
                warnings.append(f"Chapter {ch} (opener on page {c['page'] + 1}) produced no questions.")
    if qs:
        noans = sum(not q["answer"] for q in qs)
        if noans * 10 > len(qs) * 3:
            warnings.append(f"{noans} of {len(qs)} questions have no detected answer.")
    if book.counts["stem_overflow"]:
        warnings.append(f"{book.counts['stem_overflow']} stem piece(s) were dropped: separators were probably missed.")
    return dict(
        pages=len(pages), style=book.style, style_confidence=info["confidence"],
        style_scores=info.get("scores"), style_sampled_pages=info["sampled"],
        chapter_openers=len(book.openers), opener_pages=[p + 1 for p in book.openers][:200],
        separators=book.counts["sep"], answer_bars=book.counts["ans"], banners=book.counts["banner"],
        questions=len(qs), questions_without_answer=sum(not q["answer"] for q in qs),
        flagged=sum(bool(q["flags"]) for q in qs),
        skipped_pieces=len(book.skipped) + book.counts["blank_pieces"],
        skipped_saved=len(book.skipped), skip_reasons=reasons,
        blank_pieces=book.counts["blank_pieces"], stem_overflow=book.counts["stem_overflow"],
        warnings=warnings[:20], status="ok" if qs else "no_questions")


def format_report(name, diag, per_page, limit=1800):
    """Human-readable diagnostics. Bounded: safe to show in the app and to keep in a log."""
    sc = diag.get("style_scores")
    conf = diag["style_confidence"]
    if sc:
        scores = ", ".join(f"{k} {v['answers']} bars/{v['separators']} lines" for k, v in sc.items())
        style = f"{diag['style']} (confidence: {conf}; {scores}; {diag['style_sampled_pages']} pages sampled)"
    else:
        style = f"{diag['style']} (set by caller)"
    lines = []
    if diag["questions"] == 0:
        lines.append(f"NO QUESTIONS DETECTED in \"{name}\".")
    lines += [
        f"Pages: {diag['pages']}   Style: {style}",
        f"Chapter openers: {diag['chapter_openers']}   Separators: {diag['separators']}   "
        f"Answer bars: {diag['answer_bars']}   Banners: {diag['banners']}",
        f"Questions: {diag['questions']} ({diag['questions_without_answer']} without answer, "
        f"{diag['flagged']} flagged)   Skipped pieces: {diag['skipped_pieces']}",
    ]
    if diag["questions"] == 0:
        if diag["separators"] == 0 and diag["answer_bars"] == 0:
            lines.append("Why: no separator line and no answer bar matched on any page, so this layout is "
                         "probably not supported, or the scan is rotated, cropped or too low in resolution.")
        else:
            lines.append("Why: separators / answer bars were seen, but no question image could be built "
                         "from the text between them.")
        if conf in ("none", "low"):
            lines.append("The layout style could not be confirmed, so the wrong detector may have been used.")
        lines.append("Next: cut questions by hand in the page viewer, or check the scan and try Re-cut.")
    busy = [r for r in per_page if r[1] or r[2] or r[4]]
    if busy:
        lines.append("Page: lines/bars/questions  " + "  ".join(
            f"{r[0] + 1}:{r[1]}/{r[2]}/{r[4]}" for r in busy[:12]) + (" …" if len(busy) > 12 else ""))
    elif diag["pages"]:
        lines.append("No page had any separator or answer bar.")
    lines += ["! " + w for w in diag["warnings"][:6]]
    text = "\n".join(lines)
    return text if len(text) <= limit else text[:limit - 1] + "…"


def write_diagnostics(out, name, diag, per_page):
    (out / "diagnostics.json").write_text(
        json.dumps(dict(diag, per_page=per_page), ensure_ascii=False, separators=(",", ":")), encoding="utf-8")
    lines = [format_report(name, diag, per_page, limit=20000), "", "page, separators, answer bars, banners, questions"]
    lines += [", ".join(str(v) for v in [r[0] + 1] + r[1:]) for r in per_page[:2000]]
    (out / "diagnostics.txt").write_text("\n".join(lines), encoding="utf-8")


def run_book(input_path, library_dir, name, provider=None, progress=None, cancel=None, style="auto"):
    """Cut a whole book. Writes library_dir/name/book.json (format 2) + images/ + diagnostics.*

    Returns JSON text. "ok" is false (status "no_questions") when the scan produced no question: that is
    a failed import, never a success. In that case an existing book.json and its images are left alone,
    and a new empty book.json is written only when the folder had none (so the pages stay usable for
    manual cutting). Raises for unreadable input and for cancel (Cancelled)."""
    safe = re.sub(r"[\\/\x00]+", "_", str(name)).strip() or "book"
    out = Path(library_dir) / safe
    (out / "images").mkdir(parents=True, exist_ok=True)
    pages = Pages(input_path, provider=provider)
    if not len(pages):
        raise RuntimeError("No pages found.")
    if style in STYLES:
        info = dict(style=style, confidence="forced", scores=None, evidence=None, sampled=0, note="")
    else:
        info = choose_style(pages, cancel)
        style = info["style"]
    book = Book(pages, style, out)
    book.progress, book.cancel = progress, cancel
    book.run()
    diag = build_diagnostics(pages, book, info)
    data = dict(format=2, book=str(name), style=style,
                pages=[dict(name=pages.names[i], chapter=book.page_chapters[i]) for i in range(len(pages))],
                chapters=book.chapters, questions=book.questions, skipped=book.skipped, diagnostics=diag)
    write_diagnostics(out, str(name), diag, book.page_stats)
    report = format_report(str(name), diag, book.page_stats)
    target = out / "book.json"
    if book.questions or not target.exists():
        tmp = out / "book.json.tmp"
        tmp.write_text(json.dumps(data, ensure_ascii=False, indent=1), encoding="utf-8")
        os.replace(str(tmp), str(target))
    if book.questions:
        # drop stale automatic images of an earlier cut; manual ones (m....png) are never touched
        keep = {Path(p).name for q in book.questions for p in (q["image"], q["answer_image"]) if p}
        keep |= {Path(c["preview"]).name for c in book.chapters.values()}
        keep |= {Path(k["image"]).name for k in book.skipped}
        try:
            for f in (out / "images").iterdir():
                if f.name not in keep and not f.name.startswith("m"):
                    f.unlink()
        except Exception as e:
            diag["warnings"].append(f"could not remove stale images: {type(e).__name__}: {e}")
    return json.dumps(dict(
        ok=bool(book.questions), status=diag["status"], questions=len(book.questions),
        chapters=len(book.chapters), flagged=diag["flagged"], style=style,
        style_confidence=info["confidence"], openers=len(book.openers), separators=diag["separators"],
        answer_bars=diag["answer_bars"], skipped=diag["skipped_pieces"], warnings=diag["warnings"][:10],
        report=report), ensure_ascii=False)


def _unit_box(box):
    x0, y0, x1, y1 = [min(1.0, max(0.0, float(v))) for v in box]
    return min(x0, x1), min(y0, y1), max(x0, x1), max(y0, y1)


def detect_letter(img, style, apx):
    """Answer letter inside a user-drawn answer box (pixels): look at the whole bar in its column."""
    st = STYLES[style]
    H = img.shape[0]
    cx = (apx[0] + apx[2]) / 2
    cols = columns(img, st)
    bx0, _, bx1, _ = min(cols, key=lambda c: 0 if c[0] <= cx <= c[2] else min(abs(cx - c[0]), abs(cx - c[2])))
    pad = max(int(H * 0.02), 50)
    y0, y1 = max(0, apx[1] - pad), min(H, apx[3] + pad)
    crop = img[y0:y1, bx0:bx1]
    if crop.shape[0] < 20 or crop.shape[1] < 20:
        return None
    k = COLW / crop.shape[1]
    crop = cv2.resize(crop, (COLW, int(crop.shape[0] * k)), interpolation=cv2.INTER_CUBIC)
    S, V = channels(crop)
    found = (find_pill_answers if style == "pill" else find_box_answers)(crop, S, V)
    if not found:
        return None
    mid = ((apx[1] + apx[3]) / 2 - y0) * k
    best = min(found, key=lambda e: abs((e[1] + e[2]) / 2 - mid))
    return best[3]


def cut_manual(input_path, book_dir, page_index, box, answer_box, provider=None):
    """Cut one user-drawn question. box / answer_box are [x0,y0,x1,y1] page fractions. Returns JSON text."""
    book_dir = Path(book_dir)
    (book_dir / "images").mkdir(parents=True, exist_ok=True)
    page_index = int(page_index)
    pages = Pages(input_path, provider=provider)
    if not 0 <= page_index < len(pages):
        raise IndexError(f"page {page_index} out of range")
    img = pages[page_index]
    H, W = img.shape[:2]
    x0, y0, x1, y1 = _unit_box(box)
    px = (int(x0 * W), int(y0 * H), int(round(x1 * W)), int(round(y1 * H)))
    if px[2] - px[0] < 8 or px[3] - px[1] < 8:
        raise ValueError("box too small")
    col = 0 if (x0 + x1) / 2 >= 0.5 else 1
    y = min(999, max(0, int(math.floor(y0 * 1000))))
    qid = f"m{page_index:04d}_{col}_{y:04d}"

    def save(name, im):
        ok, buf = cv2.imencode(".png", im, [cv2.IMWRITE_WEBP_QUALITY, 92])
        if not ok:
            raise RuntimeError("webp encode failed")
        (book_dir / "images" / name).write_bytes(buf.tobytes())
        return "images/" + name

    image = save(qid + ".png", img[px[1]:px[3], px[0]:px[2]])
    letter, answer_image = None, None
    if answer_box is not None:
        ax0, ay0, ax1, ay1 = _unit_box(answer_box)
        apx = (int(ax0 * W), int(ay0 * H), int(round(ax1 * W)), int(round(ay1 * H)))
        if apx[2] - apx[0] >= 8 and apx[3] - apx[1] >= 8:
            answer_image = save(qid + "_a.png", img[apx[1]:apx[3], apx[0]:apx[2]])
            style = "pill"
            try:
                style = json.loads((book_dir / "book.json").read_text(encoding="utf-8")).get("style") or "pill"
            except Exception:
                pass
            if style not in STYLES:
                style = "pill"
            try:
                letter = detect_letter(img, style, apx)
            except Exception:
                letter = None
    return json.dumps(dict(id=qid, image=image, answer=letter, answer_image=answer_image), ensure_ascii=False)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("input")
    ap.add_argument("library")
    ap.add_argument("--name", help="book name (default: input name)")
    ap.add_argument("--style", choices=["auto", *STYLES], default="auto")
    args = ap.parse_args()

    name = args.name or Path(args.input).stem
    res = json.loads(run_book(args.input, args.library, name, style=args.style))
    out = Path(args.library) / re.sub(r"[\\/\x00]+", "_", name)
    print(res["report"])
    if not res["ok"]:
        sys.exit(f"FAILED: no questions were detected. Diagnostics: {out / 'diagnostics.txt'}")
    data = json.loads((out / "book.json").read_text(encoding="utf-8"))
    write_review(out, name, data["questions"])
    print("Compare these counts with the number on each chapter's Preview page:")
    for ch in sorted({q["chapter"] for q in data["questions"]}):
        qs = [q for q in data["questions"] if q["chapter"] == ch]
        print(f"  chapter {ch}: {len(qs)} questions, {sum(not q['answer'] for q in qs)} without answer")
    print(f"Open {out / 'review.html'}")


if __name__ == "__main__":
    main()
