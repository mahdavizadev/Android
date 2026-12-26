# MCQ Books — build progress

## Library visual polish (2026-12-26) — in progress
- Branch: `mcq-books/library-visual-polish-2026-12-26`
- Goal: make the main Library page (list of ~27 books) neater and more professional.
- Changes in this slice:
  - Refined `BookCard`: circular progress indicator with percentage in the center, cleaner typography, better spacing, soft elevation, two-line title support, muted rename glyph.
  - Cleaner library title (removed the cycling sortOrder text from the headline).
  - Applied via `mcq-library-visual-polish.py` after extraction.
- Next planned slices (one-by-one):
  1. Overall progress header (total questions / overall %)
  2. Search + proper sort menu
  3. Filter chips (All / In progress / Completed / Starred)
  4. "Continue studying" quick action
- CI: workflow updated to run the polish script and produce a focused APK artifact for visual review.
- No schema / data / study logic changes in this step.

---

(Previous history continues below — see full file history on earlier branches for complete context.)
