# Chat E: fix tools

## Done
- `ChapterManagerScreen(bookId, chapter, onBack, onOpenPage)`: live counter header (Detected / In the book, status colours + icon + text, tap to edit the total and to toggle "verified"), filter chips (All / Flagged / No answer with counts), question cards (number badge, flag chips, answer chip, large image on a white card, page button, trash), own swipe-to-remove with Undo snackbar, collapsed "Removed (n)" section with Restore, "Added by you" badge + Delete for good (confirmation) for manual questions, four letter chips to set or change an answer, tap-to-zoom full-screen image (reuses `ZoomableColumn` and `BookImage`).
- `PageViewerScreen(bookId, startPage, onBack)`: real page from `engine.openPages` (rendered at 2000 px wide), pinch/pan, boxes from `library.questionsOnPage` (green solid / amber + "!" / red dashed + "×", each with its number), chapter name, prev/next/jump, FAB "Add question" with the 3 steps (draw box with corner handles + move, optional answer box or letter chips or skip, preview with spinner then Save/Redo). Save calls `library.addManualQuestion` and shows "Added as question N in chapter C. Later numbers moved by one."
- No source: friendly panel with "Add the PDF" (OpenDocument picker, application/pdf) calling `engine.attachPdf`, shows `EngineState.Running` progress and failures, reloads the pages when the engine finishes.
- ViewModels: `ChapterManagerViewModel`, `PageViewerViewModel` (AndroidViewModel, `McqApp.library` / `McqApp.engine`), created with `viewModel(key=...)` from Compose.

## Assumptions
- `MaterialTheme.status` is imported as `com.mcqbooks.study.ui.theme.status` and has `success/onSuccess/successContainer/onSuccessContainer`, same for `warning` and `danger`. `Dimens` is `com.mcqbooks.study.ui.theme.Dimens`.
- `QuestionRow.imagePath`, `ManualCut.imagePath` and `answerImagePath` are relative to `filesDir/library/<dirName>/`.
- `library.questions(bookId, chapter, true)` returns removed rows too (the manager splits them itself).
- `engine.cutManual` may overwrite the file of an existing manual question with the same id. I detect this (same id already on the page) and block Save with a message; the overwritten picture cannot be restored from here.
- `engine.attachPdf` reports through `engine.state` (Running, then Finished or Idle). Failed shows the last 400 characters of the log.
- Answer letters are the strings `fix_letter_1..4` = الف، ب، ج، د (translatable=false). Change them there if the extractor uses other labels.

## Deviations
- Haptic ticks are not wired: the haptics setting API is not in the contract. A one-line hook can be added when F exposes it.
- Own swipe gesture instead of `SwipeToDismissBox` (avoids API risk). The trash button does the same.
- Own back icon `ic_fix_back` (no dependency on common code). Reuses only `BookImage` and `ZoomableColumn` from `ui.study`.
- Unsaved cut pictures (Redo, Cancel, leaving the screen) are deleted from the book folder.

## Double-check
- Build: `viewModel<...>(key=...)` on `AndroidViewModel` classes that are `internal` (public JVM constructor, should be fine).
- Drawing a rectangle on a phone: corner grab radius 36dp; with a box present, dragging inside moves it, dragging outside draws a new one.
- Page numbers in PageViewer are 0-based in `onOpenPage` / `startPage`, shown 1-based.
- Chapter 0 shows "Before chapter 1".
