# MCQ Books — build progress

## Library visual polish (2026-12-26) — in progress
- Branch: `mcq-books/library-visual-polish-2026-12-26`
- Goal: make the main Library page (list of ~27 books) neater and more professional.

### Slice 1 — Refined cards + cleaner header (done)
- Circular progress with percentage, better spacing, soft corners, two-line titles, quieter rename glyph.
- Script: `mcq-library-visual-polish.py`

### Slice 2 — Overall progress header (done)
- Top card: book count, seen/total questions, overall %, linear bar, starred total.
- Script: `mcq-library-overall-progress.py`

### Slice 3 — Search + proper sort menu (done)
- Search field filters books by name (live).
- Sort button with clear labels: Name A	o Z, Name Z	o A, Most questions, Most progress, Least progress.
- Script: `mcq-library-search-sort.py`

### Next planned slices
4. Filter chips (All / In progress / Completed / Starred)
5. "Continue studying" quick action

- CI applies all three polish scripts and uploads a focused APK for visual review.
