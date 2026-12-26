# MCQ Books — build progress

## Library visual polish (2026-12-26) — in progress
- Branch: `mcq-books/library-visual-polish-2026-12-26`
- Goal: make the main Library page (list of ~27 books) neater and more professional.

### Slice 1 — Refined cards + cleaner header (done)
- Refined `BookCard`: circular progress with percentage, better spacing, soft corners, two-line titles, quieter rename glyph.
- Cleaner library title.
- Script: `mcq-library-visual-polish.py`

### Slice 2 — Overall progress header (done)
- New top card showing:
  - Number of books
  - Seen / total questions across all books
  - Overall percentage (large)
  - Linear progress bar
  - Total starred count (when > 0)
- Soft primary-container tint so it stands out without being loud.
- Script: `mcq-library-overall-progress.py`

### Next planned slices (one-by-one)
3. Search + proper sort menu
4. Filter chips (All / In progress / Completed / Starred)
5. "Continue studying" quick action

- CI applies both polish scripts and produces a focused APK for visual review.
- No schema / data / study logic changes in these slices.
