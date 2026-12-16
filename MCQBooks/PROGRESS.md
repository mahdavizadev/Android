# MCQ Books — build progress

## Source baseline
- Source: `MCQ Books.rar` in the repository root, extracted by `.github/workflows/mcq-books-build.yml` into `MCQBooks/`.
- Application ID: `com.mcqbooks.study`.
- Existing build corrections (Compose imports/receiver qualification and question IDs) remain in the workflow extraction step; the RAR is preserved unchanged.

## Post-extraction verification (current)
- Simple, transparent checks after the extractor finishes.
- **Count check** (per chapter): expected vs actual. Status = ok / missing / extra.
- **Shape check** (every item): a real MCQ needs a non-empty stem and at least 2 options. Answer is intentionally optional.
- Report stored in `book.json` as `chapter_count_report` (schema_version 2).
- Each question is tagged with `is_valid_mcq`, `suspicious`, and optional `suspicious_reason`.
- `has_problems` is true when any chapter is not ok, or there are unassigned or suspicious items.
- Design goal: rapid report → user taps “Fix problems” → ready AI prompt for missing/suspicious items → paste result back. Answers are filled later while studying (“No answer set yet” → set answer).
- Data layer is ready. UI (report card + Fix problems button + study-time answer prompt) is the next step on top of this report.

## Zero-question extraction fix
- Branch: `mcq-books/fix-zero-question-extraction-2026-12-15`.
- The build workflow applies `mcq-zero-questions-fix.patch` to the freshly extracted project after the existing compatibility corrections.
- Root cause: the extractor previously began in `idle` and ignored separator/answer detections until a chapter Preview opener was recognised.
- The fix begins in a stem state, bounds accumulated pieces, preserves chapter-opener handling, emits extraction diagnostics, and treats zero-question scans as failures.

## AI-assisted chapter mapping
- Versioned JSON contract + ready-to-copy AI prompt for chapter names, inclusive 1-based PDF page ranges, and expected question counts.
- Client-side and Python validation of page count, sequential numbers, non-overlapping ranges, and totals.
- Expected-versus-actual counts and unassigned questions are recorded. Report is the foundation for the post-extraction verification above.

## Safety and scope
- The original `MCQ Books.rar` is not replaced.
- No BatchGrab or ResidencyStudyTracker files are changed.
- No Room schema or migration edits are included.
- Answer remains optional at import time; the study screen should prompt the user to set it when missing.
- No APK is considered ready until the exact commit’s Actions build, tests, and APK identity verification pass.
