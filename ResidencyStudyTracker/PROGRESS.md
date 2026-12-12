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


## Current change — Today-based Anki timer controls
- [x] Move timer start/stop control to the Today tab; it uses the saved Anki timer configuration.
- [x] Keep Anki progress and Refresh at the top of the Anki tab.
- [x] Move the timer settings entry to the bottom of the Anki tab.
- [x] Open timer configuration on its own screen instead of expanding the controls inline.
- [ ] Run GitHub Actions tests and signed release APK build; user to review/merge the PR and install the signed release.


## Current change — compact Anki suspension preview
- [x] Remove the Recent study activity panel from the Anki tab.
- [x] Make Refresh update Anki progress and then show a compact preview before any suspension.
- [x] Preview the candidate count, unique deck name(s), whether any candidate has more than one repetition, and the first-to-last review time in HH:mm format.
- [x] Restrict candidates to The Daughter deck and its subdecks, recently Easy-rated within a rolling 12-hour window; re-check deck, reps, review timestamp, and suspension state immediately before writing.
- [ ] Run GitHub Actions tests and signed release APK build; user to review/merge the pull request and install the signed release.
