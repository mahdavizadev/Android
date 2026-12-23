#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
extract_mcq.py - extract numbered MCQs + short answers (الف/ب/ج/د) from a
Markdown book (OCR style), split per chapter, with self-checks.

Usage:  python extract_mcq.py 01-Pulmonology.md -o out_dir [--book-total N] [--prefix PULM]

Outputs (out_dir):
  questions.csv / answers.csv        all chapters, linked by `qid`
  chapters/chNN_questions.csv, chapters/chNN_answers.csv
  questions_answers.json             {"questions":[...], "answers":[...]}
  anki_import.txt                    Anki "Import File" (GUID = qid, tags = chapter)
  validation_report.txt              checkers (expected vs found per chapter / book)
  needs_review.csv                   questions with any problem
"""
import re, csv, json, sys, argparse, html
from pathlib import Path

DIG = str.maketrans("۰۱۲۳۴۵۶۷۸۹٠١٢٣٤٥٦٧٨٩", "01234567890123456789")
LET = ["الف", "ب", "ج", "د"]
L_ = r"(?:الف|ب|ج|د)"
KEY = "بورد|پرانترنی|پرانتزی|ارتقاء|ارتقا|دستیاری|امتحان|پره|دانشگاه|قطب"

def norm(s):
    s = s.replace("ي", "ی").replace("ك", "ک").replace("\u200f", "").replace("\u200e", "")
    return s

def num(s):
    return int(s.translate(DIG))

def clean_line(raw):
    s = re.sub(r"!\[[^\]]*\]\([^)]*\)", " ", raw)          # images
    s = re.sub(r"<[^>]+>", "", s)                           # html
    s = re.sub(r"^\s*(?:#{1,6}\s*)", "", s)                 # md heading
    s = s.replace("**", "").replace("__", "")
    s = re.sub(r"(?<![\w])\*(?=\S)|(?<=\S)\*(?![\w])", "", s)
    s = s.replace("&nbsp;", " ").replace("■", " ").replace("▣", " ").replace("☞", " ")
    s = norm(s)
    return re.sub(r"[ \t]+", " ", s).strip()

NOISE = [
    r"^[0-9۰-۹٠-٩]{1,3}$", r"www\.", r"^Preview$", r"^●.*●$", r"^●?\s*فصل\s*[0-9۰-۹٠-٩]+\s*●?$",
    r"^یادداشت$", r"^---+$", r"^\$\$$",
]
def is_noise(c):
    if not c:
        return True
    if any(re.search(p, c) for p in NOISE):
        return True
    if len(c) < 45 and re.search(r"انتشار|انتش|فرهنگی|فرهنگى|کامران|اراتی|راتى", c):
        return True
    return False

START = re.compile(r"^\(?([0-9۰-۹٠-٩]{1,3})\s*[-–—ـ]+\s*(\S.*)$")
FW = re.compile(r"(?:(?<=^)|(?<=[\s*\]:]))(الف|ب|ج|د)\s*\)|"
    r"^(الف|ب|ج|د)[ \t]+(?!(?:الف|ب|ج|د)(?:\s|$))(?=\S)", re.M)
RV = re.compile(r"\((الف|ب|ج|د)(?:\)|(?=\s|$))")
MARK = re.compile(r"<mark[^>]*>\s*(الف|ب|ج|د)\s*</mark>")
IMGMARK = [re.compile(r"with\s+(?:the\s+)?(الف|ب|ج|د)\s+(?:tile\s+)?(?:highlighted|selected|shaded)"),
           re.compile(r"Arabic letter\s+(الف|ب|ج|د)(?![\w،,])"),
           re.compile(r"answer button\s+(الف|ب|ج|د)")]
BOLDLINE = re.compile(r"^[\s\[\]|—\-،,*]*(?:(?:\*\*)?(?:الف|ب|ج|د)(?:\*\*)?[\s\[\]|—\-،,*]*){4}$")
SRC = re.compile(r"\(([^()]*(?:%s)[^()]*)\)" % KEY)

def _html_cell_text(fragment):
    fragment = re.sub(r"(?i)<br\s*/?>", " ", fragment)
    fragment = re.sub(r"<[^>]+>", "", fragment)
    return re.sub(r"\s+", " ", html.unescape(fragment)).strip()


SOURCE_LINE_MAP = []

def normalize_html_tables(lines):
    """Expand every HTML table row without losing rows or original source locations."""
    global SOURCE_LINE_MAP
    text = "\n".join(lines)
    table_re = re.compile(r"<table\b[^>]*>.*?</table>", re.I | re.S)
    matches = list(table_re.finditer(text))
    if not matches:
        SOURCE_LINE_MAP = list(range(1, len(lines) + 1))
        return lines

    output = []
    source_map = []

    def append_original(segment, start_line):
        parts = segment.split("\n")
        if not output:
            output.append(parts[0])
            source_map.append(start_line + 1)
        else:
            output[-1] += parts[0]
        for offset, part in enumerate(parts[1:], 1):
            output.append(part)
            source_map.append(start_line + offset + 1)

    cursor = 0
    for match in matches:
        prefix = text[cursor:match.start()]
        append_original(prefix, text.count("\n", 0, cursor))
        table = match.group(0)
        rows = []
        row_lines = []
        for row_match in re.finditer(r"<tr\b[^>]*>(.*?)</tr\s*>", table, re.I | re.S):
            cells = re.findall(r"<(?:th|td)\b[^>]*>(.*?)</(?:th|td)\s*>", row_match.group(1), re.I | re.S)
            if cells:
                rows.append("| " + " | ".join(_html_cell_text(cell) for cell in cells) + " |")
                row_lines.append(text.count("\n", 0, match.start() + row_match.start()) + 1)

        if rows:
            # A table is block content. Keep any preceding text on its own line.
            if not output:
                output.append(rows[0])
                source_map.append(row_lines[0])
            elif output[-1] == "":
                output[-1] = rows[0]
                source_map[-1] = row_lines[0]
            else:
                output.append(rows[0])
                source_map.append(row_lines[0])
            for row, source_line in zip(rows[1:], row_lines[1:]):
                output.append(row)
                source_map.append(source_line)

        # Force following source text onto a fresh line instead of appending it to the last cell.
        end_line = text.count("\n", 0, match.end()) + 1
        output.append("")
        source_map.append(end_line)
        cursor = match.end()

    append_original(text[cursor:], text.count("\n", 0, cursor))
    if len(source_map) != len(output):
        raise RuntimeError("Markdown source-line map is inconsistent")
    SOURCE_LINE_MAP = source_map
    return output

def preprocess(path):
    raw = Path(path).read_text(encoding="utf-8-sig").splitlines()
    out, incode = [], False
    for r in raw:
        if r.strip().startswith("```"):
            incode = not incode
            out.append("")  # preserve original Markdown line numbers
            continue
        if incode:
            out.append("")
            continue
        out.append(r)
    return normalize_html_tables(out)

def find_chapters(lines):
    """chapter = a table whose header has 'تعداد سئوالات' (count column located by header)."""
    chs = []
    i = 0
    while i < len(lines):
        t = lines[i].strip()
        if t.startswith("|") and re.search(r"تعداد\s*س[ئؤو]", t):
            hdr = [c.strip() for c in t.strip("|").split("|")]
            ci = next((k for k, c in enumerate(hdr) if re.search(r"تعداد\s*س[ئؤو]", c)), len(hdr) - 1)
            j = i + 1
            topics, declared = [], None
            while j < len(lines) and lines[j].strip().startswith("|"):
                cells = [c.strip() for c in lines[j].strip().strip("|").split("|")]
                summary_row = bool(cells and re.search(r"^تعداد\s*س[ئؤو]و?الات\s*[:：]", cells[0]))
                if summary_row:
                    mb = re.search(r"تعداد\s*س[ئؤو]و?الات\s*[:：]?\s*([0-9۰-۹٠-٩]+)", cells[0])
                    if mb: declared = num(mb.group(1))
                if len(cells) > ci and re.fullmatch(r"[0-9۰-۹٠-٩]+", cells[ci] or "x") and not summary_row:
                    topics.append((clean_line(cells[0]), num(cells[ci])))
                for c in cells[ci + 1:]:
                    mb = re.search(r"تعداد\s*س[ئؤو]و?الات\s*[:：]?\s*([0-9۰-۹٠-٩]+)", c)
                    if mb: declared = num(mb.group(1))
                j += 1
            for k in range(max(0, i - 8), i):          # e.g. "تعداد سئوالات ۸" above table
                mb = re.match(r"^\s*(?:تعداد\s*س[ئؤو]و?الات\s*([0-9۰-۹٠-٩]+)|([0-9۰-۹٠-٩]+)\s*تعداد\s*س[ئؤو]و?الات)\s*$", lines[k])
                if mb: declared = num(mb.group(1) or mb.group(2))
            title = ""
            for k in range(i - 1, max(-1, i - 15), -1):
                m = re.match(r"^#\s+(.*)$", lines[k].strip())
                if m:
                    c = clean_line(m.group(1))
                    if c and not re.match(r"^فصل", c):
                        title = c
                        break
            tsum = sum(n for _, n in topics) if topics else None
            chs.append(dict(start=i, end=j, title=title, topics=topics, table_sum=tsum, declared=declared,
                            expected=declared if declared is not None else tsum))
            i = j
        else:
            i += 1
    # Appendix sections can be legitimate numbered MCQ collections without a topic table.
    for ai, line in enumerate(lines):
        if not re.match(r"^\s*#{1,6}\s*ضمیمه\s*$", line.strip()):
            continue
        expected = None
        content_start = ai + 1
        for k in range(ai + 1, min(len(lines), ai + 12)):
            count_match = re.search(r"تعداد\s*س[ئؤو].*?([0-9۰-۹٠-٩]{1,4})", lines[k])
            if count_match:
                expected = num(count_match.group(1))
                content_start = k + 1
                for heading_idx in range(k + 1, min(len(lines), k + 30)):
                    if re.match(r"^\s*#{2,6}\s+", lines[heading_idx]):
                        content_start = heading_idx + 1
                        break
                break
            if re.search(r"تعداد\s*س[ئؤو]", lines[k]):
                for candidate_idx in range(k + 1, min(len(lines), k + 10)):
                    candidate = lines[candidate_idx]
                    m = re.fullmatch(r"\s*([0-9۰-۹٠-٩]{1,4})\s*", candidate)
                    if m:
                        expected = num(m.group(1))
                        content_start = candidate_idx + 1
                        for heading_idx in range(candidate_idx + 1, min(len(lines), candidate_idx + 30)):
                            if re.match(r"^\s*#{2,6}\s+", lines[heading_idx]):
                                content_start = heading_idx + 1
                                break
                        break
                break
        if not any(c["start"] == ai for c in chs):
            chs.append(dict(start=ai, end=content_start, title="ضمیمه", topics=[],
                            table_sum=None, declared=expected, expected=expected))
    chs.sort(key=lambda c: c["start"])
    return chs

MARKER = re.compile(r"(?:(?<=^)|(?<=[\s*\]:]))الف\s*\)|\(الف|^الف[ \t]+(?!(?:الف|ب|ج|د)(?:\s|$))(?=\S)", re.M)

def looks_like_question(items, pos, first_rest, n=0, sequential=False):
    """items: list of (raw, clean). stem + choice-marker test for a numbered line."""
    win = [first_rest] + [c for _, c in items[pos + 1: pos + 70]]
    for k in range(1, len(win)):
        if re.match(r"^follow\s*up\b", win[k].strip(), re.I):
            win = win[:k]
            break
        mm = START.match(win[k].strip())
        if mm and num(mm.group(1)) in (n, n + 1):          # next question (or a duplicate) begins here
            own = "\n".join(win[:k])
            if not ("؟" in own or "?" in own or SRC.search(own)):
                return False
            return bool(MARKER.search(own)) or len(own) > 25   # options may be an image
    txt = "\n".join(win)
    m = MARKER.search(txt)
    if not m:
        return False
    stem = txt[:m.start()]
    if "؟" in stem or "?" in stem or SRC.search(stem):
        return True
    return sequential and len(stem.strip()) >= 80 and not stem.strip().endswith(":")

def split_blocks(lines, chs):
    book = []
    bounds = [c["start"] for c in chs] + [len(lines)]
    for ci, ch in enumerate(chs):
        lo, hi = ch["end"], bounds[ci + 1]
        for k in range(lo, hi):                       # appendix / index ends the last chapter
            if re.match(r"^#+\s*ضمیمه", lines[k].strip()):
                hi = k
                break
        items = []                                     # (orig_idx, raw, clean)
        for k in range(lo, hi):
            r = lines[k]
            if r.strip().startswith("|"):
                continue
            c = clean_line(r)
            if is_noise(c):
                continue
            items.append((k, r, c))
        view = [(r, c) for _, r, c in items]
        seen, starts, last_n = set(), [], 0
        total = ch["expected"]
        for p, (k, r, c) in enumerate(items):
            m = START.match(c)
            if not m:
                continue
            n = num(m.group(1))
            if n < 1:
                continue
            renum = False
            if n in seen:                                  # OCR repair: '۱۱' that should be '۱۱۰'
                n2 = last_n + 1
                if n2 in seen or (total and n2 > total + 3) or not (str(n2).startswith(str(n)) and len(str(n)) == len(str(n2)) - 1 and n2 >= 100):
                    continue
                if not looks_like_question(view, p, m.group(2), n2, False):
                    continue
                n, renum = n2, True
            else:
                if total and n > total + 3:
                    continue
                if seen and n > max(seen) + 4:
                    continue
                if not looks_like_question(view, p, m.group(2), n, n == last_n + 1):
                    continue
            seen.add(n)
            last_n = n
            starts.append((p, n, m.group(2), renum))
        blocks = []
        for k, (p, n, rest, renum) in enumerate(starts):
            q = starts[k + 1][0] if k + 1 < len(starts) else len(items)
            o_lo = items[p][0]
            o_hi = items[q][0] if q < len(items) else hi
            blocks.append(dict(n=n, renum=renum, first=rest, lines=[rest] + [c for _, _, c in items[p + 1:q]],
                               raw="\\n".join(lines[o_lo:o_hi]),
                               source_line_start=SOURCE_LINE_MAP[o_lo] if o_lo < len(SOURCE_LINE_MAP) else o_lo + 1,
                               source_line_end=SOURCE_LINE_MAP[min(max(o_hi - 1, o_lo), len(SOURCE_LINE_MAP) - 1)] if SOURCE_LINE_MAP else o_hi,
                               source_line_start_index=o_lo, source_line_end_index=max(o_lo, o_hi - 1)))
        book.append((ch, blocks))
    return book

def parse_options(L):
    T = "\n".join(L)
    pos, opts, last = {}, {}, 0
    for idx, letter in enumerate(LET):
        found = None
        for m in FW.finditer(T, last):
            if (m.group(1) or m.group(2)) == letter:
                found = m
                break
        if not found:
            break
        pos[letter] = found
        last = found.end()
    if len(pos) == 4:
        order = LET
        for i, lt in enumerate(order):
            s = pos[lt].end()
            if i < 3:
                e = pos[order[i + 1]].start()
            else:
                nl = T.find("\n", s)
                e = len(T) if nl < 0 else nl
            opts[lt] = re.sub(r"\s+", " ", T[s:e]).strip(" -•\n")
        return "fw", T[:pos["الف"].start()], opts
    # reversed:  "text (ب) text (الف)"
    seg, first_line, got = {}, None, 0
    for li, line in enumerate(L):
        ms = list(RV.finditer(line))
        if not ms:
            continue
        if first_line is None:
            first_line = li
        prev = 0
        for m in ms:
            seg[m.group(1)] = re.sub(r"\s+", " ", line[prev:m.start()]).strip(" -•")
            prev = m.end()
    if len(seg) == 4:
        stem = "\n".join(L[:first_line])
        mm = re.search(r"[؟?]", stem)
        if mm:
            stem = stem[: mm.end()] + "".join(" " + x for x in re.findall(r"\([^()]*\)", stem[mm.end():])[:1])
        return "rv", stem, {k: seg[k] for k in LET}
    if pos:  # partial forward
        order = [x for x in LET if x in pos]
        for i, lt in enumerate(order):
            s = pos[lt].end()
            e = pos[order[i + 1]].start() if i + 1 < len(order) else (T.find("\n", s) if T.find("\n", s) > 0 else len(T))
            opts[lt] = re.sub(r"\s+", " ", T[s:e]).strip(" -•\n")
        return "partial", T[:pos[order[0]].start()], opts
    return "none", "\n".join(L[:3]), {}

def parse_block(b):
    mode, stem, opts = parse_options(b["lines"])
    stem = re.sub(r"\s+", " ", stem).strip()
    source = ""
    ms = list(SRC.finditer(stem))
    if ms:
        source = ms[-1].group(1).strip()
        stem = (stem[:ms[-1].start()] + stem[ms[-1].end():]).strip()
    marks = MARK.findall(b["raw"])
    for ln in b["raw"].splitlines():
        t = re.sub(r"<[^>]+>", "", ln)
        if BOLDLINE.match(t) and "**" in t:
            marks += re.findall(r"\*\*(الف|ب|ج|د)\*\*", t)
    for pat in IMGMARK:
        marks += pat.findall(b["raw"])
    return dict(n=b["n"], renum=b.get("renum", False), stem=stem, source=source, options=opts, mode=mode, marks=marks,
                source_line_start=b.get("source_line_start"), source_line_end=b.get("source_line_end"))

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("md")
    ap.add_argument("-o", "--out", default="mcq_out")
    ap.add_argument("--prefix", default="Q")
    ap.add_argument("--book-total", type=int, default=None, help="override expected total of the book")
    a = ap.parse_args()

    lines = preprocess(a.md)
    chs = find_chapters(lines)
    if not chs:
        sys.exit("No chapter tables ('تعداد سئوالات') found.")
    text = "\n".join(lines)
    mt = re.search(r"(?:تعداد|مجموع)\s*کل\s*س[ئؤو]و?الات\D{0,10}([0-9۰-۹٠-٩]+)", text)
    core_expected = sum(c["expected"] or 0 for c in chs if c["title"] != "ضمیمه")
    book_total = a.book_total or (num(mt.group(1)) if mt else core_expected)

    out = Path(a.out); (out / "chapters").mkdir(parents=True, exist_ok=True)
    Q, A, review, report = [], [], [], []
    manifest_chapters, missing_questions = [], []
    tot_found = 0
    for ci, (ch, blocks) in enumerate(split_blocks(lines, chs), 1):
        parsed = [parse_block(b) for b in blocks]
        # displaced marks: earlier extra marks -> nearest previous unanswered question
        for i, p in enumerate(parsed):
            p["answer"], p["status"] = (p["marks"][-1], "ok") if p["marks"] else (None, "missing")
            p["extra"] = p["marks"][:-1]
        for i, p in enumerate(parsed):
            for ex in reversed(p["extra"]):
                for j in range(i - 1, -1, -1):
                    if parsed[j]["answer"] is None:
                        parsed[j]["answer"], parsed[j]["status"] = ex, "inferred(displaced mark)"
                        break
        seen = {}
        for p in parsed:
            seen[p["n"]] = p
        parsed = [seen[k] for k in sorted(seen)]
        for p in parsed:
            qid = f"{a.prefix}-C{ci:02d}-Q{p['n']:03d}"
            o = p["options"]
            flags = []
            if len(o) < 4: flags.append("options<4")
            if any(len(v) > 300 for v in o.values()): flags.append("long_option")
            if p["answer"] is not None and p["answer"] not in o and o: flags.append("answer_not_in_options")
            if p["status"].startswith("inferred"): flags.append("answer_inferred")
            if len(p["stem"]) < 15: flags.append("short_stem")
            if len(p["stem"]) < 20 or (not re.search(r"[؟?]", p["stem"]) and not p["source"] and len(p["stem"]) < 80):
                flags.append("suspicious_stem")
            if p["renum"]: flags.append("number_repaired_from_OCR_typo")
            Q.append(dict(qid=qid, chapter_no=ci, chapter_title=ch["title"], number=p["n"],
                          question=p["stem"], source=p["source"],
                          option_a=o.get("الف", ""), option_b=o.get("ب", ""),
                          option_c=o.get("ج", ""), option_d=o.get("د", ""),
                          source_line_start=p["source_line_start"], source_line_end=p["source_line_end"]))
            A.append(dict(qid=qid, chapter_no=ci, number=p["n"], answer=p["answer"] or "",
                          answer_text=o.get(p["answer"], "") if p["answer"] else "", status=p["status"],
                          source_line_start=p["source_line_start"], source_line_end=p["source_line_end"]))
            if flags:
                review.append(dict(qid=qid, flags=";".join(flags), question=p["stem"][:120]))
        nums = {p["n"] for p in parsed}
        exp = ch["expected"]
        missing = [n for n in range(1, (exp or max(nums, default=0)) + 1) if n not in nums]
        extra = sorted(n for n in nums if exp and n > exp)
        ok = exp is not None and len(nums) == exp and not missing and not extra
        if ch["title"] != "ضمیمه":
            tot_found += len(nums)
        note = ""
        if ch["declared"] is not None and ch["table_sum"] is not None and ch["declared"] != ch["table_sum"]:
            note = f"  (WARNING: declared total {ch['declared']} != sum of topic table {ch['table_sum']})"
        report.append(f"Chapter {ci:02d} | {ch['title']}\n  expected={exp} found={len(nums)} -> {'PASS' if ok else 'FAIL'}{note}"
                      f"\n  missing numbers: {missing or '-'}   beyond expected: {extra or '-'}"
                      f"\n  no answer: {sum(1 for p in parsed if p['answer'] is None)}   <4 options: {sum(1 for p in parsed if len(p['options'])<4)}")
        chapter_blocks = sorted(blocks, key=lambda x: x["n"])
        for missing_number in missing:
            previous = next((b for b in reversed(chapter_blocks) if b["n"] < missing_number), None)
            following = next((b for b in chapter_blocks if b["n"] > missing_number), None)
            line_start = (previous["source_line_end"] + 1) if previous else (ch["end"] + 1)
            line_end = (following["source_line_start"] - 1) if following else len(lines)
            line_start_index = next((i for i, original in enumerate(SOURCE_LINE_MAP) if original >= line_start), len(lines))
            line_end_index = max((i for i, original in enumerate(SOURCE_LINE_MAP) if original <= line_end), default=line_start_index)
            excerpt = "\\n".join(lines[max(0, line_start_index):max(0, line_end_index + 1)])[:5000].strip()
            missing_questions.append(dict(
                chapter_no=ci, chapter_title=ch["title"], number=missing_number,
                after_question=previous["n"] if previous else None,
                before_question=following["n"] if following else None,
                source_line_start=line_start, source_line_end=max(line_start, line_end),
                source_excerpt=excerpt, status="unresolved",
            ))
        manifest_chapters.append(dict(
            chapter_no=ci, title=ch["title"], expected_count=exp,
            found_count=len(nums), missing_numbers=missing, extra_numbers=extra,
            status="verified" if ok else "needs_review",
            table_line_start=SOURCE_LINE_MAP[ch["start"]] if ch["start"] < len(SOURCE_LINE_MAP) else ch["start"] + 1,
            table_line_end=SOURCE_LINE_MAP[min(max(ch["end"] - 1, ch["start"]), len(SOURCE_LINE_MAP) - 1)] if SOURCE_LINE_MAP else ch["end"],
        ))
    # write files
    def wcsv(path, rows):
        if not rows: return
        with open(path, "w", newline="", encoding="utf-8-sig") as f:
            w = csv.DictWriter(f, fieldnames=list(rows[0].keys())); w.writeheader(); w.writerows(rows)
    wcsv(out / "questions.csv", Q); wcsv(out / "answers.csv", A)
    for ci in sorted({q["chapter_no"] for q in Q}):
        wcsv(out / "chapters" / f"ch{ci:02d}_questions.csv", [q for q in Q if q["chapter_no"] == ci])
        wcsv(out / "chapters" / f"ch{ci:02d}_answers.csv", [x for x in A if x["chapter_no"] == ci])
    (out / "questions_answers.json").write_text(json.dumps({"questions": Q, "answers": A}, ensure_ascii=False, indent=1), encoding="utf-8")
    # One app-ready manifest. Existing CSV, JSON and Anki outputs remain backward compatible.
    answer_by_id = {x["qid"]: x for x in A}
    review_by_id = {}
    for item in review:
        review_by_id.setdefault(item["qid"], []).append(item["flags"])
    manifest_questions = []
    for q in Q:
        answer = answer_by_id.get(q["qid"], {})
        manifest_questions.append(dict(
            qid=q["qid"], chapter_no=q["chapter_no"], chapter_title=q["chapter_title"],
            number=q["number"], question=q["question"], source=q["source"],
            options={"الف": q["option_a"], "ب": q["option_b"], "ج": q["option_c"], "د": q["option_d"]},
            answer=answer.get("answer") or None, answer_text=answer.get("answer_text") or None,
            answer_status=answer.get("status", "missing"),
            flags=review_by_id.get(q["qid"], []),
            review_kind="suspicious" if review_by_id.get(q["qid"]) else "accepted",
            source_line_start=q.get("source_line_start"), source_line_end=q.get("source_line_end"),
        ))
    appendix_found = sum(1 for q in Q if q["chapter_title"] == "ضمیمه")
    manifest = dict(
        format="mcq-books-import-v1", book=Path(a.md).stem,
        source_markdown=Path(a.md).name,
        totals=dict(expected=book_total, found=tot_found, appendix_found=appendix_found,
                    missing=len(missing_questions),
                    without_answer=sum(1 for x in A if not x["answer"]), needs_review=len(review),
                    suspicious_questions=sum(1 for x in review if "suspicious_stem" in x["flags"])),
        chapters=manifest_chapters, questions=manifest_questions,
        missing_questions=missing_questions,
        missing_answers=[dict(qid=x["qid"], chapter_no=x["chapter_no"], number=x["number"],
                              status=x["status"], source_line_start=x["source_line_start"],
                              source_line_end=x["source_line_end"])
                         for x in A if not x["answer"]],
        review_questions=review,
    )
    (out / "import_manifest.json").write_text(json.dumps(manifest, ensure_ascii=False, indent=2), encoding="utf-8")

    amap = {x["qid"]: x for x in A}
    with open(out / "anki_import.txt", "w", encoding="utf-8") as f:
        f.write("#separator:tab\n#html:true\n#guid column:1\n#tags column:4\n")
        for q in Q:
            front = q["question"] + "<br><br>" + "<br>".join(
                f"{l}) {q[k]}" for l, k in zip(LET, ["option_a", "option_b", "option_c", "option_d"]) if q[k])
            if q["source"]: front += f"<br><i>({q['source']})</i>"
            x = amap[q["qid"]]
            back = f"<b>{x['answer']}</b>) {x['answer_text']}" if x["answer"] else "?"
            tag = "Ch%02d_%s" % (q["chapter_no"], re.sub(r"[\s:]+", "_", q["chapter_title"]))
            f.write("\t".join(s.replace("\t", " ").replace("\n", "<br>") for s in [q["qid"], front, back, tag]) + "\n")
    wcsv(out / "needs_review.csv", review)
    head = [f"BOOK TOTAL expected={book_total} found={tot_found} -> {'PASS' if book_total == tot_found else 'FAIL'}",
            f"Chapters detected: {len(chs)}  | questions without answer: {sum(1 for x in A if not x['answer'])}"
            f" | suspicious questions: {sum(1 for x in review if 'suspicious_stem' in x['flags'])}",
            f"Appendix questions (supplemental): {appendix_found}", ""]
    (out / "validation_report.txt").write_text("\n".join(head + report), encoding="utf-8")
    print("\n".join(head + report))

if __name__ == "__main__":
    main()
