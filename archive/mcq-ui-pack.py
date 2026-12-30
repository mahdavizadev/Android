"""Batch UI improvements: study progress chip, star undo, empties, touch targets."""
from pathlib import Path
import re

# ---------------------------------------------------------------------------
# 1. StudyViewModel — include roundNumber in StudyState
# ---------------------------------------------------------------------------
vm = Path("MCQBooks/app/src/main/java/com/mcqbooks/study/ui/study/StudyViewModel.kt")
s = vm.read_text(encoding="utf-8")

old_state = '''data class StudyState(
    val bookName: String,
    val bookDir: File,
    /** The session's questions in order, with their current star and seen values. Removed ones are left out. */
    val items: List<QuestionEntity>,
    val startIndex: Int,
)'''

new_state = '''data class StudyState(
    val bookName: String,
    val bookDir: File,
    /** The session's questions in order, with their current star and seen values. Removed ones are left out. */
    val items: List<QuestionEntity>,
    val startIndex: Int,
    val roundNumber: Int = 1,
)'''

if "val roundNumber: Int" not in s:
    if old_state not in s:
        raise SystemExit("StudyState block not found")
    s = s.replace(old_state, new_state, 1)
    print("StudyState + roundNumber")

old_ctor = '''                mutableState.value = StudyState(
                    bookName = book?.name.orEmpty(),
                    bookDir = bookDir,
                    items = items,
                    startIndex = if (first >= 0) first else maxOf(0, items.lastIndex),
                )'''

new_ctor = '''                mutableState.value = StudyState(
                    bookName = book?.name.orEmpty(),
                    bookDir = bookDir,
                    items = items,
                    startIndex = if (first >= 0) first else maxOf(0, items.lastIndex),
                    roundNumber = roundNumber,
                )'''

if "roundNumber = roundNumber" not in s:
    if old_ctor not in s:
        raise SystemExit("StudyState ctor not found")
    s = s.replace(old_ctor, new_ctor, 1)
    print("StudyState ctor passes roundNumber")

vm.write_text(s, encoding="utf-8")

# ---------------------------------------------------------------------------
# 2. StudyScreen — richer progress chip + star undo
# ---------------------------------------------------------------------------
ss = Path("MCQBooks/app/src/main/java/com/mcqbooks/study/ui/study/StudyScreen.kt")
st = ss.read_text(encoding="utf-8")

# Empty session copy
old_empty = '''        Text(
            text = stringResource(R.string.session_empty),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(Dimens.md))
        FilledTonalButton(onClick = onBack, modifier = Modifier.heightIn(min = 48.dp)) {
            Text(stringResource(R.string.back))
        }'''

new_empty = '''        Text(
            text = stringResource(R.string.session_empty),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(Dimens.sm))
        Text(
            text = "No questions match this session. Try another round, clear filters, or pick different chapters.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(Dimens.md))
        FilledTonalButton(onClick = onBack, modifier = Modifier.heightIn(min = 52.dp)) {
            Text(stringResource(R.string.back))
        }'''

if "No questions match this session" not in st:
    if old_empty in st:
        st = st.replace(old_empty, new_empty, 1)
        print("EmptySession improved")
    else:
        print("WARNING: EmptySession block not found")

# Progress chip: add Round + starred in session
old_chip = '''                            AnimatedContent(
                                targetState = page + 1,
                                transitionSpec = { fadeIn(spring()) togetherWith fadeOut(spring()) },
                                label = "counter",
                            ) { number ->
                                Text(
                                    text = stringResource(R.string.position, number, items.size),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            AnimatedVisibility(visible = showChrome) {
                                Text(
                                    text = "  ·  Chapter ${question.chapter} · Question ${question.number}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }'''

new_chip = '''                            AnimatedContent(
                                targetState = page + 1,
                                transitionSpec = { fadeIn(spring()) togetherWith fadeOut(spring()) },
                                label = "counter",
                            ) { number ->
                                Text(
                                    text = stringResource(R.string.position, number, items.size),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            AnimatedVisibility(visible = showChrome) {
                                val starredLeft = items.count { it.starred }
                                Text(
                                    text = "  ·  R${state.roundNumber}  ·  Ch ${question.chapter}  ·  ★$starredLeft",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }'''

if "R${state.roundNumber}" not in st and "R\${state.roundNumber}" not in st:
    if old_chip in st:
        st = st.replace(old_chip, new_chip, 1)
        print("Progress chip enriched")
    else:
        # try without full match - replace the chapter line only
        old_line = 'text = "  ·  Chapter ${question.chapter} · Question ${question.number}",'
        new_line = 'text = "  ·  R${state.roundNumber}  ·  Ch ${question.chapter}  ·  ★${items.count { it.starred }}",'
        if old_line in st:
            st = st.replace(old_line, new_line, 1)
            print("Progress chip line enriched")
        else:
            print("WARNING: progress chip not found")

# Star undo: replace simple toggleStar IconButton onClick
# Pattern appears twice potentially (top and bottom star). Use replace_all for onClick body carefully.

old_star_click = '''                            IconButton(
                                onClick = {
                                    thump()
                                    viewModel.toggleStar(question)
                                },
                            )'''

new_star_click = '''                            IconButton(
                                onClick = {
                                    thump()
                                    val wasStarred = question.starred
                                    viewModel.toggleStar(question)
                                    onMessage(
                                        if (wasStarred) "Unstarred — tap star again to undo"
                                        else "Starred — tap star again to undo"
                                    )
                                },
                                modifier = Modifier.size(52.dp),
                            )'''

if old_star_click in st:
    count = st.count(old_star_click)
    st = st.replace(old_star_click, new_star_click)
    print(f"Star feedback + larger hit target x{count}")
else:
    print("WARNING: star IconButton pattern not found")

ss.write_text(st, encoding="utf-8")

# ---------------------------------------------------------------------------
# 3. Library — clearer empty filter / search result
# ---------------------------------------------------------------------------
lib = Path("MCQBooks/app/src/main/java/com/mcqbooks/study/ui/library/LibraryScreen.kt")
ls = lib.read_text(encoding="utf-8")

# Improve EmptyLibrary text block if present
if "EmptyLibrary" in ls and "No books match" not in ls:
    # Find empty list rendering near LazyColumn
    if "books.isNullOrEmpty()" in ls or "list.isEmpty()" in ls:
        print("Library has empty checks (leaving structure)")
    # Add note under EmptyLibrary composable body
    old_el = '''@Composable
private fun EmptyLibrary'''
    # Soft: after EmptyLibrary function's first Text if we find session_empty-like
    pass

# BookCard: slightly taller padding for touch
old_pad = "modifier = Modifier.padding(horizontal = Dimens.md, vertical = Dimens.sm),"
if old_pad in ls:
    # only first BookCard occurrence - BookCard uses this
    ls = ls.replace(
        '''        Column(
            modifier = Modifier.padding(horizontal = Dimens.md, vertical = Dimens.sm),
            verticalArrangement = Arrangement.spacedBy(Dimens.xs),
        ) {''',
        '''        Column(
            modifier = Modifier.padding(horizontal = Dimens.md, vertical = Dimens.md),
            verticalArrangement = Arrangement.spacedBy(Dimens.xs),
        ) {''',
        1,
    )
    print("BookCard padding increased")

lib.write_text(ls, encoding="utf-8")

# ---------------------------------------------------------------------------
# 4. Chapter list — larger chapter card touch padding
# ---------------------------------------------------------------------------
ch = Path("MCQBooks/app/src/main/java/com/mcqbooks/study/ui/book/ChapterListScreen.kt")
cs = ch.read_text(encoding="utf-8")
# Heuristic: increase common 12.dp padding in ChapterCard
if "ChapterCard" in cs:
    cs2 = cs.replace(
        ".padding(horizontal = 12.dp, vertical = 10.dp)",
        ".padding(horizontal = 14.dp, vertical = 14.dp)",
        1,
    )
    cs2 = cs2.replace(
        ".padding(12.dp)",
        ".padding(horizontal = 14.dp, vertical = 14.dp)",
        1,
    )
    if cs2 != cs:
        cs = cs2
        print("ChapterCard padding bumped")
    else:
        print("ChapterCard padding pattern not found (ok)")
ch.write_text(cs, encoding="utf-8")

print("UI pack applied.")
