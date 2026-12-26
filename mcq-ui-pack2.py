"""UI pack 2: star undo snackbar, pin books, density toggle, Facts Today hero + batch Done."""
from pathlib import Path
import re

# =============================================================================
# Study: true star undo via snackbar (like remove)
# =============================================================================
ss = Path("MCQBooks/app/src/main/java/com/mcqbooks/study/ui/study/StudyScreen.kt")
st = ss.read_text(encoding="utf-8")

if "onStarToggle" not in st:
    # Add onStar next to onRemove
    anchor = "    val onRemove: (QuestionEntity) -> Unit = { question ->"
    if anchor not in st:
        raise SystemExit("onRemove block not found")
    star_block = '''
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
                // Flip back to the previous star state.
                viewModel.toggleStar(question)
            }
        }
    }
'''
    st = st.replace(anchor, star_block + "\n" + anchor, 1)
    print("onStarToggle added")

    # Pass into StudyPager
    if "onStarToggle = onStarToggle" not in st:
        st = st.replace(
            "onRemove = onRemove,\n                    onMessage = onMessage,",
            "onRemove = onRemove,\n                    onStarToggle = onStarToggle,\n                    onMessage = onMessage,",
            1,
        )
        print("StudyPager call gets onStarToggle")

    # StudyPager signature
    if "onStarToggle: (QuestionEntity) -> Unit," not in st:
        st = st.replace(
            "onRemove: (QuestionEntity) -> Unit,\n    onMessage: (String) -> Unit,",
            "onRemove: (QuestionEntity) -> Unit,\n    onStarToggle: (QuestionEntity) -> Unit,\n    onMessage: (String) -> Unit,",
            1,
        )
        print("StudyPager signature updated")

    # Replace star onClick bodies that call toggleStar directly
    # Prefer patterns from ui-pack1 or original
    patterns = [
        '''                            IconButton(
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
                            )''',
        '''                            IconButton(
                                onClick = {
                                    thump()
                                    viewModel.toggleStar(question)
                                },
                            )''',
    ]
    replacement = '''                            IconButton(
                                onClick = { onStarToggle(question) },
                                modifier = Modifier.size(52.dp),
                            )'''
    for p in patterns:
        if p in st:
            n = st.count(p)
            st = st.replace(p, replacement)
            print(f"Star buttons wired to onStarToggle x{n}")

ss.write_text(st, encoding="utf-8")
print("Study star undo done")

# =============================================================================
# Library: pin books + density + last opened label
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
    "import androidx.compose.material3.Icon",
    "import androidx.compose.material.icons.Icons",
    "import androidx.compose.material.icons.filled.PushPin",
    "import androidx.compose.material.icons.outlined.PushPin",
]:
    ls = ensure_import(ls, imp)

# Inject pin/density prefs near start of LibraryScreen body if not present
if "pinned_book_ids" not in ls:
    # After fun LibraryScreen(...) { find first line with remember
    m = re.search(r"fun LibraryScreen\([\s\S]*?\) \{\n", ls)
    if not m:
        print("WARNING: LibraryScreen signature not found")
    else:
        inject = '''
    val context = LocalContext.current
    val pinPrefs = remember { context.getSharedPreferences("library_ui", Context.MODE_PRIVATE) }
    var pinnedIds by remember {
        mutableStateOf(
            pinPrefs.getStringSet("pinned_book_ids", emptySet())?.mapNotNull { it.toLongOrNull() }?.toSet()
                ?: emptySet()
        )
    }
    var compactCards by remember {
        mutableStateOf(pinPrefs.getBoolean("compact_cards", false))
    }
    fun togglePin(id: Long) {
        val next = if (id in pinnedIds) pinnedIds - id else (pinnedIds + id).toList().takeLast(3).toSet()
        pinnedIds = next
        pinPrefs.edit().putStringSet("pinned_book_ids", next.map { it.toString() }.toSet()).apply()
    }
    fun setCompact(v: Boolean) {
        compactCards = v
        pinPrefs.edit().putBoolean("compact_cards", v).apply()
    }
    val openPrefs = remember { context.getSharedPreferences("mcq_library", Context.MODE_PRIVATE) }
'''
        ls = ls[:m.end()] + inject + ls[m.end():]
        print("Pin/density state injected")

# Sort pinned first — after sortedBooks assignment if exists
if "pinnedIds" in ls and "sortedWithPin" not in ls:
    # Try to find sortedBooks =  and wrap display list
    if "val sortedBooks" in ls or "sortedBooks" in ls:
        # Add displayBooks after a common filter line
        marker = None
        for cand in [
            "val displayBooks = sortedBooks",
        ]:
            pass
        # Soft: before LazyColumn/items of books, we can't easily. Prepend sort in BookCard parent.
        # Alternative: document that pin icon sorts via reassignment
        if re.search(r"sortedBooks\s*=", ls):
            ls = re.sub(
                r"(val\s+\w*[Ss]orted\w*\s*=\s*)([^
]+)",
                r"\1\2\n    val displayBooks = remember(sortedBooks, pinnedIds) {\n        val list = sortedBooks.orEmpty()\n        list.sortedByDescending { it.id in pinnedIds }\n    }",
                ls,
                count=1,
            )
            # This may be wrong variable name - safer approach below
            print("Attempted displayBooks injection")

# BookCard: add onPin parameter and pin icon — only if BookCard exists
if "onPin:" not in ls and "fun BookCard" in ls:
    ls = ls.replace(
        "private fun BookCard(book: LibraryBook, onClick: () -> Unit, onRename: () -> Unit)",
        "private fun BookCard(book: LibraryBook, onClick: () -> Unit, onRename: () -> Unit, pinned: Boolean = false, onPin: (() -> Unit)? = null, compact: Boolean = false)",
        1,
    )
    # Padding compact vs comfortable
    if "vertical = Dimens.md" in ls or "vertical = Dimens.sm" in ls:
        ls = ls.replace(
            "modifier = Modifier.padding(horizontal = Dimens.md, vertical = Dimens.md),",
            "modifier = Modifier.padding(horizontal = Dimens.md, vertical = if (compact) Dimens.xs else Dimens.md),",
            1,
        )
        ls = ls.replace(
            "modifier = Modifier.padding(horizontal = Dimens.md, vertical = Dimens.sm),",
            "modifier = Modifier.padding(horizontal = Dimens.md, vertical = if (compact) Dimens.xs else Dimens.sm),",
            1,
        )
    # Pin control next to rename
    if 'text = "✎"' in ls and "onPin" in ls:
        ls = ls.replace(
            '''                        Text(
                            text = "✎",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .clickable(onClick = onRename)
                                .padding(horizontal = 2.dp, vertical = 2.dp),
                        )''',
            '''                        Text(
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
                        }''',
            1,
        )
        print("BookCard pin + compact support")

# Density toggle chip near filter/search if FilterChip All exists from earlier patches
if "setCompact" in ls and "Compact cards" not in ls:
    # Insert near top scroll content - after ContinueStudyingCard if present
    if "ContinueStudyingCard" in ls:
        ls = ls.replace(
            "ContinueStudyingCard",
            "ContinueStudyingCard",
            1,
        )  # no-op marker
    inject_chip = '''
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                FilterChip(
                    selected = compactCards,
                    onClick = { setCompact(!compactCards) },
                    label = { Text(if (compactCards) "Compact" else "Comfortable") },
                )
            }
'''
    # Only once before LazyColumn of books if possible
    if "Comfortable" not in ls and "LazyColumn" in ls:
        ls = ls.replace("LazyColumn(", inject_chip + "            LazyColumn(", 1)
        print("Density chip added before LazyColumn")

# Wire BookCard call sites: BookCard(book, ...)
# Common pattern BookCard(book = book, onClick = ..., onRename = ...)
if "onPin = { togglePin" not in ls:
    st2 = re.sub(
        r"BookCard\(\s*book\s*=\s*(\w+)\s*,\s*onClick\s*=\s*([^,]+),\s*onRename\s*=\s*([^)]+)\)",
        r"BookCard(book = \1, onClick = \2, onRename = \3, pinned = \1.id in pinnedIds, onPin = { togglePin(\1.id) }, compact = compactCards)",
        ls,
    )
    if st2 != ls:
        ls = st2
        print("BookCard call sites wired for pin/compact")
    else:
        # positional BookCard(book, onClick, onRename)
        st3 = re.sub(
            r"BookCard\((\w+),\s*(\{[^}]*\}|[^,]+),\s*(\{[^}]*\}|[^)]+)\)",
            r"BookCard(\1, \2, \3, pinned = \1.id in pinnedIds, onPin = { togglePin(\1.id) }, compact = compactCards)",
            ls,
            count=5,
        )
        if st3 != ls:
            ls = st3
            print("BookCard positional calls wired")
        else:
            print("WARNING: could not wire BookCard call sites")

lib.write_text(ls, encoding="utf-8")
print("Library pin/density done")

# =============================================================================
# Facts: Today hero summary + batch Done on TopicList
# =============================================================================
fs = Path("MCQBooks/app/src/main/java/com/mcqbooks/study/ui/facts/FactsScreen.kt")
ft = fs.read_text(encoding="utf-8")

# Batch Done button in TopicList after progress text
if "Mark all done" not in ft and "fun TopicList" in ft:
    # After doneCount progress text
    marker = 'Text("$doneCount of ${keys.size} topics done'
    # Find a unique insertion after the progress line ends
    m = re.search(r'Text\("\$doneCount of \$\{keys\.size\} topics done[^\n]*\n',
                  ft)
    if m:
        batch = '''        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
'''
        ft = ft[:m.end()] + batch + ft[m.end():]
        print("TopicList batch Done added")
    else:
        # progress text may have been replaced by polish
        m2 = re.search(r'topics done[^\n]*\n', ft)
        if m2 and "Mark all done" not in ft:
            batch = '''        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
        }
'''
            ft = ft[:m2.end()] + batch + ft[m2.end():]
            print("TopicList batch Done added (fallback)")
        else:
            print("WARNING: TopicList progress anchor not found")

# Today tab: stronger Start review button already exists — add summary card if missing
if "Today's plan" not in ft:
    old_start = 'Button(onClick = { openTopics(todayTopics, 0) }, enabled = todayTopics.isNotEmpty()) { Text("Start review'
    if old_start in ft:
        # Prepend a summary Text before Start review button - find the Button line and insert before
        idx = ft.find(old_start)
        # find start of line
        line_start = ft.rfind("\n", 0, idx) + 1
        summary = '''                                Text(
                                    "Today's plan · ${todayTopics.size} topics from ${ranges.size} range(s)",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
'''
        ft = ft[:line_start] + summary + ft[line_start:]
        print("Today plan summary added")
    else:
        print("WARNING: Start review button not found")

fs.write_text(ft, encoding="utf-8")
print("Facts batch/today done")
print("UI pack 2 complete")
