# Rounds — project progress

## Current project contract
- Android app ID: `com.studytracker.residency`.
- Preserve the existing Room database, user study data, stable signing setup, launcher identity, and app version unless a specific task requires a change.
- The user works from an Android phone and GitHub only. The assistant prepares commits and pull requests; the user reviews, merges, and installs.
- Implement one focused feature per pull request. Do not modify the separate BatchGrab app.

## Completed baseline
- Today dashboard, live study-plan calculations, page logging, book/group ordering, pace settings, progress reports, AnkiDroid integration, and backup/restore are already present.
- Active Rounds development branch: `feature/smart-daily-log`.
- Latest merged Rounds baseline: PR #19, merged into `feature/smart-daily-log`.

## Current change — detailed daily plan surfaces
- [x] Add a shared pure calculator for today's target, completed pages, and ordered book/page ranges; the Today screen continues using the same range calculation.
- [x] Add a resizable Android home-screen widget showing today's target, completed/remaining pages, progress, and up to five suggested book ranges.
- [x] Add a quiet, low-importance, ongoing notification showing today's progress and next reading assignment.
- [x] Refresh both surfaces after Room-backed plan/log writes and on app launch.
- [x] Add a 15-minute background refresh as a fallback for date changes and missed broadcasts.
- [x] GitHub Actions unit tests and signed release APK build passed for the implementation.
- [ ] User to review/merge the pull request, install the resulting APK, and add the widget from the Android launcher.

## Compatibility
- Keep the package ID `com.studytracker.residency`, current app version, database schema, and signing configuration unchanged.
- The widget and notification are read-only projections; they must never write or alter study-plan data.
- The existing scheduled daily reminder remains separate from the new quiet status notification.


## Current change — last-page daily reading log
- [x] Replace daily page-count entry with the last page reached for each book; calculate daily pages as the difference from the previous saved position in the same round.
- [x] Preserve later saved page positions when an earlier day is edited; keep round resets independent.
- [x] Show the last page position and pages studied today in Progress.
- [x] Add unit coverage; Android build verification pending.


## Launch crash hotfix — database compatibility
- [x] Restore Room database schema version 6 to match installs that already migrated to version 6.
- [x] Preserve the mock-day `excludedDays` column and values in the Room entity/model mappings.
- [x] Keep the 5 → 6 migration that adds the column with a safe default for older installs.
- [ ] Verify unit tests and signed APK build; user to install over the existing app without clearing data.


## Combined latest baseline — preserve mock-day weights and Anki timer
- [x] Start from current `main`, retaining the Room v6 schema/migration and the last-page reading log.
- [x] Restore per-mock exclusion choices (0.5 or 1.0 day) and weighted pace calculations.
- [x] Restore the latest Anki pace monitor, batch/per-card timer controls, and instant answer detection.
- [x] Keep the timer launch control on Today and its configuration in the Anki tab.
- [ ] Run the full Android unit tests and signed APK build before delivery.


## Current fix — Anki daily tracker accuracy
- [x] Compensation: the day's target is computed from the pool as it stood this morning (remaining + cards credited today), so it no longer shrinks while you study and the bar cannot hit 100% early (on the last day it used to finish at half the workload). Today screen and the ongoing notification both use it.
- [x] Due-reviews goal: the start-of-day baseline is never grown after capture; the late-open rebuild excludes cards first learned today (`introduced:1`) even if they graduated to review type. Baseline rebuilt once (filter version 3).
- [x] Anki day: Anki goals use Anki's rollover hour (default 4, configurable in Settings → Daily goals) instead of midnight, for the baseline date, compensation credit window and Today display. The reading plan still uses the calendar day.
- [x] Optional "max reviews/day" setting (0 = none) caps the due-reviews target and completed count.
- [x] Daily-review refresh failures are now logged instead of silently swallowed.
- [x] Unit tests added/updated (DailyGoalEngineTest, DailyGoalEngineAccuracyTest, AnkiDayTest). Engine logic compiled with kotlinc and the new scenarios passed; the Android/Compose layers were not built.
- [ ] Run the full unit-test suite and a debug build; on the phone check that `introduced:1` and `rated:1 is:review` work on the installed AnkiDroid, and that the rollover hour matches Anki's setting.

## Current change — compact, time-aware Anki suspension preview
- [x] Build a compact preview grouped by deck, showing card count and the first/last recorded study time instead of a long card-by-card list.
- [x] Keep the existing safety rule: only cards in The Daughter (or its subdecks) with exactly one repetition and not already suspended qualify; one repetition indicates they were new before their first study.
- [x] Exclude cards with missing/invalid study timestamps from the suspension preview.
- [x] Re-check the exact study timestamp, repetition count, queue state, card identity, and deck immediately before suspension; skip any card that changed after preview.
- [ ] Verify the GitHub Actions unit tests and release build for the exact PR commit.
- [ ] User to review and merge; do not merge automatically.

## Current change — modern daily-goal details
- [x] Refresh the Today daily-goals presentation with compact goal panels, animated progress bars, and clearer completed/remaining details.
- [x] Show the reading target against pages logged today; show Anki's linked-card workload, kept progress, due debt, and tomorrow load in a compact hierarchy.
- [x] Preserve existing daily-goal settings, Anki refresh/suspension workflow, and all study-plan calculations.
- [ ] Run unit tests and verify the signed release APK for the exact PR commit.
- [ ] User to review and merge; do not merge automatically.

## Current change — binary Rapid Review and Tests daily goals
- [x] Treat Rapid Review and Tests as independent binary tasks (Done / Not yet), not page or question budgets.
- [x] Add separate persistent daily-log fields and Today indicators, shown only when each task is enabled in Settings.
- [x] Add Room migration 6 → 7 with false defaults; preserve existing logs and backup compatibility.
- [ ] Run unit tests and verify the signed release APK for the exact commit.
- [ ] User to review and merge; do not merge automatically.

## Current change — log and track the daily Anki compensation goal
- [x] Add a dedicated compensation-card count to the daily log when the Anki daily goal is enabled; reuse the existing persisted day-log Anki count field, so no Room schema migration is needed.
- [x] Show compensation as its own animated daily progress bar, separate from book-linked Anki progress, using the current live compensation target.
- [x] Validate the entered card count as a non-negative whole number and keep the existing study-plan and Anki snapshot calculations unchanged.
- [ ] Run unit tests and verify the signed release APK for the exact PR commit.
- [ ] Review the complete diff and open a PR; do not merge automatically.


## Current change — complete Anki compensation-pool accounting
- [x] Include every mapped book selected in Anki compensation settings; do not wait for a book to have been studied earlier in the current round.
- [x] Count the full selected card pool and credit both kept and suspended cards as completed; only cards that are neither kept nor suspended remain in the workload.
- [x] Keep current reading books excluded from compensation because their cards are handled by the page-linked tracker.
- [x] Show automatic pool progress and separate kept/suspended totals alongside the existing daily logged target.
- [ ] Run unit tests and verify the signed APK for the exact PR commit.
- [ ] Review the complete diff and open a PR; do not merge automatically.


## Current change — clarify the Today Anki refresh control
- [x] Move the refresh control directly under the shared ANKI heading, before either book-linked or compensation progress.
- [x] Label it as refreshing all Anki trackers and explain that one refresh updates both the current-book tracker and the selected compensation pool.
- [ ] Run build/tests and verify the APK for the exact PR commit.


## Current change — automatic Anki compensation daily achievement
- [x] Read each card's local AnkiDroid last-review timestamp when the provider supports it; count distinct selected compensation cards reviewed today.
- [x] Credit cards suspended through Round's confirmed suspension action on the day they are suspended, even when their first review was earlier.
- [x] Persist distinct card IDs per local calendar day so repeated refreshes cannot double-count achievement; exclude today's book-linked decks.
- [x] Replace the manual compensation achievement display with the automatic daily count; keep pool completion and daily achievement separate.
- [x] Remove the manual compensation-card input from the daily study log; retain the legacy stored field for compatibility with existing logs.
- [x] Refresh the card snapshot and daily achievement before showing the optional easy-card suspension confirmation.
- [x] Promote the Anki refresh action to a dedicated card immediately below the Today hero, separate from the daily-goal details.
- [x] Correct the launcher label from “Rounds” to the required app name “Round”; keep package ID and icon resources unchanged.
- [ ] Verify unit tests and the signed APK from the exact PR commit; confirm provider timestamp compatibility on the user's installed AnkiDroid version.


## Current change — Today dashboard, shared Anki refresh, and settings organization
- [x] Publish each refreshed Anki deck snapshot through shared observable local state, so Today refresh updates the Anki dashboard without another full scan.
- [x] Add a compact daily-goal status summary above the reading hero; retain the detailed goal breakdown under More.
- [x] Calculate tomorrow's compensation-card target from the latest log, tomorrow's planned book(s), and remaining reading days; retain the existing tomorrow page-linked Anki forecast.
- [x] Replace the Anki tab's configuration-heavy screen with a read-only deck-statistics dashboard; move deck selection, book mapping, display, and timer controls into Settings.
- [x] Add a dedicated Anki settings destination while preserving the existing local AnkiDroid provider and suspension-confirmation workflow.
- [ ] Run unit tests and the signed release APK build for this exact commit; inspect the full diff and verify dashboard statistics on-device.


## Current change — Anki due reviews as a daily objective
- [x] Add a separate, enabled-by-default daily goal for Anki reviews due today; automatically add it once to existing users' daily-goal preferences without overriding later user choices.
- [x] Capture only green review cards due today using AnkiDroid's read-only `is:due -is:learn` search; exclude the red learning queue.
- [x] Count completion only for baseline cards found by Anki's `rated:1 is:review` search, which excludes first-time learning cards while retaining review cards that enter relearning after an Again answer.
- [x] Update the baseline/progress on first Today visit when read permission is already granted, and on the existing Anki refresh action; do not prompt unexpectedly at app launch.
- [x] Keep all reads local and read-only; no Anki card, scheduling, Room schema, migration, or daily-log changes.
- [ ] Run unit tests and the signed release APK build for this exact commit; verify provider search compatibility on the user's installed AnkiDroid version.

## Current fix — compensation credit only for first-time study
- [x] A compensation-book card earns daily credit only if it was answered for the first time today (Anki `introduced:1`) and its last review is today; due reviews of already-studied cards no longer raise the compensation counter.
- [x] Fallback if `introduced:1` is unsupported: exclude cards in today's start-of-day due-review list.
- [x] One-time reset of today's stored compensation credit (rules version 2) so the old, inflated count disappears after installing.
- [x] Round-confirmed suspensions and newly suspended pool cards still earn credit.
- [ ] Verify on the phone: first-time cards count, due reviews do not; confirm `introduced:1` works on the installed AnkiDroid (otherwise the fallback is used).
- [ ] Run unit tests and verify the signed APK build for the exact PR commit; user to review and merge.

## Current fix — count only Anki's green review workload
- [x] Replace the broad `is:due` baseline with `is:due -is:learn`, matching the green review count rather than including red learning cards.
- [x] Replace broad `rated:1` completion/recovery with `rated:1 is:review`, excluding first-time learning cards while retaining review cards that lapse into relearning today.
- [x] Add a one-time query-version migration that invalidates the old inflated baseline and reconstructs today's target with the corrected searches.
- [x] Add unit tests showing late recovery excludes newly learning cards.
- [ ] Run unit tests and verify the signed release APK for the exact PR commit.
- [ ] User to review and merge; do not merge automatically.


## Current fix — Anki debt, compensation spill-over and carryover accounting
- [x] Book-linked Anki debt: cards reviewed and then suspended stay in the expected total as completed work; only never-reviewed suspended cards leave it. Previously debt was understated by the number of suspended-after-review cards.
- [x] Compensation daily target continues into the next selected book (in Settings order) when the first book has fewer cards left than today's share; the full daily share is always shown.
- [x] Carryover only comes from groups whose scheduled segments have all ended before the current segment; a group never carries its own unfinished pages and a group with a later segment is not treated as finished (manual A, B, A layouts).
- [x] Unit tests added for all three.
- [x] Today compensation subtitle shows the per-book allocation when a daily quota spills across selected books.
- [ ] Run unit tests and verify the signed APK build for the exact PR commit; user to review and merge.


## Current fix — pace chart integrity, unknown book warnings, and compensation split
- [x] Guard the cumulative study chart against day-zero/negative indexes when a pace round begins before the configured anchor.
- [x] Distribute each group's ahead/behind baseline across weighted reading capacity, including half-day mock exclusions.
- [x] Detect distinct unknown or misspelled book names in logs and show a warning; retain the existing Group B fallback so calculations are not silently reclassified.
- [x] Scope last-page history by round identity, preventing completed-round pages from leaking into dates outside every round.
- [x] Show the per-book card allocation in the Today compensation subtitle when the daily quota spans multiple books.
- [x] Add unit coverage for the day-zero guard, half-day baseline weighting, unmatched subjects, and out-of-round log scope.
- [ ] Run unit tests and verify the signed release APK from this exact commit; user to review and merge.

## Current change — preserve custom schedules, correct Anki learning identity, and classify parent-deck cards
- [x] Preserve the stored relative durations of unfinished rounds when the exam date changes; recalculation no longer silently substitutes the default ratio for a custom schedule.
- [x] Track new-learning card IDs from AnkiDroid so a card graduating at the same time as another enters learning does not cause premature timer credit. Retain the count-based compatibility fallback when the provider cannot expose card type.
- [x] Persist manual opt-outs for automatically completed mock exams and apply the same override to the Progress → Next exam readiness calculation.
- [x] Remove the Anki tab's recent study activity panel.
- [x] Put a direct AnkiDroid refresh action near the top of the main Anki tab, reusing the shared snapshot updater for dashboard, widget, and notification data.
- [x] Keep parent-deck cards in collection totals as a clearly labeled unassigned bucket instead of hiding them when subdecks exist.
- [x] Add a per-card assignment flow that lets the user choose a descendant subdeck; moving a card uses AnkiDroid's note-scoped card update and preserves its review history.
- [x] Keep the Today suspension confirmation focused on eligible cards only; do not list unrelated cards with more than one repetition.
- [x] Add regression tests for custom schedule proportions, simultaneous Anki learning/graduation, deck-focus identity aggregation, persistent exam-override calculation, and concrete Today book/page ranges.
- [x] No Room schema, migration, package ID, signing, or app-data changes.
- [ ] Run unit tests and the signed release APK build for the exact PR commit; verify the artifact and report any provider behavior that still requires on-device confirmation.
- [ ] User to review and merge; do not merge automatically.


## Follow-up — simplify the easy-card suspension preview
- [x] Remove the unrelated list of cards with more than one repetition from the Today confirmation dialog.
- [x] Keep the confirmation focused on the eligible one-repetition cards, grouped by deck with study-time summary; the actual suspension operation still revalidates eligibility immediately before writing.
- [x] Leave Anki dashboard progress metrics and parent-deck assignment workflow unchanged.
- [ ] Run unit tests and the signed release APK build for this exact commit; verify the artifact before asking the user to merge.


## Follow-up — expose parent-deck assignment when subdecks are selected
- [x] Discover unassigned parent-deck cards from the full Anki deck hierarchy, even when the user selected only individual subdecks for progress tracking.
- [x] Include direct parent-level cards once in the visible Anki progress totals as an unassigned bucket until moved to a subdeck.
- [x] Keep assignment destinations limited to descendants of the relevant parent deck; user chooses each card's destination.
- [ ] Run unit tests and signed release APK build for this exact commit; verify the artifact before asking the user to merge.


## Follow-up — make card assignment discoverable
- [x] Always show parent decks that contain subdecks in the Anki dashboard assignment area, regardless of which decks are selected for progress statistics or whether cached direct-card totals are positive.
- [x] Always expose the same parent-deck assignment entry in Anki settings; direct cards are read from AnkiDroid only when the user opens a parent deck.
- [x] Keep assignment per-card and user-directed; no automatic moves.
- [ ] Build and test this exact commit, then verify the APK artifact.


## Current change — Anki future review forecast and backlog
- [x] Add a collection-wide seven-day forecast using AnkiDroid's local card-search provider and Anki's own `prop:due=N` scheduler-day searches.
- [x] Count scheduled review and interday learning/relearning cards for each of the next seven days; exclude suspended and buried cards, and keep overdue cards out of future-day bars.
- [x] Show overdue reviews as a separate backlog number in the Anki tab.
- [x] Refresh and persist both forecast and backlog whenever the existing Today → Refresh Anki action runs; the Anki tab's own Refresh uses the same workflow.
- [x] Add model regression tests. No Room schema/migrations, card scheduling, card contents, package ID, signing, or existing user data are changed.
- [ ] Run the full Android unit-test suite and release APK build for this exact PR commit; verify the artifact and confirm the forecast provider queries on the installed AnkiDroid version.
- [ ] User to review and merge; do not merge automatically.



## Current fix — fixed Anki fraction and intensity goal tiles
- [x] Keep book-linked expected cards tied only to mapped cards and logged pages; suspension no longer reduces the expected total.
- [x] Count kept plus suspended cards as completed and show the fixed `done / expected` fraction.
- [x] Add today's page-linked card increment to the live progress model.
- [x] Replace daily goal status rows and detailed goal bars with animated intensity tiles.
- [x] Add regression coverage for never-reviewed suspensions and the 100-card / 100-page example.
- [ ] Run the full Android unit-test suite and signed release build for this exact commit; inspect the complete diff and verify the generated artifact.
- [x] Correct both tomorrow-load regression assertions: with 3,000 total cards, 800 done leaves 2,200; 1,100 done leaves 1,900.
- [ ] User to review and merge; do not merge automatically.


## PR 1 — read-only Anki rounds manager
- [x] Verify APK package ID `com.studytracker.residency`, version `2.5` / code 16, app label `Round`, launcher icon resources identical to the latest main APK, and signing certificate fingerprint identical to the latest main APK.
- [x] Apply review fixes: validate due-search results with a pure tested helper, block overlapping refreshes, extract tested group persistence helpers, and keep refresh work alive off-screen.
- [x] Add a Major/Minor assignment for the 27 direct subdecks under `The Daughter`, keyed by Anki deck ID and preserving Anki's exact deck names.
- [x] Default Pharmacology and Radiology to Major; default all others to Minor; mark Surgery 2 and Surgery 3 as not ready yet.
- [x] Add Major/Minor collection summaries and per-deck totals, suspended, new, learning, review, due-today, and suspended percentage.
- [x] Add a display-only Round 1–4 selector; persist it in SharedPreferences without changing Anki.
- [x] Read the AnkiDroid provider on a background dispatcher and cache the snapshot in SharedPreferences; refresh only when requested.
- [x] Keep all new settings and cached results in SharedPreferences. Room schema/version, package ID, app version, signing, and AnkiDroid collection are unchanged.
- [x] Add pure counting-logic unit tests.
- [x] Document public API feasibility and phone testing steps in the pull request description.
- [x] GitHub Actions run 759 passed `testDebugUnitTest`, `testReleaseUnitTest`, and `assembleRelease` for code commit `d7f5459c7d23b9eb33f69059b6286b6dfaa75392`; signed APK artifact `Rounds-v2.5-apk` (artifact ID `16679472120`) was verified against latest `main` (manifest, resources, all 96 `res/` entries, and signing certificate match).
- [ ] User to review and merge; do not merge automatically.


## UI simplification (not yet device-verified)
- [x] Simplify Today, Progress, Settings, Anki and Log presentation while retaining current study-plan and Anki calculation paths.
- [x] Collapse round reports, book position, group details, advanced group-segment and pace controls, and the backup reset action.
- [x] Move next-exam readiness above the study timeline; retain all underlying progress calculations.
- [x] Add optional Today display switches and collapsed secondary controls; no Room schema, migration, package ID or signing changes.
- [ ] Run GitHub Actions unit tests and release build for this exact commit; inspect the APK artifact before delivery.
- [ ] User to test the pull request APK and approve merge; do not merge automatically.
