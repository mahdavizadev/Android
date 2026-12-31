# MCQ Books: design upgrade (branch mcq-books/design-2027)

## Status
- [x] 1. Setup and feature list (green build at 9e2feb1; next: step 2)
- [x] 2. Back up exam data (1.15.0, green build 9b6cf65; next: step 3)
- [x] 3. Fonts (1.16.0, green build d4ea357; next: step 4)
- [x] 4. Colors (1.17.0, green build e3c64ac; next: step 5)
- [x] 5. Icons and shared parts (1.18.0, green build run 379. Empty states and one main button per screen come with steps 7-10. Spoken descriptions and 48dp of old controls not fully checked: check in step 14; next: step 6)
- [x] 6. Bottom tabs (code done, 1.19.0: ui/AppRoot.kt has a Screen back stack; tabs show only on the four tab roots; Exams and Facts buttons and the Exams "Library" back button are replaced by the tabs; add PDF and book list are on Books. Green build run 380; next: step 7)
- [x] 7. Today screen (code done, 1.20.0: ring, one main button, continue studying, rows; Fewer / More / Skip book / Rebuild are in "Adjust today"; TodayViewModel. Green build run 382; 1.20.1 makes it compact after a phone screenshot; next: step 8)
- [x] 8. Books and chapters (code done, 1.21.0: Books totals line, search, filter and sort row, book rows with a menu for Rename; list logic in ui/library/LibraryList.kt; chapter summary header and rows; study options have All / Starred / Not seen / order, the rest under More options, last choice remembered. Green build run 384. Not checked on a phone; next: step 9)
- [x] 9. Question screen (code done, 1.22.0: header, one card, text direction, Show answer always in the bar, end summary with Practise wrong ones / Next chapter, "next after right answer" setting. Green build run 385. Not checked on a phone; next: step 10)
- [x] 10. Exams (1.23.0: clock-based timer, Pause and exit, screen stays on, number grid, study-style question design, grouped build screen, one main button. Green build run 387. Not checked on a phone. If Android kills the app during a timed exam, time after that is not counted; next: step 11)
- [x] 11. Tidy the Facts code (1.24.0: reader split into ViewModel, UI state, frame/actions and view files; no test changed; green build run 388, run 387 was the before run. Old FactsScreen.kt kept: owner has not agreed to delete it. Only it has: Today page-range review, By drug, Easy to forget, Pathology, Forgot marks, table-name search, type and Mine search filters, topic-done review, type/stars/drugs when editing. Next: step 12)
- [x] 12. Facts look (1.25.0, green build run 390 on 74bb726, incl. unit and emulator tests. Not checked on a phone. Same PDF sample: phone font 13 pages (lines 11, tables 2); Vazirmatn or Estedad 17 pages (lines 15, tables 2). Owner to decide if the PDF should be tighter; next: step 13)
- [x] 13. Settings, plan and repair screens (1.26.0, green build run 397. Not checked on a phone; next: step 14)
  - Part 1 done (green build run 392, still 1.25.0): Settings groups (Appearance with color circles, Studying, Backup, Tools, About);
    Plan settings, calendar and stats use the same top bar, cards and switch rows; arrow icons for Up / Down / Top; their text is in
    res/values/strings_settings.xml (weekday names are still in code).
  - Part 2 (green build 393): chapter map, Markdown counts, add question (Settings), editor add / edit and AI import are full
    screens with numbered steps; clearer messages for import, backup, export, PDF, rename, star and editor save.
  - Part 3 (green build 394): plain Text("...") moved to res/values/strings_text.xml, wording unchanged.
  - Part 4: screen text with numbers or names, labels and Facts messages moved to strings_values*.xml.
  - Still in code (English): messages made in view models, data and importer code, AI prompts, theme and weekday names,
    a few short built-up labels. Editor screens already use the shared parts.
- [x] 14. Final check and merge (merged into main on 30 Dec; old patch files are in archive/. The owner still has to make the repo private and check on a phone)
  - Code check done (1.26.2): compared screen text with 1.14.0, no feature found missing (not checked by tapping on a phone).
    App ID and signing unchanged, version code higher, no database change, no destructive migration. All unit tests run in CI.
    "Studied" mark in Facts raised to 48dp. main has no commits of its own, so the merge has no conflicts.
  - Owner asked for step 14 and the merge. Still to check on a phone (themes light and dark, font 150%, Persian and English, small phone, tablet,
    update over the current app), none of it checked yet.

## Phone test list (give this to me when all steps are done)
Export progress and back up Facts and exams first. Add to this list after every step.
- Step 2: Settings > Back up exams, then Restore exams; nothing newer is lost.
- Steps 3-4: change font and each color theme, in light and dark.
- Steps 6-7: all four tabs, Back button, Today ring, Adjust today.
- Step 8: first books visible without scrolling; Rename in the book menu; study options.
- Step 9: Persian and English option direction; end-of-chapter summary.
- Step 10: start a timed exam, lock the phone for 2 minutes, unlock: the timer dropped by 2 minutes.
  Pause and exit, wait, reopen: the timer did not move. The screen stays on.
  Question number button: grid shows answered, blank, flagged; tap a number to jump.
  Submit shows blank and flagged counts. Results: score, per subject, filters, star, zoom.
  New exam screen: Quick exam, One subject, All subjects. Persian, English and table questions.
  Change text size in Settings: exam text follows it.
- Step 11: Facts must look and act as before. Books, chapters, Done and Undo, Continue, search and jump back,
  tables, Focus, Hide, Menu actions, import, backup, restore, PDF page count and save.

- Step 12: bottom bar (Search, Tables, 70, Focus, Menu), Round chip at top, menu groups, studied mark / star / 70 / Hard,
  table headers and shading, save a PDF and compare its page count with an old one.
- Step 13 part 1: every Settings control and backup button; color circles; Plan settings save and cancel, move books;
  exam calendar add / edit / delete; stats.
- Step 13 parts 2-3: add a PDF with a chapter map; Markdown import; add a question from Settings and in the editor;
  AI question import; keyboard does not cover the fields.
- 1.27.0: Settings > How to use the app (owner's request, 30 Dec): open each topic and check the text fits.

## Nothing-removed list
Check this after every step. A button may move; it must not disappear.
Written from the code (version 1.14.0), not checked on a phone.

### Library
- [ ] Exams, Facts, Search questions, Settings
- [ ] Add book: PDF; folder of page pictures; folder made on a PC; Markdown / extractor output (.md, ZIP, questions_answers.json, Anki TXT)
- [ ] Today card: done and left; New, Mistakes, Review counts; Start / Continue / Done for today; Fewer; More; Skip book (menu per book); Rebuild; next exam / calendar row; Plan settings; Stats
- [ ] Continue studying card
- [ ] Totals: books, never seen, percent, starred
- [ ] Search books, clear search; sort: name A-Z, Z-A, most questions, most progress, least progress
- [ ] Filters: All, In progress, Completed, Starred
- [ ] Book card: open; rename; chapters, percent, never seen, starred
- [ ] Empty library text; interrupted import: Resume, Dismiss; import progress and result

### Adding a book
- [ ] Expected chapter counts: chapters, questions per chapter, Continue, Skip
- [ ] Chapter map: copy AI prompt, paste JSON, preview, edit name / start page / end page / expected count, back to JSON, skip map, confirm and extract, cancel
- [ ] Cutting card: Cancel; done: Open book, copy fix prompt, Dismiss; failed: show / hide details, Dismiss
- [ ] Notification: progress, Cancel, tap to open

### Question search
- [ ] Search box and result count; result: Open book, Recover from source; Close

### Chapter list
- [ ] Back; study whole book; start next round (with confirm)
- [ ] Long-press to select chapters; Study selected; Cancel selection
- [ ] Book menu: edit questions (text books); add PDF pages; cut pages again; clear all stars; verify extracted questions; delete book
- [ ] Chapter: tap to study options; menu: Study, Browse, Fix this chapter or Expected count, Clear stars
- [ ] Chapters below expected count list; expected count dialog: Save, clear, Cancel
- [ ] Round, never seen, starred done, verified, to check, without answer labels

### Study options sheet
- [ ] Starred, Not seen, Random 1:N (choose N); in order / shuffled
- [ ] More filters: leave out done this round; fixed groups and which group (odd, even, n/N); starred only; not seen only
- [ ] Star history: All, Current, Ever, Never, Removed, Repeated, In round, Up to round only; round chips; sort: book order, fewest stars, most stars
- [ ] Show chapters (done per chapter); Start new; Resume

### Question screen (also used by the daily plan)
- [ ] Back; progress ring; position; round or plan reason, chapter, stars left
- [ ] Menu: jump to number; set / correct answer; copy question id; remove "not a question" (with Undo)
- [ ] Previous, Star / Unstar, Show answer, Next; swipe between questions
- [ ] Wrong, I guessed, Right; tap an option to answer
- [ ] Image questions: pinch and double-tap zoom; missing image text; check crop, missing answer, check options warnings
- [ ] Keep screen on; vibration; empty session message

### Browse chapter
- [ ] Question grid: tap to study, star on each, seen mark
- [ ] Long-press to select; clear selection; remove selected

### Question editor and book verification
- [ ] Chapters, then questions: Edit, Delete (renumber option), insert before / after
- [ ] New question; import AI JSON; copy AI question prompt; correct answer menu
- [ ] Verification: select all, accept, reject, edit a question

### Fix chapter and page viewer
- [ ] Set total and "verified"; open pages; filters All / Flagged / No answer
- [ ] Question: show on page, remove, swipe to remove, Undo, zoom, choose / change / clear answer
- [ ] Removed section: Restore, Delete for good
- [ ] Pages: previous, next, go to page, legend, zoom
- [ ] Add question: mark question, mark answer or choose letter, check, Redo, Back, Skip, Save
- [ ] Book without pages: Add the PDF, Dismiss error

### Exams
- [ ] Back to Library; import question banks; import ready-made exams
- [ ] Quick exam: mixed by size; review mistakes; one subject in parts; one for every subject
- [ ] Build: name, timer, topic filter, count per subject, all N as one exam, one exam for every subject, reset used, Create
- [ ] Clear question banks; list of questions without answer
- [ ] Tabs: comprehensive, single subject; groups In progress / Not started / Done; unused per subject
- [ ] Exam row: open, Delete, Retake
- [ ] Taking: Exit, timer, question list (answered, blank, flagged), choose answer, Flag, Previous, Next, Submit, star in a book, zoom picture
- [ ] Results: score, per subject, retake wrong, filters All / Wrong / Blank / Right, star, zoom

### Today plan screens
- [ ] Calendar: Back, Add, edit, delete, mark exam done, rounds with last day
- [ ] Settings: Cancel, Save; per day or finish date; review percent; Mistakes / Starred / Old weights; All / Odd / Even; starred only; finish the chapter; books at once; order; rest days; light days; exam date; books Up / Down / Top, chapters, share
- [ ] Stats: finish estimate, old starred waiting, mistakes per book, leech list

### Settings
- [ ] Theme: System, Light, Dark; 9 color themes; AMOLED black; question text size; font (Vazirmatn, Estedad, Phone); dynamic color
- [ ] Keep screen on; haptics
- [ ] Export progress and corrections; Import progress
- [ ] Back up exams; Restore exams
- [ ] Copy photo-transcription prompt; add a recovered question (book, chapter, after number, AI JSON)
- [ ] About and version

### Facts
- [ ] Back; round chips and next round; Continue
- [ ] Book list; chapter list; long-press chapter: mark all studied / unread
- [ ] Review tables: one book or all books
- [ ] Bar: Hide / Show, Search, Tables, 70 (book sizes), Focus, Menu
- [ ] Chapter: Previous, Done / undo (snackbar Undo), Next; hidden items per topic
- [ ] Line or cell: studied mark, 70, stars, long-press menu (Mark / Clear Hard, Mark studied, Studied up to here, Unmark from here, add / remove 70, Edit, Delete)
- [ ] Table: add all to 70; picture zoom
- [ ] Search: text, book, In 70 / Not in 70 / Hard / Hard not in 70, stars, No # / #1 / #2+, open result; remove shown from 70 (include table rows)
- [ ] Menu: round; text size A- / A+; import (with conflict list: keep mine / use file); backup all; restore; export Final 70; book sizes (PAGES.txt); print / save PDF; add fact; add table row; deleted list with Restore; copy crash report
- [ ] Print: PDF text size, join books, Final 70 / Tables / both, page counts, Save PDF

## 1.28.0 (owner's request, 30 Dec): one-tap continue
- Book screen: "Resume questions" at the bottom (hidden when the last session is all answered or from an older round).
- Today: "Resume" button on the Continue studying card; Back returns to the book.
- Facts: the small Continue button is now a large "Continue reading" button at the top of the book list and inside a book.

## 1.29.0: bug report of 30 Dec (18 items; items 1-18 numbered as in that report)
- Done: 1-4 (cut again keeps user pictures; chosen answers kept and exported; progress file never replaces
  local text edits, plan or calendar; renamed books are found again on import).
- Left: 5-18.

## 1.29.1: slow PDF page count
- Done: one font instance per weight; the PDF is made once (Save copies it); a new option stops the old count;
  pictures are read only for facts that have one.
- Left: report items 5-18.
- Next: owner times Print on the phone; then items 9 and 5.

## 1.29.2: empty (0 MB) PDF
- Done: Save never writes from the empty on-screen list after a rebuild; a failed save removes the empty file.
- Next: owner saves a PDF on the phone and opens it; then report items 9 and 5.

## 1.29.3: exam pictures (report item 9)
- Done: 9 (same picture name in two banks, or in a restored backup, no longer mixes pictures).
  Pictures already replaced come back when that bank ZIP is imported again.
- Left: 5-8, 10-18. Next: 5.

## 1.29.4: added questions in the progress file (report item 5)
- Done: 5 (hand-added, recovered and exam-starred questions are exported with their pictures and recreated on load).
- Left: 6-8, 10-18. Next: 7.

## 1.29.5: editing exam-starred questions in text books (report item 7)
- Done: 7. The editor shows the exam's own option numbers (1-4) and keeps the answer. Questions already saved empty get
  their options, answer and pictures back from the exam bank when the editor opens (if the bank still has them).
  Importing the book again no longer replaces them; the progress file keeps their pictures.
- Left: 6, 8, 10-18. Next: 18.

## 1.29.6: Facts search letters (report item 18)
- Done: 18. Facts search treats Arabic ي ك like Persian ی ک (also ignores half-spaces and vowel marks, and matches
  Persian and English digits).
- Left: 6, 8, 10-17. Next: 6.

## 1.29.7: check-screen edits (report item 6)
- Done: 6. On "Verify extracted questions", Edit is kept when the book is imported again (also editor edits of TXT
  books), and Accept keeps the warning away after import or "Cut again". Accept marks are not in the progress file.
  Edits made on that screen before 1.29.7 are only kept after they are saved again.
- Left: 8, 10-17. Next: 8.

## 1.29.8: a new chapter opened the last chapter's questions (owner's report, 31 Dec)
- Fixed: after studying, the study options of the next chapter tapped could still hold the choice of the chapter before.
  Found by reading the code; not checked on a phone.
- Left: 8, 10-17.

## 1.29.9: round number on the question screen (report item 13)
- Done: 13. The line above a question shows the real round. The daily plan line has no round number.
- Left: 8, 10-12, 14-17.

## 1.29.10: daily plan after the finish date (report item 14)
- Done: 14. When the finish date has passed, a day has the "questions a day" number again (100 if never changed),
  not all new questions. A list already made today changes after "Rebuild today".
- Left: 8, 10-12, 15-17. The owner asked for 8, 11, 12 and 16 next (10, 15 and 17 not asked for).

## 1.29.11: "Clear question banks" keeps done questions (report item 8)
- Done: 8. Done questions stay marked as done; "Reset used" still frees them. Questions forgotten by an earlier
  clear are not brought back.

## 1.29.12: added questions in text books (report item 11)
- Done: 11. A question added by search recovery or AI (Settings) gets its real number. A missing number takes it;
  if the number is taken, only the cards up to the next missing number move up and are redrawn.
- Left: 10, 12, 15-17. Next: 12.

## 1.29.13: text book card numbers (report item 12)
- Done: 12. Text books keep the numbers printed on their cards (missing numbers stay missing); the card shows the
  same number as Jump and Odd/Even. A one-time fix at the first start gives existing books those numbers back and
  moves older recovered questions from the chapter start to their place. No database schema change.
- Left: 10, 15-17. Next: 16.

## 1.29.14: questions starred from exams (report item 16)
- Done: 16. They show as text with options you can tap, with their pictures. A star from an older version that is only
  a picture is turned into text from the exam bank when it is opened; without the bank it stays a picture.
- Left: 10, 15, 17 (not asked for).
- Noticed, not fixed: questions added by search recovery or AI from Settings still show as pictures.
