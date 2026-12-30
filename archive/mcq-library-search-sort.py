from pathlib import Path

path = Path("MCQBooks/app/src/main/java/com/mcqbooks/study/ui/library/LibraryScreen.kt")
source = path.read_text(encoding="utf-8")

def ensure_import(src: str, imp: str) -> str:
    if imp in src:
        return src
    last = src.rfind("\nimport ")
    if last < 0:
        return src
    end_of_line = src.find("\n", last + 1)
    return src[:end_of_line + 1] + imp + "\n" + src[end_of_line + 1:]

for imp in [
    "import androidx.compose.material3.OutlinedTextFieldDefaults",
    "import androidx.compose.material3.DropdownMenu",
    "import androidx.compose.material3.DropdownMenuItem",
    "import androidx.compose.foundation.layout.Box",
    "import androidx.compose.ui.res.painterResource",
]:
    source = ensure_import(source, imp)

# ---------------------------------------------------------------------------
# State
# ---------------------------------------------------------------------------
if "var searchQuery" not in source:
    for anchor in [
        "    var showSortMenu by remember { mutableStateOf(false) }\n",
        "    var sortOrder by rememberSaveable { mutableStateOf(\"name_asc\") }\n",
        "    var showQuestionSearch by rememberSaveable { mutableStateOf(false) }\n",
    ]:
        if anchor in source:
            source = source.replace(
                anchor,
                anchor + "    var searchQuery by rememberSaveable { mutableStateOf(\"\") }\n",
                1,
            )
            break

if "var showSortMenu" not in source and "var sortOrder" in source:
    source = source.replace(
        "    var sortOrder by rememberSaveable { mutableStateOf(\"name_asc\") }\n",
        "    var sortOrder by rememberSaveable { mutableStateOf(\"name_asc\") }\n    var showSortMenu by remember { mutableStateOf(false) }\n",
        1,
    )

# ---------------------------------------------------------------------------
# SearchAndSortBar — uses project drawables, not Material Icons
# ---------------------------------------------------------------------------
bar_fn = '''
@Composable
private fun SearchAndSortBar(
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    sortOrder: String,
    onSortChange: (String) -> Unit,
    showSortMenu: Boolean,
    onShowSortMenu: (Boolean) -> Unit,
) {
    val sortLabel = when (sortOrder) {
        "name_desc" -> "Name Z\u2192A"
        "questions" -> "Most questions"
        "progress_desc" -> "Most progress"
        "progress_asc" -> "Least progress"
        else -> "Name A\u2192Z"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            modifier = Modifier.weight(1f),
            singleLine = true,
            placeholder = { Text("Search books…") },
            leadingIcon = {
                Icon(
                    painterResource(R.drawable.ic_ui_search),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
            },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    Text(
                        text = "\u2715",
                        modifier = Modifier
                            .clickable { onSearchChange("") }
                            .padding(8.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            ),
        )

        Box {
            TextButton(onClick = { onShowSortMenu(true) }) {
                Text(sortLabel, style = MaterialTheme.typography.labelMedium)
            }
            DropdownMenu(
                expanded = showSortMenu,
                onDismissRequest = { onShowSortMenu(false) },
            ) {
                DropdownMenuItem(
                    text = { Text("Name A\u2192Z") },
                    onClick = { onSortChange("name_asc"); onShowSortMenu(false) },
                )
                DropdownMenuItem(
                    text = { Text("Name Z\u2192A") },
                    onClick = { onSortChange("name_desc"); onShowSortMenu(false) },
                )
                DropdownMenuItem(
                    text = { Text("Most questions") },
                    onClick = { onSortChange("questions"); onShowSortMenu(false) },
                )
                DropdownMenuItem(
                    text = { Text("Most progress") },
                    onClick = { onSortChange("progress_desc"); onShowSortMenu(false) },
                )
                DropdownMenuItem(
                    text = { Text("Least progress") },
                    onClick = { onSortChange("progress_asc"); onShowSortMenu(false) },
                )
            }
        }
    }
}

'''

if "fun SearchAndSortBar" not in source:
    for marker in [
        "@Composable\nprivate fun OverallProgressHeader",
        "@Composable\nprivate fun BookCard(",
        "@Composable\nprivate fun FilterChipsBar",
    ]:
        if marker in source:
            source = source.replace(marker, bar_fn + marker, 1)
            break
    else:
        # insert before first private fun BookCard
        idx = source.find("@Composable\nprivate fun BookCard(")
        if idx < 0:
            raise SystemExit("Could not find insertion point for SearchAndSortBar")
        source = source[:idx] + bar_fn + source[idx:]

# ---------------------------------------------------------------------------
# Wire filter into sortedBooks
# ---------------------------------------------------------------------------
old = '''            val sortedBooks=run {
                val source=list.orEmpty()
                when(sortOrder) {
                    "name_desc"->source.sortedByDescending{it.name.lowercase()}
                    "questions"->source.sortedWith(compareByDescending<LibraryBook>{it.total}.thenBy{it.name.lowercase()})
                    "progress_desc"->source.sortedWith(compareByDescending<LibraryBook>{if(it.total==0)0.0 else it.seen.toDouble()/it.total}.thenBy{it.name.lowercase()})
                    "progress_asc"->source.sortedWith(compareBy<LibraryBook>{if(it.total==0)0.0 else it.seen.toDouble()/it.total}.thenBy{it.name.lowercase()})
                    else->source.sortedBy{it.name.lowercase()}
                }
            }
'''

new = '''            val sortedBooks = run {
                val q = searchQuery.trim().lowercase()
                var filtered = if (q.isEmpty()) list.orEmpty() else list.orEmpty().filter { it.name.lowercase().contains(q) }
                filtered = when (filterMode) {
                    "in_progress" -> filtered.filter { it.total > 0 && it.seen > 0 && it.seen < it.total }
                    "completed" -> filtered.filter { it.total > 0 && it.seen >= it.total }
                    "starred" -> filtered.filter { it.starred > 0 }
                    else -> filtered
                }
                when (sortOrder) {
                    "name_desc" -> filtered.sortedByDescending { it.name.lowercase() }
                    "questions" -> filtered.sortedWith(compareByDescending<LibraryBook> { it.total }.thenBy { it.name.lowercase() })
                    "progress_desc" -> filtered.sortedWith(compareByDescending<LibraryBook> { if (it.total == 0) 0.0 else it.seen.toDouble() / it.total }.thenBy { it.name.lowercase() })
                    "progress_asc" -> filtered.sortedWith(compareBy<LibraryBook> { if (it.total == 0) 0.0 else it.seen.toDouble() / it.total }.thenBy { it.name.lowercase() })
                    else -> filtered.sortedBy { it.name.lowercase() }
                }
            }
'''

# Also handle already-spaced variant
old2 = old.replace("val sortedBooks=run", "val sortedBooks = run")

if old in source:
    source = source.replace(old, new, 1)
elif old2 in source:
    source = source.replace(old2, new, 1)
elif "searchQuery.trim()" not in source and "val sortedBooks" in source:
    # try loose match
    import re
    m = re.search(r"val sortedBooks\s*=\s*run \{.*?\n            \}", source, re.S)
    if m:
        source = source[:m.start()] + new.strip() + source[m.end():]
    else:
        print("WARNING: could not rewrite sortedBooks block")

# Ensure filterMode exists for the block above
if "var filterMode" not in source:
    source = source.replace(
        "    var searchQuery by rememberSaveable { mutableStateOf(\"\") }\n",
        "    var searchQuery by rememberSaveable { mutableStateOf(\"\") }\n    var filterMode by rememberSaveable { mutableStateOf(\"all\") }\n",
        1,
    )

# ---------------------------------------------------------------------------
# Insert bar into LazyColumn after header
# ---------------------------------------------------------------------------
bar_call = '''            item(key = "search_sort") {
                SearchAndSortBar(
                    searchQuery = searchQuery,
                    onSearchChange = { searchQuery = it },
                    sortOrder = sortOrder,
                    onSortChange = { sortOrder = it },
                    showSortMenu = showSortMenu,
                    onShowSortMenu = { showSortMenu = it },
                )
            }
'''

if 'key = "search_sort"' not in source:
    # After header item is complex; insert before sortedBooks / empty check
    if 'if (list != null && list.isEmpty())' in source:
        source = source.replace(
            'if (list != null && list.isEmpty())',
            bar_call + '            if (list != null && list.isEmpty())',
            1,
        )
    elif 'val list = books' in source:
        source = source.replace(
            'val list = books',
            bar_call + '            val list = books',
            1,
        )

path.write_text(source, encoding="utf-8")
print("Library search bar + proper sort menu applied (project drawables).")
