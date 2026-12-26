#!/usr/bin/env python3
"""Step 1: cut QB-series books into question images + answers. Offline, no AI, no OCR.

Usage:  python extract.py <folder_of_page_images | book.pdf> <library_dir> --name "Dermatology"
Needs:  pip install opencv-python numpy        (plus pymupdf for PDF input)

Logic: pages are read right column, then left column. In every chapter:
  question = from the previous answer bar (or chapter start) to the next separator line
  answer   = the first answer bar after that separator
"""
import argparse, html, json, re, sys
from pathlib import Path
import cv2
import numpy as np

LETTERS = ["الف", "ب", "ج", "د"]
COLW = 700                      # every column is rescaled to this width for detection
STYLES = {                      # body top/bottom, column width (fractions of the page), chapter gap
    "pill":  dict(top=0.093, bottom=0.927, colw=0.385, gap=0.025),   # round الف ب ج د bar
    "boxes": dict(top=0.075, bottom=0.945, colw=0.410, gap=0.055),   # square boxes (radiology)
}


# ---------------------------------------------------------------- input
def natural(p):
    return [int(t) if t.isdigit() else t for t in re.split(r"(\d+)", p.name)]


class Pages:
    def __init__(self, src, dpi=200):
        self.src, self.dpi, self.cache = Path(src), dpi, {}
        if self.src.suffix.lower() == ".pdf":
            import fitz
            self.doc = fitz.open(self.src)
            self.names = [f"p{i+1:04d}" for i in range(len(self.doc))]
        else:
            self.doc = None
            self.files = sorted((p for p in self.src.iterdir()
                                 if p.suffix.lower() in (".png", ".jpg", ".jpeg", ".webp")), key=natural)
            self.names = [p.name for p in self.files]

    def __len__(self):
        return len(self.names)

    def __getitem__(self, i):
        if i not in self.cache:
            if len(self.cache) > 6:
                self.cache.pop(next(iter(self.cache)))
            if self.doc is not None:
                pix = self.doc[i].get_pixmap(dpi=self.dpi, alpha=False)
                a = np.frombuffer(pix.samples, np.uint8).reshape(pix.height, pix.width, 3)
                self.cache[i] = cv2.cvtColor(a, cv2.COLOR_RGB2BGR)
            else:   # imdecode handles Persian file names on Windows
                self.cache[i] = cv2.imdecode(np.fromfile(self.files[i], np.uint8), cv2.IMREAD_COLOR)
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


def guess_style(pages):
    score = {"pill": 0, "boxes": 0}
    for i in range(0, min(len(pages), 16)):
        for name, st in STYLES.items():
            for box in columns(pages[i], st):
                score[name] += sum(e[0] == "ans" for e in detect(pages[i], box, name)[1])
    return max(score, key=score.get)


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
        self.state, self.pieces, self.cur = "idle", [], None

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
        self.pieces.append((pi, xbox, a, b, img[y0:y1, xbox[0]:xbox[2]].copy()))

    def save(self, name, im):
        ok, buf = cv2.imencode(".webp", im, [cv2.IMWRITE_WEBP_QUALITY, 92])
        buf.tofile(str(self.out / "images" / name))
        return "images/" + name

    def close_stem(self):
        parts, src = [], []
        for pi, box, a, b, im in self.pieces:
            t = trim(im)
            # drop blanks and slivers of rules (less than one line of text)
            if t is None or len(t) < self.pages[pi].shape[1] * 0.02 or ink_amount(t, 0, len(t)) < 150:
                continue
            parts.append(t)
            H, W = self.pages[pi].shape[:2]
            src.append({"page": self.pages.names[pi],
                        "box": [round(box[0] / W, 4), round(box[1] / H, 4),
                                round(box[2] / W, 4), round(box[3] / H, 4)]})
        self.pieces = []
        if not parts:
            return None
        self.number += 1
        qid = f"ch{max(self.chapter, 1):02d}_q{self.number:03d}"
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
        q = dict(id=qid, chapter=max(self.chapter, 1), number=self.number,
                 image=self.save(qid + ".webp", image), answer=None, answer_image=None,
                 flags=flags, source=src)
        self.questions.append(q)
        return q

    def feed(self, pi, box, crop, events, start):
        """Run the state machine over one column."""
        pos = start
        for ev in events:
            kind, a, b = ev[:3]
            if b <= pos or self.state == "idle":
                continue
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
                    self.cur["answer_image"] = self.save(self.cur["id"] + "_a.webp", bar)
                self.reset_question()
                self.cur, pos = None, b + 10
        if self.state == "stem":
            self.add_piece(pi, box, crop, pos, crop.shape[0])

    def run(self):
        for pi in range(len(self.pages)):
            img = self.pages[pi]
            H = img.shape[0]
            opener = chapter_box_bottom(img, self.style)
            if opener:
                self.chapter += 1
                self.number, self.cur = 0, None
                self.reset_question()
            for box in columns(img, self.st):
                crop, events = detect(img, box, self.style)
                start = 0
                if opener:
                    start = int(max(0, opener + H * self.st["gap"] - box[1]) * COLW / (box[2] - box[0]))
                self.feed(pi, box, crop, events, min(start, crop.shape[0]))
            print(f"\rpage {pi+1}/{len(self.pages)}  questions: {len(self.questions)}", end="", flush=True)
        print()
        for q in self.questions:
            if not q["answer"]:
                q["flags"].insert(0, "NO ANSWER")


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


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("input")
    ap.add_argument("library")
    ap.add_argument("--name", help="book name (default: input name)")
    ap.add_argument("--style", choices=["auto", *STYLES], default="auto")
    args = ap.parse_args()

    pages = Pages(args.input)
    if not len(pages):
        sys.exit("No pages found.")
    name = args.name or Path(args.input).stem
    out = Path(args.library) / re.sub(r'[\\/:*?"<>|]+', "_", name)
    (out / "images").mkdir(parents=True, exist_ok=True)
    style = guess_style(pages) if args.style == "auto" else args.style
    print(f"{name}: {len(pages)} pages, style = {style}")

    book = Book(pages, style, out)
    book.run()
    (out / "book.json").write_text(json.dumps(
        dict(format=1, book=name, style=style, questions=book.questions),
        ensure_ascii=False, indent=1), encoding="utf-8")
    write_review(out, name, book.questions)

    print("\nCompare these counts with the number on each chapter's Preview page:")
    for ch in sorted({q["chapter"] for q in book.questions}):
        qs = [q for q in book.questions if q["chapter"] == ch]
        print(f"  chapter {ch}: {len(qs)} questions, {sum(not q['answer'] for q in qs)} without answer")
    print(f"Flagged: {sum(bool(q['flags']) for q in book.questions)}.  Open {out / 'review.html'}")


if __name__ == "__main__":
    main()
