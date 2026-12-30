from pathlib import Path

base = Path("MCQBooks/app/src/main/java/com/mcqbooks/study")

# When the user answers the final question in a chapter correctly, return to
# the book's chapter list. Otherwise continue to the next question as before.
p = base / "ui/study/StudyScreen.kt"
s = p.read_text(encoding="utf-8")
old = """                    if (correct && index < items.lastIndex) {
                        scope.launch {
                            kotlinx.coroutines.delay(650)
                            if (pagerState.currentPage == index) pagerState.animateScrollToPage(index + 1)
                        }
                    }
"""
new = """                    if (correct) {
                        scope.launch {
                            kotlinx.coroutines.delay(650)
                            if (pagerState.currentPage == index) {
                                val chapterFinished = index == items.lastIndex || items[index + 1].chapter != item.chapter
                                if (chapterFinished) {
                                    onBack()
                                } else {
                                    pagerState.animateScrollToPage(index + 1)
                                }
                            }
                        }
                    }
"""
if s.count(old) != 1:
    raise SystemExit("StudyScreen auto-advance anchor mismatch")
s = s.replace(old, new, 1)
p.write_text(s, encoding="utf-8")

# Keep the Start / Resume action fixed at the bottom of the session sheet,
# outside the independently scrollable settings content.
p = base / "ui/book/SessionSheet.kt"
s = p.read_text(encoding="utf-8")
old_open = """        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(start = Dimens.lg, end = Dimens.lg, bottom = Dimens.lg),
            verticalArrangement = Arrangement.spacedBy(Dimens.sm),
        ) {
"""
new_open = """        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 760.dp),
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(start = Dimens.lg, end = Dimens.lg, top = Dimens.xs),
                verticalArrangement = Arrangement.spacedBy(Dimens.sm),
            ) {
"""
if s.count(old_open) != 1:
    raise SystemExit("SessionSheet scroll container anchor mismatch")
s = s.replace(old_open, new_open, 1)

old_buttons = """            val resume = saved
            val buttonModifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
            val buttonShape = RoundedCornerShape(Dimens.cornerSm)
            if (resume == null) {
                Button(
                    onClick = { viewModel.start(bookId, options, onStudy) },
                    enabled = count > 0,
                    shape = buttonShape,
                    modifier = buttonModifier.padding(top = Dimens.sm),
                ) { Text(stringResource(R.string.start), style = MaterialTheme.typography.titleMedium) }
            } else {
                // Resuming keeps the saved list and order, even if filters now match differently.
                Button(
                    onClick = { onStudy(key) },
                    shape = buttonShape,
                    modifier = buttonModifier.padding(top = Dimens.sm),
                ) {
                    Text(
                        stringResource(R.string.resume_at, resume.position, resume.size),
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
                OutlinedButton(
                    onClick = { viewModel.start(bookId, options, onStudy) },
                    enabled = count > 0,
                    shape = buttonShape,
                    modifier = buttonModifier,
                ) { Text(stringResource(R.string.start_over)) }
            }
"""
new_buttons = """            }
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = Dimens.lg, end = Dimens.lg, top = Dimens.sm, bottom = Dimens.lg),
                    verticalArrangement = Arrangement.spacedBy(Dimens.xs),
                ) {
                    val resume = saved
                    val buttonModifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                    val buttonShape = RoundedCornerShape(Dimens.cornerSm)
                    if (resume == null) {
                        Button(
                            onClick = { viewModel.start(bookId, options, onStudy) },
                            enabled = count > 0,
                            shape = buttonShape,
                            modifier = buttonModifier,
                        ) { Text(stringResource(R.string.start), style = MaterialTheme.typography.titleMedium) }
                    } else {
                        // Resuming keeps the saved list and order, even if filters now match differently.
                        Button(
                            onClick = { onStudy(key) },
                            shape = buttonShape,
                            modifier = buttonModifier,
                        ) {
                            Text(
                                stringResource(R.string.resume_at, resume.position, resume.size),
                                style = MaterialTheme.typography.titleMedium,
                            )
                        }
                        OutlinedButton(
                            onClick = { viewModel.start(bookId, options, onStudy) },
                            enabled = count > 0,
                            shape = buttonShape,
                            modifier = buttonModifier,
                        ) { Text(stringResource(R.string.start_over)) }
                    }
                }
            }
"""
if s.count(old_buttons) != 1:
    raise SystemExit("SessionSheet Start/Resume button anchor mismatch")
s = s.replace(old_buttons, new_buttons, 1)

# Required by the fixed footer.
for imp in ("import androidx.compose.foundation.layout.fillMaxWidth\n",
            "import androidx.compose.material3.Surface\n"):
    if imp not in s:
        marker = "import androidx.compose.foundation.layout.Column\n" if "fillMaxWidth" in imp else "import androidx.compose.material3.ModalBottomSheet\n"
        s = s.replace(marker, marker + imp, 1)
if "import androidx.compose.foundation.layout.heightIn\n" not in s:
    s = s.replace("import androidx.compose.foundation.layout.fillMaxWidth\n",
                  "import androidx.compose.foundation.layout.fillMaxWidth\nimport androidx.compose.foundation.layout.heightIn\n", 1)

p.write_text(s, encoding="utf-8")
print("Chapter completion returns to the book list; session Start/Resume actions stay fixed in the bottom sheet.")
