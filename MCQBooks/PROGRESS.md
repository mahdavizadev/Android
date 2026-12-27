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

### CI notes
- Build from committed MCQBooks (no RAR overwrite).
- Import-fix script ensures height/Box/CircularProgressIndicator/FilterChip imports.
- Kotlin compose plugin 2.5.0 is valid on Maven; previous "plugin not found" was likely a transient resolve flake — re-triggered.

### Next
5. "Continue studying" quick action

- CI applies all polish scripts and uploads `MCQ-Books-library-polish-debug-APK`.

## 1.4.4: Facts books in name order
- Facts reader lists books by natural name order (01, 02, ... 10) instead of import order.

## 1.5.0: Focus view and page count with tables
- Focus (default from round 3) shows 70, Hard and not-yet-studied items; others fold under each topic.
- The 70 counter includes marked table rows; each book shows a page limit by size.

## 1.6.0: suggested shares, speed, book cards
- Live page estimate per book (70 lines + marked rows) against a suggested share (exam questions + size). Not a limit.
- Cached Hard calculations; APK is now a non-debuggable release build with the same signing key.
- Book list shown as cards with progress.
