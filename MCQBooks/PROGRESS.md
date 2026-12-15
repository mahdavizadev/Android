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
- Full Python test suite has not completed in this environment.
- Android/Kotlin build and unit tests for this patch are pending the GitHub Actions run.
- Android image-output compatibility fix: the extraction patch now directly changes the automatic question-image filename in `extract.py` from `.webp` to `.png`. The workflow also normalizes any remaining generated-image suffixes in the freshly extracted source and test expectations before building. This avoids requesting the WebP encoder that is missing in the user's Chaquopy OpenCV runtime; existing saved books are not rewritten.
- Added a regression assertion that newly generated image files use `.png`; the manual-cut image filename expectation is updated to `.png`.
- The CI build and desktop OpenCV tests verify PNG output, but actual physical-device Chaquopy execution still requires the user to retry with the new APK.

## Safety and scope
- The original `MCQ Books.rar` is not replaced.
- No BatchGrab or ResidencyStudyTracker files are changed.
- No Room schema or migration edits are included.
- No APK is considered ready until the exact patch commit's Actions build, tests, and APK identity verification pass.
