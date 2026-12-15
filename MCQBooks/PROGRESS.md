# MCQ Books — build progress

## Source baseline
- Source: `MCQ Books.rar` in the repository root, extracted by `.github/workflows/mcq-books-build.yml` into `MCQBooks/`.
- Application ID: `com.mcqbooks.study`.
- Existing build corrections (Compose imports/receiver qualification and question IDs) remain in the workflow extraction step; the RAR is preserved unchanged.

## Zero-question extraction fix
- Branch: `mcq-books/fix-zero-question-extraction-2026-12-15`.
- The build workflow applies `mcq-zero-questions-fix.patch` to the freshly extracted project after the existing compatibility corrections.
- The patch changes only the MCQ Books Kotlin/Python source, resource strings, engine unit tests, and adds synthetic Python extractor tests.
- Root cause: the extractor previously began in `idle` and ignored separator/answer detections until a chapter Preview opener was recognised. Books without a recognised opener could complete with zero questions and appear successful.
- The fix begins in a stem state, bounds accumulated pieces, preserves chapter-opener handling, emits extraction diagnostics, and treats zero-question scans as failures.
- New imports retain the source/pages for manual recovery but are visibly marked as failed. A zero-question re-cut does not install its staging output, preserving the existing book.

## Verification
- Prior baseline build (before this patch): APK assembly, existing unit tests, and APK identity check passed in workflow run [49493740477](https://github.com/mahdavizadev/Android/actions/runs/49493740477). This does **not** verify the current patch.
- Local spot checks against the patch's Python extractor: no-opener regression passed for both synthetic layouts; zero-result existing-book preservation test passed.
- The AI chapter-map feature branch passed its complete Python regression suite (39 tests), Android unit tests, debug APK assembly, and APK identity verification in GitHub Actions run [49577461428](https://github.com/mahdavizadev/Android/actions/runs/49577461428).
- Android image-output compatibility fix: the extracted question/answer image suffixes are changed from `.webp` to `.png` before tests/build. This avoids requesting the WebP encoder that is missing in the user's Chaquopy OpenCV runtime; existing saved books are not rewritten.
- Added a regression assertion that newly generated image files use `.png`; the manual-cut image filename expectation is updated to `.png`.
- The CI build and desktop OpenCV tests verify PNG output, but actual physical-device Chaquopy execution still requires the user to retry with the new APK.

## Safety and scope
- The original `MCQ Books.rar` is not replaced.
- No BatchGrab or ResidencyStudyTracker files are changed.
- No Room schema or migration edits are included.
- No APK is considered ready until the exact patch commit's Actions build, tests, and APK identity verification pass.


## AI-assisted chapter mapping (in progress)
- Added a versioned JSON contract and a ready-to-copy AI prompt for mapping chapter names, inclusive 1-based PDF page ranges, and expected question counts.
- Added client-side structural validation before the import starts. The Python extractor integration independently validates the map against the actual PDF page count, sequential chapter numbering, non-overlapping ranges, and count totals.
- The chapter map is applied to extracted page metadata and each question's first source page. Existing question image cutting, IDs, manual edits, and saved-book merge behavior are left intact.
- The map is saved beside the source PDF and reused on later re-cuts, so a future re-cut does not silently revert the book to automatic chapter detection.
- Expected-versus-actual totals are stored in book.json. Per-chapter mismatches and unassigned questions are surfaced as a warning on the completed import card.
- Extraction output records expected-versus-actual counts per chapter and the number of unassigned questions. A map with a PDF page-count mismatch is rejected rather than silently falling back to automatic chapter detection.
- Added Python regression tests for schema validation, page-count mismatch, overlapping ranges, expected-total mismatch, page-to-chapter assignment, and discrepancy reporting.
- The original `MCQ Books.rar` remains unchanged; the workflow applies these surgical source changes after extracting the archive.
- Verification status: GitHub Actions run [49577461428](https://github.com/mahdavizadev/Android/actions/runs/49577461428) completed successfully for feature commit `9aed301098b0ee3535c5a94efebd691598d3f8fa`: 39 Python tests passed, Android unit tests passed, debug APK assembled, and `aapt` verified package `com.mcqbooks.study` with label `MCQ Books`. Artifact `16897424012` was downloaded and inspected; physical-device installation and real-book extraction remain unverified.


## Editable chapter-boundary review (in progress)
- Added an in-app preview step after pasting the AI JSON. It displays the detected chapter list, PDF page count, expected question total, and each chapter's name and inclusive start/end PDF pages.
- The user can correct chapter names, start pages, end pages, and expected question counts before extraction.
- Final confirmation validates page bounds against the PDF page count, sequential chapter numbering, non-overlapping chapter ranges, and the sum of expected question counts. Invalid maps are rejected with a specific correction message.
- The ready-made AI prompt remains available; automatic extraction remains available through the explicit skip-map action.
- Implementation is applied to the freshly extracted archive in CI; the original RAR and saved user books are not modified.
- Verification pending: run Python regressions, Android unit tests, APK build, and APK identity check on the exact branch commit. Physical-device behavior and a real-book import remain unverified.

- Build validation for the chapter-boundary preview is running in Actions run [49592622957](https://github.com/mahdavizadev/Android/actions/runs/49592622957). The final branch-head commit will be rebuilt before PR submission; no APK is considered ready until that run passes all tests and identity checks.
