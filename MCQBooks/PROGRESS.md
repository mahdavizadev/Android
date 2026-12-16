# MCQ Books — build progress

## Source baseline
- Source: `MCQ Books.rar` in the repository root, extracted by `.github/workflows/mcq-books-build.yml` into `MCQBooks/`.
- Application ID: `com.mcqbooks.study`.

## Post-extraction verification (data layer — shipped)
- Simple shape check after extraction: stem + at least 2 options → real MCQ.
- Answer is optional (user sets it while studying).
- Report in `book.json` as `chapter_count_report` (schema_version 2):
  - per-chapter status: ok / missing / extra
  - suspicious list + reasons
  - `has_problems` flag
- Each question tagged with `is_valid_mcq` / `suspicious`.
- Existing chapterMapWarning on the finished card still shows count mismatches.

## UI work in progress (not in this APK yet)
- Fix-problems button (copy AI prompt) — previous patch corrupted EngineCard imports; disabled for now.
- Professional question text display (white/light card, comfortable font, settings: Compact / Comfortable / Large).
- MD import: ask for chapter count + questions per chapter at start (user numbers = source of truth, stay editable).
- Study screen: "No answer set yet" → prompt to set answer.

## Safety
- Original `MCQ Books.rar` is not replaced.
- No BatchGrab or ResidencyStudyTracker changes.
- No Room schema/migration edits.
