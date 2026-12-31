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

## 1.7.0 (27 Dec 2026) - review fixes
- A tap only adds a studied mark; removing needs long press and confirm. "Studied up to here".
- Search: book, star, "Not in 70" and "No # mark" filters; tap opens the line. Final 70 JSON export and import conflict list are back.
- Top bar wraps; Done and "Add all to 70" are switches; Deleted list with Restore.
- Same tap on table cells; "70" button; Hide in whole-book tables; "Review tables" step.
- Book sizes from PAGES.txt (Menu); hidden text shows as blanks; fewer database reloads.
- No database schema change.

## 1.9.0: exam banks and custom exams (29 Dec 2026)
- Library > Exams. Import ZIPs (bank.json + images/) as question banks or as ready-made exams.
- Data lives in files/exams (questions.json, state.json, images); mcq.db and its schema are unchanged.
- Submitted questions are not selected again; open exams reserve theirs; reset per subject.
- Score = (correct - wrong/3) / total * 100.
- Not yet: exam data is not part of the app's progress backup.

## 1.10.0: star from exams
- ☆ in an exam and in results asks which book each time; the question is copied into that book's "From exams" chapter (999) as starred. Existing rows are not renumbered; no schema change.

## 1.11.0: fast single-subject exams
- Build screen: "All N as one exam" per subject (follows the topic filter) and "One exam for every subject". Unused questions only.
- ⚡ Quick exam (Exams screen): proportional mix (20/50/100), single-subject in optional parts, and a review of last-attempt mistakes.

## 1.13.0: exam groups and result filters (30 Dec 2026)
- Branch `mcq-books/exam-groups-2026-12-30`, from the daily plan branch.
- Exams: tabs جامع (ready-made or more than one subject) and Single subject; In progress / Not started / Done. Results: All / Wrong / Blank / Right. Exam data format unchanged.
- Not tested on a phone.
- Next: the user wants an exam planner. Wait for their description before designing it.

## 1.13.1: daily plan shows done and left (30 Dec 2026)
- Exam planner: user sent a calendar (exam 9 Ordibehesht 1406, 5 rounds, 18 exams, 10 of them جامع). Claude proposed dates; wait for the user's OK before building.

## 1.13.2: clear question banks (30 Dec 2026)
- Exams > "Clear question banks". Keeps started, finished and ready-made exams with their questions.
- Planner: the user will send the dates; wait for them.

## 1.14.0: exam calendar (30 Dec 2026)
- data/plan/ExamCalendar.kt, ui/plan/ExamCalendarScreen.kt; stored in plan_meta "calendar", included in progress backup. Next exam is one line on the Today card.
- Not tested on a phone.

## 1.15.0: exam backup (30 Dec 2026)
- Branch `mcq-books/design-2027`. Settings > Back up exams / Restore exams (one ZIP from files/exams).
- Restore merges: it never replaces submitted or newer exam work. state.json is saved on a background thread.
- Test: ExamBackupTest. Not tested on a phone.

## 1.16.0: fonts (30 Dec 2026)
- Vazirmatn (default), Estedad, Phone default (Settings > Font). One type scale in ui/theme. PDF fonts not changed (step 12). Not tested on a phone.

## 1.17.0: colors (30 Dec 2026)
- ui/theme/Palette.kt sets all color roles. New dark accents; Amber light is #9A5800. Wallpaper colors are off unless the user turned them on. ContrastTest checks 4.5:1. Not tested on a phone.

## 1.18.0: icons and shared parts (30 Dec 2026)
- Material Symbols Rounded; shared parts in ui/common/Parts.kt. Not tested on a phone.

## 1.21.0: books and chapters (30 Dec 2026)
- Step 8 of the design plan. Tests added: LibraryListTest, AllChoiceTest. Green build run 384. Not checked on a phone.

## 1.22.0: question screen (30 Dec 2026)
- Step 9 of the design plan. Practice runs never change saved results. Test added: StudyRulesTest. Green build run 385. Not checked on a phone.

## 1.29.17: algorithms at the end of the PDF (31 Dec 2026)
- Print / Save PDF has "Algorithms together at the end" (off by default). #alg lines move (not copy) to a last section in book order. Not tested on a phone.
