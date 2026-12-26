# Chat D notes

## Done
- Theme: McqTheme(darkTheme, amoled, dynamicColor), Dimens, MaterialTheme.status (StatusColors), rose accent, warm paper light mode, tonal containers, 28dp shapes. ThemeMode.isDark() kept.
- Library: add-book bottom sheet (PDF, picture folder, PC folder), engine progress/result/failure card (EngineCard, public), book cards with animated totals, verified-chapter pill, import card kept.
- Chapter list: hero card (whole book + one primary action), chapter cards with found/in-book counter and status pill (icon + text), flagged / no-answer pills, overflow per chapter (Study, Browse, Fix this chapter, new round, clear stars), long-press multi-select, book menu (add PDF / cut again, new round, clear stars, delete).
- SessionSheet restyled, same signature. AppRoot adds ChapterManagerScreen and PageViewerScreen. MainActivity passes amoled and dynamicColor.
- Common.kt keeps KeepScreenOn, BackButton, SwitchRow; adds StatusPill, SoftProgress, rememberAnimatedInt, rememberTick.

## Assumptions (from the contract)
- QuestionEntity has `removed: Boolean` (DB v3). BookViewModel.data and all sessions filter removed rows out.
- app.library (LibraryRepository) and app.engine (ExtractionEngine) exist in McqApp; Settings has amoled and dynamicColor flows.
- library.chapters(bookId) returns one ChapterSummary per chapter that has questions, including chapter 0 if present.
- engine.recut / attachPdf / addPdf / addPictureFolder may be called from the main thread.
- Chapter 0 is shown as "Before chapter 1".

## Deviations
- LibraryViewModel.books (BookSummary) kept; screen uses new libraryBooks (LibraryBook).
- BookViewModel.deleteBook now calls library.deleteBook (after clearing session rows).
- ChapterListScreen got a new defaulted parameter onManage.
- Dynamic colour (default on, API 31+) replaces the rose accent; switch it off in settings for the rose theme.
- colors.xml / themes.xml: added mcq_window as window background (light and night).

## Double-check
- `Modifier.animateItem` is not used; `combinedClickable` still needs the existing @OptIn.
- HapticFeedbackType.TextHandleMove exists in the pinned Compose.
- Persian text direction: book names use TextDirection.Content.
- Strings: only strings_ui.xml (ui_ keys); baseline strings.xml keys reused.
