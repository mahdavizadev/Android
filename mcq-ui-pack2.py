"""UI pack 2: star undo, pin books, density, Facts today/batch.
Uses libraryUiContext to avoid clashing with existing LocalContext vals.
"""
from pathlib import Path

# =============================================================================
# Study: star undo via snackbar
# =============================================================================
ss = Path("MCQBooks/app/src/main/java/com/mcqbooks/study/ui/study/StudyScreen.kt")
st = ss.read_text(encoding="utf-8")

if "onStarToggle" not in st:
    anchor = "    val onRemove: (QuestionEntity) -> Unit = { question ->"
    if anchor not in st:
        raise SystemExit("onRemove block not found")
    star_block = """
    val onStarToggle: (QuestionEntity) -> Unit = { question ->
        thump()
        val wasStarred = question.starred
        viewModel.toggleStar(question)
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val result = snackbar.showSnackbar(
                message = if (wasStarred) "Unstarred" else "Starred",
                actionLabel = undoText,
                duration = SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) {
                viewModel.toggleStar(question)
            }
        }
    }
"""
    st = st.replace(anchor, star_block + "\n" + anchor, 1)
    print("onStarToggle added")

    st = st.replace(
        "onRemove = onRemove,\n                    onMessage = onMessage,",
        "onRemove = onRemove,\n                    onStarToggle = onStarToggle,\n                    onMessage = onMessage,",
        1,
    )
    st = st.replace(
        "onRemove: (QuestionEntity) -> Unit,\n    onMessage: (String) -> Unit,",
        "onRemove: (QuestionEntity) -> Unit,\n    onStarToggle: (QuestionEntity) -> Unit,\n    onMessage: (String) -> Unit,",
        1,
    )
    print("StudyPager signature + call updated")

variants = [
    """                            IconButton(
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
                            )""",
    """                            IconButton(
                                onClick = {
                                    thump()
                                    viewModel.toggleStar(question)
                                },
                            )""",
]
replacement = """                            IconButton(
                                onClick = { onStarToggle(question) },
                                modifier = Modifier.size(52.dp),
                            )"""
for p in variants:
    if p in st:
        n = st.count(p)
        st = st.replace(p, replacement)
        print(f"Star buttons -> onStarToggle x{n}")

ss.write_text(st, encoding="utf-8")
print("Study star undo done")

# =============================================================================
# Library: pin + density
# =============================================================================
lib = Path("MCQBooks/app/src/main/java/com/mcqbooks/study/ui/library/LibraryScreen.kt")
ls = lib.read_text(encoding="utf-8")

def ensure_import(src, imp):
    if imp in src:
        return src
    last = src.rfind("\nimport ")
    end = src.find("\n", last + 1)
    return src[:end + 1] + imp + "\n" + src[end + 1:]

for imp in [
    "import android.content.Context",
    "import androidx.compose.ui.platform.LocalContext",
]:
    ls = ensure_import(ls, imp)

if "pinned_book_ids" not in ls and "libraryUiContext" not in ls:
    needle = "fun LibraryScreen"
    idx = ls.find(needle)
    if idx < 0:
        raise SystemExit("LibraryScreen not found")
    brace = ls.find("{", idx)
    # Prefer reusing existing LocalContext.current if already named context
    if "val context = LocalContext.current" in ls:
        inject = """
    val pinPrefs = remember { context.getSharedPreferences("library_ui", Context.MODE_PRIVATE) }
    var pinnedIds by remember {
        mutableStateOf(
            pinPrefs.getStringSet("pinned_book_ids", emptySet())?.mapNotNull { it.toLongOrNull() }?.toSet()
                ?: emptySet()
        )
    }
    var compactCards by remember { mutableStateOf(pinPrefs.getBoolean("compact_cards", false)) }
    fun togglePin(id: Long) {
        val next = if (id in pinnedIds) pinnedIds - id else (pinnedIds + id).toList().takeLast(3).toSet()
        pinnedIds = next
        pinPrefs.edit().putStringSet("pinned_book_ids", next.map { it.toString() }.toSet()).apply()
    }
    fun setCompact(v: Boolean) {
        compactCards = v
        pinPrefs.edit().putBoolean("compact_cards", v).apply()
    }
"""
        print("Reusing existing context for pin prefs")
    else:
        inject = """
    val libraryUiContext = LocalContext.current
    val pinPrefs = remember { libraryUiContext.getSharedPreferences("library_ui", Context.MODE_PRIVATE) }
    var pinnedIds by remember {
        mutableStateOf(
            pinPrefs.getStringSet("pinned_book_ids", emptySet())?.mapNotNull { it.toLongOrNull() }?.toSet()
                ?: emptySet()
        )
    }
    var compactCards by remember { mutableStateOf(pinPrefs.getBoolean("compact_cards", false)) }
    fun togglePin(id: Long) {
        val next = if (id in pinnedIds) pinnedIds - id else (pinnedIds + id).toList().takeLast(3).toSet()
        pinnedIds = next
        pinPrefs.edit().putStringSet("pinned_book_ids", next.map { it.toString() }.toSet()).apply()
    }
    fun setCompact(v: Boolean) {
        compactCards = v
        pinPrefs.edit().putBoolean("compact_cards", v).apply()
    }
"""
    ls = ls[: brace + 1] + inject + ls[brace + 1 :]
    print("Pin/density state injected")
elif "pinned_book_ids" in ls:
    print("Pin state already present")

if "onPin:" not in ls and "fun BookCard" in ls:
    ls = ls.replace(
        "private fun BookCard(book: LibraryBook, onClick: () -> Unit, onRename: () -> Unit)",
        "private fun BookCard(book: LibraryBook, onClick: () -> Unit, onRename: () -> Unit, pinned: Boolean = false, onPin: (() -> Unit)? = null, compact: Boolean = false)",
        1,
    )
    print("BookCard signature extended")

if 'text = "✎"' in ls and "onPin != null" not in ls:
    old_rename = """                        Text(
                            text = "✎",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .clickable(onClick = onRename)
                                .padding(horizontal = 2.dp, vertical = 2.dp),
                        )"""
    new_rename = """                        Text(
                            text = "✎",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .clickable(onClick = onRename)
                                .padding(horizontal = 6.dp, vertical = 6.dp),
                        )
                        if (onPin != null) {
                            Text(
                                text = if (pinned) "📌" else "📍",
                                style = MaterialTheme.typography.titleSmall,
                                modifier = Modifier
                                    .clickable(onClick = onPin)
                                    .padding(horizontal = 6.dp, vertical = 6.dp),
                            )
                        }"""
    if old_rename in ls:
        ls = ls.replace(old_rename, new_rename, 1)
        print("Pin control added on BookCard")
    else:
        # try padding already bumped by pack1
        old_rename2 = old_rename.replace("2.dp", "6.dp")
        if old_rename2 in ls:
            ls = ls.replace(old_rename2, new_rename, 1)
            print("Pin control added (6.dp variant)")
        else:
            print("WARNING: rename glyph block not found")

for old_p, new_p in [
    (
        "modifier = Modifier.padding(horizontal = Dimens.md, vertical = Dimens.md),",
        "modifier = Modifier.padding(horizontal = Dimens.md, vertical = if (compact) Dimens.xs else Dimens.md),",
    ),
    (
        "modifier = Modifier.padding(horizontal = Dimens.md, vertical = Dimens.sm),",
        "modifier = Modifier.padding(horizontal = Dimens.md, vertical = if (compact) Dimens.xs else Dimens.sm),",
    ),
]:
    if old_p in ls and "if (compact)" not in ls:
        ls = ls.replace(old_p, new_p, 1)
        print("Compact padding wired")
        break

if "Comfortable" not in ls and "setCompact" in ls and "LazyColumn(" in ls:
    chip = """
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                FilterChip(
                    selected = compactCards,
                    onClick = { setCompact(!compactCards) },
                    label = { Text(if (compactCards) "Compact" else "Comfortable") },
                )
            }
"""
    ls = ls.replace("LazyColumn(", chip + "            LazyColumn(", 1)
    print("Density chip added")

if "onPin = { togglePin" not in ls:
    token = "BookCard(book = "
    start = 0
    wired = 0
    while True:
        i = ls.find(token, start)
        if i < 0:
            break
        j = ls.find(")", i)
        if j < 0:
            break
        call = ls[i : j + 1]
        if "onPin" in call:
            start = j + 1
            continue
        rest = call[len(token) :]
        name = rest.split(",", 1)[0].strip()
        if name and name.isidentifier():
            new_call = call[:-1] + f", pinned = {name}.id in pinnedIds, onPin = {{ togglePin({name}.id) }}, compact = compactCards)"
            ls = ls[:i] + new_call + ls[j + 1 :]
            wired += 1
            start = i + len(new_call)
        else:
            start = j + 1
    print(f"BookCard calls wired: {wired}")

lib.write_text(ls, encoding="utf-8")
print("Library pin/density done")

# =============================================================================
# Facts: Today summary + batch Done
# =============================================================================
fs = Path("MCQBooks/app/src/main/java/com/mcqbooks/study/ui/facts/FactsScreen.kt")
ft = fs.read_text(encoding="utf-8")

if "Mark all done" not in ft and "fun TopicList" in ft:
    anchor = "topics done"
    idx = ft.find(anchor)
    if idx > 0:
        nl = ft.find("\n", idx)
        batch = """
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = {
                    scope.launch {
                        keys.forEach { key ->
                            repo.setTopicDone(round, key.book, key.topic, true, key.chapter)
                        }
                        doneCount = keys.size
                    }
                },
                enabled = doneCount < keys.size,
            ) { Text("Mark all done") }
            if (doneCount > 0) {
                TextButton(
                    onClick = {
                        scope.launch {
                            keys.forEach { key ->
                                repo.setTopicDone(round, key.book, key.topic, false, key.chapter)
                            }
                            doneCount = 0
                        }
                    },
                ) { Text("Clear done") }
            }
        }
"""
        ft = ft[: nl + 1] + batch + ft[nl + 1 :]
        print("TopicList batch Done added")
    else:
        print("WARNING: topics done anchor missing")

if "Today's plan" not in ft:
    needle = 'Button(onClick = { openTopics(todayTopics, 0) }, enabled = todayTopics.isNotEmpty())'
    idx = ft.find(needle)
    if idx > 0:
        line_start = ft.rfind("\n", 0, idx) + 1
        summary = """                                Text(
                                    "Today's plan · ${todayTopics.size} topics from ${ranges.size} range(s)",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
"""
        ft = ft[:line_start] + summary + ft[line_start:]
        print("Today plan summary added")
    else:
        print("WARNING: Start review button not found")

fs.write_text(ft, encoding="utf-8")
print("Facts batch/today done")
print("UI pack 2 complete")
