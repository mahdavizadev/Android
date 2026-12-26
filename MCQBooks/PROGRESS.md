# MCQ Books — build progress

## Library visual polish (2026-12-26) — in progress
- Branch: `mcq-books/library-visual-polish-2026-12-26`
- Goal: make the main Library page (list of ~27 books) neater and more professional.

### Slice 1 — Refined cards + cleaner header (done)
- Circular progress with percentage, better spacing, soft corners, two-line titles.
- Script: `mcq-library-visual-polish.py`

### Slice 2 — Overall progress header (done)
- Top card: book count, seen/total questions, overall %, linear bar, starred total.
- Script: `mcq-library-overall-progress.py`

### Slice 3 — Search + proper sort menu (done)
- Live search by book name + sort dropdown (Name, Questions, Progress).
- Script: `mcq-library-search-sort.py`

### Slice 4 — Filter chips (done)
- Chips: All / In progress / Completed / Starred.
- Works together with search + sort.
- Script: `mcq-library-filter-chips.py`

### Next
5. "Continue studying" quick action

- CI applies all polish scripts and uploads `MCQ-Books-library-polish-debug-APK`.
