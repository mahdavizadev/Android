# Chat F: study, browse, settings

## Done
- Settings.kt: `amoled` (default false), `dynamicColor` (default true), `setAmoled`, `setDynamicColor`. SettingsViewModel exposes them.
- Study: full-bleed pager on a dark/paper background, book images always on white. Thin animated progress line + quiet "n / N" counter (always visible). Back, star and overflow fade away after 4 s or when zoomed; a single tap on the page brings them back. Floating bottom bar: Previous, Show/Hide answer, Next. The answer slides in below the question. Overflow: Jump to number (dialog), Copy question id, "This isn't a question: remove" (setRemoved, Undo snackbar, moves on; Undo restores and scrolls back to it).
- Removed ids in a saved session are skipped (StudyViewModel filters them; start index is moved to the next visible question).
- Browse: adaptive grid, hero card with animated count, numbered badge (check icon when seen), star toggle, long-press selects, tap adds, bin removes with Undo. BackHandler clears the selection.
- Settings: grouped 28dp cards: Appearance (System/Light/Dark chips, AMOLED, Dynamic colour only on Android 12+), Study (keep screen on, haptics), Data (export/import, same calls as before), About.
- New small file ui/study/StudyHaptics.kt (rememberTick / rememberThump, respect the haptics setting). ZoomableColumn got an optional `onTap`.
- Strings only in strings_study.xml (study_*); a few existing keys are reused (back, cancel, show_answer, previous, next, star, unstar, position, question_label, check_crop, missing_image, no_answer, session_empty, empty_chapter, chapter, settings_title, theme_note). Icons: ic_study_*.xml.

## Assumptions
- `QuestionEntity` has `removed: Boolean` after the v3 migration (contract column name). Used in StudyViewModel and BrowseScreen.
- `Dimens` is in package `com.mcqbooks.study.ui.theme`. No other D symbol is used.
- `McqApp.library` exists as in the contract. BrowseScreen reaches it through `context.applicationContext as McqApp` because BookViewModel is read only.
- BookViewModel.openAt / buildSession may still put removed ids in a session; the study screen skips them.
- Chat D must read `settings.amoled` and `settings.dynamicColor` and pass them to McqTheme.

## Double-check
- `combinedClickable` and `Modifier.animateItem()` (stable in the pinned Compose; `@OptIn(ExperimentalFoundationApi)` is set on the cell anyway).
- `colorScheme.surfaceContainer*` roles exist in the pinned Material 3.
- Browse hides removed questions; restoring them is chat E's chapter manager.
- BookImage.kt is unchanged (not delivered).
