# MCQ Books — build progress

## Base
- Branch based on `mcq-books/question-recovery-2026-12-16` so all prior features stay:
  - MD import
  - Question recovery (search + AI prompt paste)
  - Chapter map for PDFs
  - Zero-question fix, PNG images, etc.

## Added on this branch
- Post-extraction shape check in `chapter_map.py`:
  - Valid MCQ = non-empty stem + at least 2 options
  - Answer remains optional (set while studying)
- Report schema_version 2 with per-chapter status (ok/missing/extra), suspicious list, `has_problems`

## Still to do (next)
1. Professional question text display + settings (Compact / Comfortable / Large)
2. MD import: user enters chapter count + questions per chapter first (source of truth, stay editable)
3. Fix-problems button (copy AI prompt) on finished card
4. Study screen: "No answer set yet" → prompt to set answer

## Safety
- Original RAR unchanged; patches applied at CI time only.
