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


## Editable chapter-boundary review (implemented)
- Added an in-app preview step after pasting the AI JSON. It displays the detected chapter list, PDF page count, expected question total, and each chapter's name and inclusive start/end PDF pages.
- The user can correct chapter names, start pages, end pages, and expected question counts before extraction.
- Final confirmation validates page bounds against the PDF page count, sequential chapter numbering, non-overlapping chapter ranges, and the sum of expected question counts. Invalid maps are rejected with a specific correction message.
- The ready-made AI prompt remains available; automatic extraction remains available through the explicit skip-map action.
- Implementation is applied to the freshly extracted archive in CI; the original RAR and saved user books are not modified.
- Verification: GitHub Actions run [49592867612](https://github.com/mahdavizadev/Android/actions/runs/49592867612) passed on exact branch-head commit `3e97683650bbef903ddad51e487d3acb671618df`. All extractor regression tests passed, the debug APK assembled, Android unit tests passed, and `aapt` verified package `com.mcqbooks.study` and label `MCQ Books`. The final APK artifact is produced by the exact commit's workflow; physical-device behavior and a real-book import remain unverified.


## Structured text extractor import (in progress)
- Adds a separate Import extractor output action to the library. It accepts the combined extractor ZIP, an individual book ZIP, questions_answers.json, or anki_import.txt.
- JSON import links answers to questions by qid, retains chapter number/title, question number, stem, all available options, source, answer label, and extractor review flags.
- Anki TXT import reads the extractor's four-column tab-separated format and derives chapter/question numbers from its stable GUID and chapter tag.
- Each text question is rendered to an RTL PNG and registered through the existing format-1 book.json/Room import path, so the existing study and browse screens can display it without a database migration.
- Existing PDF/image books with the same title are protected: text imports use a separate (text) title. Re-imports of the same text book use stable question IDs and the existing merge path to retain matching study progress.
- ZIP packages can contain multiple book folders. questions_answers.json is preferred; anki_import.txt is the fallback. The validation report and needs-review CSV produce import warnings.
- The importer uses the existing resumable import status and stores whether the pending URI is a folder or a text package.
- Verification pending: exact branch Actions build, Kotlin unit tests, APK identity and artifact inspection. No physical-device import has yet been tested.


## Session unit-test compatibility correction (in progress)
- The extracted test suite still used the pre-stride positional constructor form for `SessionOptions`, passing Boolean filters into the new integer `stride` and `residue` parameters.
- The build workflow now applies a guarded, exact one-occurrence correction to the generated `SessionTest.kt`, using named arguments for `chapters`, `parity`, `starredOnly`, and `unseenOnly`. Production session behavior is unchanged and the test assertions remain active.
- Verification pending: rerun the complete workflow on this exact commit, confirm unit tests and APK identity, then inspect the uploaded APK artifact. No APK is considered ready until those checks pass.


## Markdown patch documentation conflict correction
- CI exposed that the bundled historical Markdown-import patch also contains an older `PROGRESS.md` documentation hunk. The current repository progress file has since grown, so that single hunk no longer applies and stopped CI before tests/build.
- The patch applier now excludes exactly the one `PROGRESS.md` diff section while keeping every application/source patch section required. It fails closed if that expected single section is absent or duplicated. Current progress documentation remains intact.
- Verification pending on the updated branch commit.


## Question font-size preference and typography (implemented; CI verification pending)
- Root cause: the existing Compact / Comfortable / Large preference was persisted in SharedPreferences and shown in Settings, but the live study screen never observed or applied it.
- Text-imported questions were displayed only as fixed-size PNGs. The new importer writes a small per-question JSON sidecar beside each generated image; the study screen renders those questions as selectable-size text instead. Older Markdown imports can use their already-saved questions_answers.json as a fallback, cached once per book. Existing scanned/PDF page images remain unchanged.
- The preference now updates the study screen live and scales text answers as well as text-based question stems/options. Sizes are Compact 16sp, Comfortable 19sp, Large 23sp; text answers use a matching larger scale.
- The app typography explicitly uses Android's standard sans-serif (Roboto) family. Text questions use the same sans-serif family for consistent rendering.
- Added unit tests for the three question and answer size mappings. No database schema or migration changes; existing user progress and saved books are preserved.
- CI verification pending for the exact branch commit. Physical-device visual verification remains pending.


## Persian answer-option alignment (investigation)
- Screenshot feedback identifies that Persian option labels (الف، ب، ج، د) are currently laid out at the far left/end of each option line instead of the RTL leading edge on the right.
- A CI-only source inspection step is being used to locate the exact option-row implementation in the generated Android source extracted from the bundled archive. No application source has been changed for this issue yet.
- Intended correction: keep each label and its option text together in one RTL row, with the label at the right/start side; preserve option order and text.
- Verification pending; no claim of fix until the updated APK and rendered layout are checked.

- Exact source inspection confirmed the cause: the option `Row` inherited the screen's LTR layout direction. Setting `TextDirection.Content` on each Text only controls glyph direction; it does not reverse Row child placement.
- Added a targeted patch that supplies `LayoutDirection.Rtl` around each complete option row, so the label is the first visual item at the right edge and option text follows it. Option order and content remain unchanged.
- CI compile/test and APK verification pending.
- PR #71 created as a separate stacked review; exact PR-head validation will be run before requesting merge.


## Round-based question history and rapid book verification (in progress)
- User-approved scope: record each question's study visit by round (at most one credited visit per question per round); preserve total visits and per-round coverage independently.
- Star state is historical, not a destructive Boolean: record star and unstar events with round number so filters can retrieve current stars, stars in a selected round, previously starred but later unstarred questions, and questions never starred.
- Default selection policy requested: round 1 selects all questions; rounds 2 and 3 split the not-yet-balanced pool into complementary halves; round 4 onward prioritizes stars. Selection ratio, star inclusion and prioritization policy must be configurable. Balance selection across chapters and show actual round coverage plus the proposed next set.
- Verification priorities: expected-versus-extracted question-count mismatches and false-positive/non-question detections are actionable alarms. Missing answers alone are not alarms.
- When studying a question with no answer, prompt for الف / ب / ج / د, save the chosen answer against the stable question identity for later rounds, and allow correction.
- Data-safety requirements: preserve stable question IDs, existing study progress and imported books; do not erase star history; include new history in backup/restore; preserve existing Room migrations and installed-user compatibility.
- Current implementation branch: `mcq-books/round-history-and-fast-audit-2026-12-16`, created from tested integrated feature commit `ab7ad0a0e3d8286a8984908ecb89205a65f75499`. The repository `main` is older and does not yet contain this MCQ Books feature chain, so the new branch deliberately preserves the latest integrated feature baseline rather than discarding it.
- First CI pass adds a temporary architecture-inspection step after all current source patches are applied. This identifies the exact Room question model, persistence layer, study session flow, and extractor verification fields before making schema or UI changes.
- No application behavior or database schema has been changed yet. No user data is modified by this inspection step.


## Implementation preparation — exact source review
- The architecture-inspection workflow passed on commit `6e7aeab7bd4911f2afa926c0e252994273898538`: extractor regression tests, debug APK assembly, Android unit tests, and package/label verification all passed. This was an inspection build, not a feature implementation build.
- The next workflow step prints the exact Room entities, migrations, DAOs, repository, session builder, progress store, study UI/ViewModel, text importer, and answer-recovery code from the freshly extracted archive after all currently approved patches have been applied.
- This source review is required before designing the migration and round event model; no existing user data or schema has been changed yet.


## First implementation slice — round history and missing answers (CI verification pending)
- Added an additive Room v4→v5 migration. Existing books, question IDs, saved sessions, current stars and seen flags are preserved; legacy session keys are upgraded with round 1 metadata.
- Added durable per-round visit records (unique per book/round/question) and append-only star/unstar events. Reopening or revealing a question repeatedly in the same round does not add another credited visit.
- Added stable chapter-balanced round selection: round 1 includes all live questions; rounds 2 and 3 select complementary halves per chapter, with starred questions included in both by default; round 4+ defaults to a star-weighted half with currently starred cards retained.
- Completion of the selected scope prepares the next round automatically. The session sheet now reports selected-scope and per-chapter coverage.
- Progress backup JSON now exports/imports round scopes, visit records and star/unstar history while remaining compatible with older format-1 backups.
- Added a study-time answer-key prompt for unanswered questions. Choosing الف / ب / ج / د saves the answer to the existing stable question row; the menu also permits later correction.
- Added unit tests for complementary round selection, chapter coverage, star-history interpretation, session-key round persistence and backup round-trip.
- This is the first implementation slice only. The expected-vs-extracted audit/review workflow, user-facing star-history filters/sorting, and configurable round-four prioritization settings remain to be implemented. CI must compile the Room schema, pass all unit/extractor tests, and build/verify the exact APK before this slice is considered verified.


## Book audit — first extractor correction (CI verification pending)
- The Markdown extractor already reports book/chapter expected-versus-found counts, missing question numbers, and per-question structural flags. The audit work builds on those outputs rather than treating extracted count as the expected truth.
- Corrected review classification so an absent answer key is retained in the separate `missing_answers` list and count, but is no longer added to the actionable `needs_review.csv` or treated as an import warning.
- Added a distinct `suspicious_stem` flag for very short or structurally weak extracted stems, with a per-question `review_kind` of `suspicious` or `accepted` and a dedicated manifest counter.
- The import parser no longer emits a warning solely because answers are missing; it still reports extractor validation mismatches, skipped records, actionable review flags, and inferred answers.
- Added a regression test confirming missing answers do not trigger the review queue while a suspicious short stem does.
- This is the first audit-engine correction, not the complete high-throughput in-app audit/review screen. Bulk accept/reject/edit and persistent audit navigation remain outstanding.
- Local focused Markdown-import tests pass. Full Python suite exceeded the local execution time budget and remains for GitHub Actions verification. Android compile/unit tests and exact APK verification are pending.


## Integrated round-history and book-audit validation — 2026-12-16
- The round-history/missing-answer patch was applied by GitHub Actions run [49808078149](https://github.com/mahdavizadev/Android/actions/runs/49808078149). Extractor regression tests, debug APK assembly, Android unit tests, package/label checks, and source handoff all passed for that build.
- The book-audit patch is now wired as a separate post-round-history workflow step. It removes missing-answer-only warnings and adds suspicious-stem classification in the extractor manifest/review output.
- This run did not yet execute the book-audit step, and it does not verify the full in-app audit/review screen. The next integrated run must apply both patches and pass the complete test/build pipeline before further UI work is considered verified.
- Remaining work includes the high-throughput in-app audit/review workflow, historical-star filters/sorting, configurable round selection, full backup/restore and migration checks, and final exact-commit APK inspection.


## Round-history controls and in-app book audit — implementation slice (CI pending)
- Added selectable historical-star filters to the study session setup: currently starred, ever starred, never starred, starred in a chosen round, and starred through a chosen round with no later-round star. Added book-order and ascending/descending star-frequency sorting. These filters use the append-only star event history; a removed star is not misclassified as never-starred.
- Added persistent round-selection preferences: include starred questions in both complementary halves of rounds 2–3, choose the round-4+ policy (starred-first, currently-starred-only, or ever-starred-only), and set the percentage used by starred-first selection. Existing round scopes remain frozen once a round is created; settings apply to future rounds and do not shift active-round boundaries.
- Added a compact in-app book verification sheet from the book menu. It lists flagged imported questions, supports multi-select accept/reject, and allows editing the question stem and options before re-rendering its text image and updating its JSON source record.
- Connected extractor review CSV flags to stable imported question rows. Missing-answer-only flags remain stored for information but are excluded from the audit queue and warning count.
- Preserved chapter expected counts from the validation report in the imported book data and seeded chapter verification counts only when no user-entered count already exists. This does not add a database migration or overwrite existing manual counts.
- Added unit tests for historical-star filter semantics, session-key persistence, review-flag propagation, missing-answer-only no-alarm behavior, and expected-count persistence.
- Patch is applied after the previously validated round-history and audit-engine patches. GitHub Actions must now pass extractor tests, Kotlin compilation/unit tests, APK identity verification, and artifact upload before this slice is considered verified. Physical-device behavior and a real 700+ question book audit remain unverified.


## Automatic round-transition consistency fix — CI pending
- Automatic completion now creates the next round using the saved round-selection preferences, rather than silently reverting to defaults.
- Removed the manual “new round” shortcuts that could skip an automatically prepared, still-incomplete round. The legacy ViewModel action now refuses to create another round while the latest round is incomplete or already has a prepared successor.
- This preserves the once-per-round completion boundary and prevents accidental round-number jumps.
- This change is applied as a small follow-on patch after the round UI/audit patch and must pass the exact-commit build and unit tests.


## Complete historical-star filter coverage — CI pending
- Added explicit “all stars removed” and “repeatedly starred” filters alongside current, ever, never, round-specific, and through-round filters.
- Repeated-star detection uses the append-only star history as well as the durable all-time star-hit counter, so removing a star does not erase its past.
- Added regression assertions for cards that were starred more than once and later fully unstarred.


## Build retry and historical-star filter follow-up — 2026-12-16
- Run [#157](https://github.com/mahdavizadev/Android/actions/runs/49833493630) applied the round-history, audit, historical-star UI, and automatic-advance patches successfully; extractor regression tests also passed.
- APK configuration stopped before Kotlin compilation because Gradle could not resolve the existing KSP plugin marker com.google.devtools.ksp:2.3.10 from its configured plugin repositories. No APK or test artifact was produced by that attempt.
- Retried the failed GitHub Actions job to distinguish a transient repository-resolution issue from a persistent build configuration problem.
- Added a follow-up patch for explicit all-stars-removed and repeatedly-starred historical filters. That follow-up is not yet validated by the #157 attempt and must be included in the next full build.


- Run #157 is green for the previously applied feature stack. A fresh full build is being triggered on the current branch head so the complete historical-star filter follow-up is included and verified before APK handoff.


## Markdown HTML-table import correction — 2026-12-18 (CI pending)
- Root cause: the Markdown extractor converted HTML `<table>` rows into Markdown rows but limited the output to the number of physical source lines occupied by the table. When an entire HTML table was on one line, only its first row survived; chapter topic counts and declared totals were lost. This explains why Markdown books with compact HTML chapter tables could be imported with missing chapters or incorrect question counts.
- The CI patch now expands every HTML table row, including multiple rows from a single source line, and keeps a mapping back to original Markdown line numbers. Question source references and missing-question excerpts continue to point to the original file.
- Added regression coverage for multiple single-line HTML chapter tables, all row counts, chapter titles, expected/found totals, and unchanged original question line references. Existing multi-line HTML-table and appendix regression remains in place.
- The change is applied after the existing Markdown, question-recovery, round-history, and audit patches to the freshly extracted source. The RAR, existing books, Room schema, migrations, and saved study progress are not replaced or modified.
- Verification pending: run the complete Python suite, Kotlin unit tests, exact-commit debug APK build, package/label check, and artifact inspection on branch `mcq-books/fix-markdown-html-tables-2026-12-18`. Physical-device import of the user's full Infectious Diseases Markdown file remains unverified.


## Compact library book cards — 2026-12-20 (CI pending)
- Removed the per-book chapter verification pill and the repeated "pages not attached" PDF notice from the main library cards. Chapter verification and PDF attachment/recovery functionality elsewhere in the app remain intact.
- Reworked each card into a compact layout: smaller title and question-count typography, reduced padding and vertical spacing, chapter count under the title, a retained progress bar, and a single footer row for seen count and starred count.
- The library remains a vertically scrollable list; the Add Book floating action remains unchanged.
- No database, migrations, book files, question records, progress counters, or backup data are modified.
- Exact-commit extractor tests, Android unit tests, APK build, package identity verification, and APK artifact inspection are pending.


## Embedded text manifest, warning cleanup, and question editor
- `questions_answers.json` reads its optional `manifest` object directly. Schema/version, integer chapter totals, duplicate chapter numbers, and the declared sum are checked; invalid manifests produce a warning and fall back to `validation_report.txt` counts. Unknown keys and optional printed-page fields are ignored.
- Expected-count priority is manual chapter values first, embedded manifest second, and legacy validation-report counts third. Manual text-book values (including an explicitly cleared value) are stored in the existing `books.pagesJson` metadata column; no Room schema change or migration is introduced. Manifest chapters with no question records still create a chapter total and display as `0 / expected`.
- Text-book chapter cards show `found / expected` with a green match or red mismatch. The below-expected summary opens the exact chapter list. Text books have a direct expected-count editor; PDF page management remains unchanged for image/PDF books.
- Text-only books no longer show the crop-check badge, PDF page attachment/re-cut actions, the PDF re-cut empty-book instruction, or missing-answer warning chips. Skipped/invalid records, inferred answers, chapter-count mismatches, and extractor review flags remain visible. Missing answers alone are not review warnings.
- The text-book menu opens a chapter/question editor with stem, four Persian options, source, and correct-answer selection. Add/delete operations renumber only display numbers, preserve existing qids and their progress/history, soft-delete questions, and update rendered images, sidecars, `questions_answers.json`, and `book.json`.
- Local edit overrides and deletion tombstones are applied when the original extractor JSON is imported again, so matching qids retain edits and study progress. Progress backups carry text source JSON, local edit overrides, expected counts, and manual-count metadata, and restore the edited text source before reconciling progress.
- Regression tests cover manifest parsing/fallback/invalid data, zero-question chapters, expected-count priority, manual-count persistence, add/delete renumbering, qid stability, text crop-warning suppression, and backup round-tripping of text edits.
- CI verification is pending on this PR head. Physical-device import/edit/re-import and backup-restore behavior cannot be established by CI alone and require phone testing.

## Facts — Step 1 (in progress on `mcq-books/facts-phase1-2026-12-23`)

- Normalized the last successful, fully patched Android source into tracked files under `MCQBooks/` on the working branch. The unchanged baseline build and unit tests passed before Facts changes.
- Added an additive Room 5→6 migration for the separate Facts tables. Existing books, questions, answers, rounds, stars, and question-study progress tables are not rewritten or cleared.
- Added the version-1 `mcqbooks-facts` JSON parser. It validates the entire multi-file selection before database writes; checks required fields, stars, type, table coordinates, duplicate IDs, optional `remove` IDs, non-negative page/question counts, and optional base64 JPEG images.
- Added imported-record plus field-level user overrides, soft deletion/restoration, independent Forgot marks, per-round topic completion, and import merge accounting.
- Added the initial Facts area: Today page ranges, Books/topics, one-topic review, collapsible ★★★/★★/★/Tables sections, hide mode, 70 selection, Forgot marks, editing, personal facts, deleted-fact restoration, and SAF backup/restore.
- Added parser/merge tests and the 8-fact sample JSON as a test resource.
- Incremented the app version code from 5 to 6. Step 2 (Final 70 export, Easy to forget, By drug, Pathology, All tables, filters and search) is intentionally not included yet.
- CI validation completed successfully on 2026-12-23 (run 51372860285): `:app:testDebugUnitTest` and `:app:assembleDebug` passed; the workflow verified package `com.mcqbooks.study`, app label `MCQ Books`, and version code 6.
- Produced APK artifact `MCQ-Books-Facts-Step-1-APK` (artifact ID `17679412072`). APK SHA-256: `5f865adae0738c43310aa0d3c37ec5dc5f42e64b705a32ca204dc5a85202ca16`.
- APK signing certificate matches the fixed repository debug keystore: `D6:76:06:72:9D:29:2D:B4:A6:F3:D3:68:7E:7F:34:EB:5E:B0:0E:00:98:27:84:BE:C5:95:54:AD:38:4C:10:C6`. This matches the earlier inspected APK artifact, but cannot independently prove the signature of the app currently installed on the user's phone without extracting that installed APK.
- On-device acceptance testing remains pending: run the sample import, re-import after edits/deletions, and test backup/restore on the user's device. Before installing over the current app, export its existing progress using Settings → Data → Export progress and corrections. Do not uninstall to work around a signature mismatch; stop and investigate first.
- Step 1 was installed successfully by the user. Step 2 is now implemented: Easy to forget (type → book → topic), By drug (facts and table-cell context), Pathology (by book/topic), All tables (search across table names, rows, columns and cell content), and a Search view with text, stars, type, Final 70 and Mine filters.
- Added Final 70 summary grouped by book/topic, selected-fact count, and estimated page count. The estimate is `ceil((sum of effective text characters + 400 per attached image) / 3500)`; `FINAL_70_CHARS_PER_PAGE` is the single constant.
- Added import-compatible Final 70 JSON export: selected, non-deleted facts only, effective user overrides applied, personal facts included when selected, ordered by book and page. Added unit tests for filtering, ordering, override application, mine facts, and the page estimate.
- Step 2 CI validation completed successfully on 2026-12-23 (run 51376020563, commit `06b972a2ea1cd7e75085334e2cb409fc256feff9`): `:app:testDebugUnitTest` and `:app:assembleDebug` passed. Package `com.mcqbooks.study`, label `MCQ Books`, versionCode 7 / versionName 1.1 verified. Fixed signing certificate fingerprint verified as `D6:76:06:72:9D:29:2D:B4:A6:F3:D3:68:7E:7F:34:EB:5E:B0:0E:00:98:27:84:BE:C5:95:54:AD:38:4C:10:C6`.
- Produced APK artifact `MCQ-Books-Facts-Step-2-APK` (artifact ID `17679914184`). APK SHA-256: `bcea7e3e82b2587b9510ae9c35e97191358f9883c75fdfa2a0c80d37a74deb53`.
- On-device acceptance checks still recommended: verify the Easy to forget / By drug / Pathology / All tables / Search screens and export Final 70, then import that JSON elsewhere and confirm only chosen facts are present. The Step 2 build does not change the Room schema or existing Facts data; MCQ questions and study progress remain separate and untouched.


## Facts — Persian/English direction and chapter support (2026-12-24)

- Work is on new branch `mcq-books/facts-rtl-chapters-2026-12-24`, based on `mcq-books/facts-fixes-2026-12-23`; the source branch is unchanged.
- Added Unicode-aware RTL detection that looks for Persian/Arabic-script letters anywhere in a displayed string, including after an English opening word. Facts text, headings, lists, table cells, search results, deleted/forgotten facts, Final 70, and add/edit text fields use per-string direction and alignment. Text is not modified and no hidden direction characters are stored or exported.
- Added optional `chapter` (default 0) and `chapterTitle` (default empty) to Facts records and import parsing. Old imports remain compatible.
- Added additive Room migration 6→7. It adds the two chapter columns to the Facts table and rebuilds only `facts_topic_state` with chapter in its key. Existing completion rows are copied to every chapter represented by the old book/topic facts; unrelated question, answer, book, and study-progress tables are not rewritten.
- Books now navigate through book → chapter → topic. Topic identity and completion are chapter-aware, so identical topic names in different chapters remain distinct. Today, Forgot, Easy to forget, Pathology and Final 70 lists are grouped by book/chapter; chapter headings use `فصل N: title`. Unchaptered books retain their direct topic list.
- Re-import still merges by stable fact ID. Chapter assignments update in place without adding duplicate rows; text overrides, soft deletions, Final 70 overrides, Forgot marks, rounds and history remain on their existing records. When old topic completion is split across chapters, the done state is copied to each resulting chapter using the matching old fact IDs.
- Facts backup/restore and Final 70 export now include chapter number and title. Backups and imports created before this change restore with chapter 0 and an empty title.
- Manual Facts and table-row creation now accept chapter number and title.
- App identity remains `com.mcqbooks.study`; version name remains `1.2`; version code is now `9`. The fixed repository debug keystore is unchanged. The Facts branch workflow now verifies the APK's SHA-256 signing-certificate fingerprint against the previously verified certificate (`D6:76:06:72:9D:29:2D:B4:A6:F3:D3:68:7E:7F:34:EB:5E:B0:0E:00:98:27:84:BE:C5:95:54:AD:38:4C:10:C6`) before publishing an APK.
- Added unit tests for Persian detection after English text, old/new chapter import, stable-ID re-import, topic-split completion mapping, Final 70 export fields, and chapter-aware backup/legacy restore.
- Pending: exact-commit GitHub Actions build and unit-test results, APK artifact/signature verification, and on-device acceptance checks. Do not install until the workflow is green and the pre-install backup steps are provided.


## Facts — Step 2: combined Final 70 PDF (2026-12-24)

- Added one **Print / Save PDF** action to the active Facts reader menu. It creates one A4 document containing selected, non-deleted Final 70 facts from all books; it does not create per-book exports, a separate Final book, or a large-draft export.
- PDF text size is selectable at 10, 11, or 12 pt (default 11). The document uses narrow margins, book and chapter headings, topic/page labels, continuous book flow without forced book page breaks, and page numbers.
- Tables are rendered from selected cells only, so unselected rows and columns are omitted. Attached images are included for facts and table cells. Current Hard facts receive a small black ▲ marker for monochrome printing.
- Persian/Arabic-script text uses the Facts reader's RTL detection rule; English-only text remains LTR. Answer braces are removed while retaining the answer text.
- The on-screen page counter and the saved PDF share the same PdfDocument/StaticLayout renderer. Page totals and per-book/per-chapter counts are therefore measured using the actual print layout, not the old character estimate. The calculation runs in the background and updates when Final 70 or Hard selections change.
- Removed the legacy Final 70 JSON export action. Backup all remains available for safety.
- No database migration or Facts/MCQ data rewrite was introduced. App ID remains com.mcqbooks.study, version is 1.2.1 / versionCode 11, and the build workflow checks the existing fixed signing certificate before uploading MCQ-Books-Facts-Step-2-PDF-APK.
- Added unit tests for selected-fact ordering and answer-brace cleanup. Exact-commit GitHub Actions run [51531761060](https://github.com/mahdavizadev/Android/actions/runs/51531761060) passed extractor tests, all Android unit tests, APK assembly, package/version checks, fixed signing-certificate verification, and artifact upload on commit `06a4c3ba8fe6fa56207945bd3e5216d964201165`.
- Produced APK artifact `MCQ-Books-Facts-Step-2-PDF-APK` (artifact ID `17745884642`). Verified application ID `com.mcqbooks.study`, versionCode 10 / versionName 1.2, and the unchanged signing certificate SHA-256 `d67606729d292db4a6f3d3687e7f34eb5eb00e00982784bec59554ad384c10c6`.
- PDF appearance, exact on-device page-count comparison, and save/share behavior still require phone acceptance testing.


## Facts chapter reader crash hardening (2026-12-24)

- No device stack trace was supplied for the reported crash when opening a chapter. Added a process-level uncaught-exception logger that saves the full fatal stack trace and device/app context outside Room; Facts menu now has a **Copy report** action for the next reproduction.
- Refactored chapter content preparation into a tested reader model. Fact and table-row LazyColumn keys are stable and unique; each table heading and each table row is a separate lazy item. Rows with missing or additional cells are retained without assuming a fixed column count.
- The normal chapter-reader database projection explicitly omits optional base64 image payloads; full rows (including images) are loaded only when the user requests the Final 70 PDF. This reduces the size of the data held while opening and reading chapters without removing stored images.
- Chapter reader now handles empty/stale chapters explicitly and clamps a remembered scroll index to the current chapter's item count. Navigation is in-memory state (book name + integer chapter), not a string route, so special characters in book names do not enter a navigation route.
- Added per-fact numbering and end separators. Table row labels and every cell have grid borders.
- Added regression tests for empty chapters, variable cell counts, unusual IDs/table names, large text, a 1,500-row table, unique lazy keys, scroll clamping, and crash-report formatting.
- No Room schema, imported Facts, MCQ books, stars, or study-progress records are changed. App ID remains `com.mcqbooks.study`, version remains 1.2 / versionCode 10, and the fixed signing certificate is unchanged.
- Exact-commit CI build, unit tests, APK identity/signature checks, and phone acceptance testing are pending. The precise original crash cause remains unconfirmed until a report is captured.


## Facts reader Android regex and display update — 1.2.2 (2026-12-24)
- Branch: `mcq-books/facts-regex-rtl-2026-12-24`, based on the verified 1.2.1 branch `mcq-books/facts-chapter-crash-fix-2026-12-24`.
- Fixed the crash in the shared Facts reader hidden-text matcher. One top-level private pattern is used by the reader and PDF renderer: `Regex("""\\{\\{(.*?)\\}\\}""", RegexOption.DOT_MATCHES_ALL)`. The comment explicitly warns not to remove the backslashes.
- Searched all Kotlin and Java files under `MCQBooks/` (main, test, and Android-test source trees) for regex construction and Java Pattern compilation. Found and fixed a second unsafe literal-brace regex in `FactsFinal70Pdf.kt` by routing it through the shared safe helper. Other regexes found use escaped quantifier braces, character classes, or no literal braces and were left unchanged.
- Reader display: existing sequential fact numbering, table cell borders, and Persian/Arabic text-direction handling were retained. Added the visible `■` end marker and more breathing room between standalone facts; search results now use numbers rather than bullets.
- Tables: existing per-cell borders already drew outer edges and row/column separators. Added horizontal scrolling for wide tables, fixed minimum cell widths, and applied RTL layout to the full table row so Persian row labels/cells flow right-to-left. Each table fact cell also shows its number and end marker.
- Added Android instrumentation tests that invoke the actual reader text function and run under Android's runtime regex engine. The exact `FactsReaderRegex.kt` implementation lives in the shared Android library module `:facts-regex-shared`, which both the app and lightweight test module depend on. `:facts-regex-test:connectedDebugAndroidTest` runs it on a standard x86_64 Android emulator without changing the app's arm64-only ABI or Chaquopy setup.
- Version bumped to `1.2.2` / versionCode `12`; application ID remains `com.mcqbooks.study`. The existing fixed debug keystore configuration and certificate check remain unchanged. No database schema, saved fact content, stars, or progress records are changed.
- Verification pending: exact-branch Android emulator instrumentation test, Android unit tests, APK build, and package/signature verification. Real-phone chapter/table visual testing is not possible in CI and remains pending.


## Facts reader layout and Persian/English bidi refinement — 1.2.3 (2026-12-24)
- Mixed Persian/English display strings now isolate Latin words, abbreviations, and number runs with Unicode directional isolates at render time. This is presentation-only; imported text, overrides, exports, and database values are unchanged.
- Removed the square end marker from standalone facts and table cells. Fact numbers remain; table rows now receive one shared sequential number, and the next standalone fact continues the count after the table.
- Rebuilt all Facts tables as right-to-left grids. Each table gets one header row using its own stored column names, plus a generic row-label heading (Mechanism for mechanism/hypoxemia tables; Item otherwise). Column order follows the stored cell order.
- Grid rows use a wider row-name column, compact equal-height cells, thin borders, and horizontal scrolling. The table header and row borders form the full outer frame and internal grid lines.
- Standalone fact numbers now sit beside a compact Final 70 tag. Table row numbers have one shared 70 tag; it toggles the row's cells together. Individual cell Final 70 controls remain available from the cell menu, and the table-wide 70 all action remains available.
- Persian topic/table headings are right-aligned. Hidden-answer tap/reveal and hard-mark behavior remain wired to the same repository actions.
- No database migration or changes to saved fact records, stars, Final 70 selections, Forgot marks, or study progress were introduced by the display changes.
- App version is 1.2.3 / versionCode 13; application ID and fixed signing certificate are unchanged. CI build, Android unit tests, APK signature verification, and emulator regex test are pending.


## 2026-12-25 — Facts print RTL and import conflict review (version 1.2.7)
- Print: render Persian-containing topic headings as two independent runs, with the title right-aligned and the page label (p.N) placed to its left.
- Print: reverse right-pointing arrows only in Persian-containing PDF display text (→ to ←, ⇒ to ⇐); stored fact text remains unchanged.
- Print: retain the existing two-column order, RTL paragraph alignment, number isolation, answer markup rendering, and separate table section.
- Import: detect edited text / Final 70 conflicts and edited facts listed in remove. The import summary shows the user's saved version and the file's proposed value. Keep mine is the default; Use the file's applies only to the selected fact.
- Tests: add exact Persian/English arrow checks, edited-fact conflict tests, and an emulator test that renders a visual PDF acceptance page for artifact upload.
- APK version: 1.2.7 (versionCode 17). Fixed application ID and signing certificate are unchanged.

- CI validation requested for commit 3bb748d; build and emulator tests must pass before distributing the APK.


## Facts PDF visual-artifact export correction (2026-12-25)
- The emulator test now writes its rendered PDF preview to the app's external-files directory, which is readable by the emulator host without relying on Android's `run-as` package lookup.
- CI locates the generated PNG under `/sdcard/Android/data`, pulls it from the emulator, and validates the PNG signature and minimum file size before uploading. A shell error message can no longer be mistaken for a successful image artifact.
- The PDF content and app behavior are unchanged; this only repairs test-artifact export.
- Pending: exact-commit emulator run, all 173 tests, and visual inspection of the exported page.

## 2026-12-26 — Final 70 JSON export
- Added a Facts menu action to export marked lines and marked table cells in the existing mcqbooks-facts v1 JSON format.
- Export uses effective user edits and excludes deleted facts.
- Added regression coverage for marked lines, marked cells, edited facts, deleted facts, and PDF bidirectional text rules.
- App version: 1.2.8 (versionCode 18). Build and signing passed on the first 1.2.8 CI attempt; unit-test compilation then exposed a missing assertTrue import, fixed in commit 4337230. Re-run CI before distributing the APK.

## Persian PDF paragraph alignment (implemented; CI verification pending)
- Changed PDF paragraph alignment to `ALIGN_NORMAL` while retaining RTL text direction. This places Persian paragraphs and each wrapped line against the right edge, including mixed Persian/English text.
- The same shared layout is used by fact text, book/chapter headings, topic headings, table titles, and table cells. The topic page label remains separately positioned on the left; two-column ordering and fact numbering are unchanged.
- Added an instrumented regression test that builds a long mixed Persian/English `StaticLayout`, requires multiple wrapped lines, and checks every line's `getLineRight()` against the layout width.
- Fixed the visual PDF test output location to use the instrumentation cache directory and updated the CI retrieval path; this addresses the existing test failure caused by the instrumentation files directory not being creatable.
- Version raised to 1.2.9 (versionCode 19). Application ID and fixed debug signing configuration are unchanged.
- Verification pending on the exact branch head: unit tests, emulator instrumentation tests, APK identity/signing check, and artifact download/inspection.
