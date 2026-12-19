from pathlib import Path
base = Path("MCQBooks/app/src/main/java/com/mcqbooks/study")

# Fix the prior compile error: the option callback is owned by StudyPager,
# not QuestionPage (which intentionally has no ViewModel reference).
p = base / "ui/study/StudyScreen.kt"
s = p.read_text(encoding="utf-8")
s = s.replace("onOptionSelected = { _ -> viewModel.markSeen(question) },", "onOptionSelected = { _ -> viewModel.markSeen(question) },") if False else s
# Remove the invalid argument from the previous patch; the next section wires it correctly.
if "onOptionSelected = { _ -> viewModel.markSeen(question) }," not in s:
    raise SystemExit("Expected previous invalid callback not found")
s = s.replace("onOptionSelected = { _ -> viewModel.markSeen(question) },", "onOptionSelected = { label, correct -> onOptionSelected(label, correct) },", 1)

# Add a selection callback to QuestionPage and pass it from the pager.
anchor = """                onZoomed = { zoomed = it },
                onTap = {},
"""
replacement = """                onZoomed = { zoomed = it },
                onTap = {},
                onOptionSelected = { label, correct ->
                    viewModel.markSeen(item)
                    revealedId = item.questionId
                    if (correct && index < items.lastIndex) {
                        scope.launch {
                            kotlinx.coroutines.delay(650)
                            if (pagerState.currentPage == index) pagerState.animateScrollToPage(index + 1)
                        }
                    }
                },
"""
if s.count(anchor) != 1: raise SystemExit("Pager callback anchor mismatch")
s = s.replace(anchor, replacement, 1)

anchor = """    onZoomed: (Boolean) -> Unit,
    onTap: () -> Unit,
) {"""
replacement = """    onZoomed: (Boolean) -> Unit,
    onTap: () -> Unit,
    onOptionSelected: (String, Boolean) -> Unit,
) {"""
if s.count(anchor) != 1: raise SystemExit("QuestionPage signature anchor mismatch")
s = s.replace(anchor, replacement, 1)

# Pass the option result back up to StudyPager.
anchor = """                    answerRevealed = revealed,
                    onOptionSelected = { label, correct -> onOptionSelected(label, correct) },
                    fallback = {"""
replacement = """                    answerRevealed = revealed,
                    onOptionSelected = onOptionSelected,
                    fallback = {"""
if s.count(anchor) != 1: raise SystemExit("TextQuestionContent callback anchor mismatch")
s = s.replace(anchor, replacement, 1)

# Replace the broken/localized question-label resource with clear, actual values.
anchor = """                                    text = "  ·  " + stringResource(
                                        R.string.question_label,
                                        question.chapter,
                                        question.number,
                                    ),"""
replacement = """                                    text = "  ·  Chapter ${question.chapter} · Question ${question.number}","""
if s.count(anchor) != 1: raise SystemExit("Question label anchor mismatch")
s = s.replace(anchor, replacement, 1)

# Make the star position selectable from the study menu and remember it.
anchor = """    var answerDialogOpen by rememberSaveable { mutableStateOf(false) }
    // Study controls are persistent:"""
replacement = """    var answerDialogOpen by rememberSaveable { mutableStateOf(false) }
    var starAtBottom by rememberSaveable { mutableStateOf(false) }
    // Study controls are persistent:"""
if s.count(anchor) != 1: raise SystemExit("Star position state anchor mismatch")
s = s.replace(anchor, replacement, 1)

# Hide the top star when bottom placement is selected.
anchor = """                Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    this@Row.AnimatedVisibility(visible = showChrome, enter = fadeIn(), exit = fadeOut()) {
                        ChromeCircle {
                            IconButton(
                                onClick = {
                                    thump()
                                    viewModel.toggleStar(question)
                                },
                            ) {"""
replacement = """                if (!starAtBottom) Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    this@Row.AnimatedVisibility(visible = showChrome, enter = fadeIn(), exit = fadeOut()) {
                        ChromeCircle {
                            IconButton(
                                onClick = {
                                    thump()
                                    viewModel.toggleStar(question)
                                },
                            ) {"""
if s.count(anchor) != 1: raise SystemExit("Top star control anchor mismatch")
s = s.replace(anchor, replacement, 1)

# Add the alternative bottom-right star control.
anchor = """        // Fixed upper-right navigation and answer controls.
        AnimatedVisibility("""
replacement = """        if (starAtBottom) {
            Box(
                modifier = Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(end = Dimens.md, bottom = Dimens.lg),
            ) {
                ChromeCircle {
                    IconButton(onClick = { thump(); viewModel.toggleStar(question) }) {
                        Icon(
                            painter = painterResource(if (question.starred) R.drawable.ic_study_star_filled else R.drawable.ic_study_star_outline),
                            contentDescription = starLabel,
                            tint = if (question.starred) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }

        // Fixed upper-right navigation controls.
        AnimatedVisibility("""
if s.count(anchor) != 1: raise SystemExit("Bottom star insertion anchor mismatch")
s = s.replace(anchor, replacement, 1)

# Add a toggle item in the existing overflow menu.
anchor = """                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.study_jump)) },"""
replacement = """                        DropdownMenuItem(
                            text = { Text(if (starAtBottom) "Move star button to top" else "Move star button to bottom") },
                            onClick = { starAtBottom = !starAtBottom; menuOpen = false },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.study_jump)) },"""
if s.count(anchor) != 1: raise SystemExit("Star position menu anchor mismatch")
s = s.replace(anchor, replacement, 1)
p.write_text(s, encoding="utf-8")

# Update the structured question component so selection reports correctness
# and prevents a second selection before the next question.
p = base / "ui/study/TextQuestionContent.kt"
s = p.read_text(encoding="utf-8")
s = s.replace("onOptionSelected: (String) -> Unit = {},", "onOptionSelected: (String, Boolean) -> Unit = { _, _ -> },", 1)
s = s.replace("""modifier = Modifier.fillMaxWidth().clickable(enabled = !answerRevealed && !correctAnswerLabel.isNullOrBlank()) {
                        selectedOptionLabel = option.label
                        onOptionSelected(option.label)
                    },""",
"""modifier = Modifier.fillMaxWidth().clickable(enabled = !answerRevealed && selectedOptionLabel == null && !correctAnswerLabel.isNullOrBlank()) {
                        selectedOptionLabel = option.label
                        onOptionSelected(option.label, isCorrect)
                    },""", 1)
p.write_text(s, encoding="utf-8")
print("Fixed callback scope and default lambda; added correct-answer auto-next, star position toggle, and explicit question numbering.")
