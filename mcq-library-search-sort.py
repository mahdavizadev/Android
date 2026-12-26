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

# ---------------------------------------------------------------------------
# Imports
# ---------------------------------------------------------------------------
for imp in [
    "import androidx.compose.material3.OutlinedTextField",
    "import androidx.compose.material3.OutlinedTextFieldDefaults",
    "import androidx.compose.material3.DropdownMenu",
    "import androidx.compose.material3.DropdownMenuItem",
    "import androidx.compose.material3.TextButton",
    "import androidx.compose.material3.Icon",
    "import androidx.compose.material.icons.Icons",
    "import androidx.compose.material.icons.filled.Search",
    "import androidx.compose.material.icons.filled.Sort",
    "import androidx.compose.material.icons.filled.Clear",
    "import androidx.compose.foundation.layout.fillMaxWidth",
    "import androidx.compose.foundation.layout.padding",
    "import androidx.compose.foundation.layout.size",
    "import androidx.compose.foundation.clickable",
    "import androidx.compose.runtime.mutableStateOf",
    "import androidx.compose.runtime.remember",
    "import androidx.compose.runtime.getValue",
    "import androidx.compose.runtime.setValue",
    "import androidx.compose.runtime.saveable.rememberSaveable",
    "import androidx.compose.ui.Modifier",
    "import androidx.compose.ui.unit.dp",
]:
    source = ensure_import(source, imp)

# ---------------------------------------------------------------------------
# 1. Ensure state variables for search + sort menu exist near other state
# ---------------------------------------------------------------------------
state_block = '''    var showQuestionSearch by rememberSaveable { mutableStateOf(false) }
'''
# Try common existing patterns
if "var searchQuery" not in source:
    # Insert after showQuestionSearch or near other rememberSaveable vars
    anchors = [
        "    var showQuestionSearch by rememberSaveable { mutableStateOf(false) }\n",
        "    var sortOrder by rememberSaveable { mutableStateOf(\"name_asc\") }\n",
    ]
    insert = '''    var showQuestionSearch by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var sortOrder by rememberSaveable { mutableStateOf("name_asc") }
    var showSortMenu by remember { mutableStateOf(false) }
'''
    replaced = False
    for a in anchors:
        if a in source:
            # Avoid duplicating if partially present
            if "var searchQuery" in source:
                break
            source = source.replace(a, insert, 1)
            replaced = True
            break
    if not replaced and "var searchQuery" not in source:
        # Fallback: add near the top of the composable body after first remember
        idx = source.find("rememberSaveable")
        if idx > 0:
            line_start = source.rfind("\n", 0, idx)
            source = source[:line_start+1] + insert + source[line_start+1:]

# Make sure sortOrder + showSortMenu exist even if searchQuery was already there
if "var sortOrder" not in source:
    source = source.replace(
        "    var searchQuery by rememberSaveable { mutableStateOf(\"\") }\n",
        "    var searchQuery by rememberSaveable { mutableStateOf(\"\") }\n    var sortOrder by rememberSaveable { mutableStateOf(\"name_asc\") }\n    var showSortMenu by remember { mutableStateOf(false) }\n",
        1,
    )
if "var showSortMenu" not in source and "var sortOrder" in source:
    source = source.replace(
        "    var sortOrder by rememberSaveable { mutableStateOf(\"name_asc\") }\n",
        "    var sortOrder by rememberSaveable { mutableStateOf(\"name_asc\") }\n    var showSortMenu by remember { mutableStateOf(false) }\n",
        1,
    )

# ---------------------------------------------------------------------------
# 2. Add SearchAndSortBar composable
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
            .padding(horizontal = 16.dp, vertical = 4.dp),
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
                Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(20.dp))
            },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    Icon(
                        Icons.Default.Clear,
                        contentDescription = "Clear",
                        modifier = Modifier
                            .size(20.dp)
                            .clickable { onSearchChange("") },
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
                Icon(Icons.Default.Sort, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(4.dp))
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
    marker = "@Composable\nprivate fun OverallProgressHeader"
    if marker in source:
        source = source.replace(marker, bar_fn + marker, 1)
    else:
        marker2 = "@Composable\nprivate fun BookCard("
        if marker2 in source:
            source = source.replace(marker2, bar_fn + marker2, 1)
        else:
            raise SystemExit("Could not find insertion point for SearchAndSortBar")

# ---------------------------------------------------------------------------
# 3. Wire search + sort into the list building logic
# ---------------------------------------------------------------------------
# Prefer filtering before sorting
old_sort_blocks = [
'''            val sortedBooks=run {
                val source=list.orEmpty()
                when(sortOrder) {
                    "name_desc"->source.sortedByDescending{it.name.lowercase()}
                    "questions"->source.sortedWith(compareByDescending<LibraryBook>{it.total}.thenBy{it.name.lowercase()})
                    "progress_desc"->source.sortedWith(compareByDescending<LibraryBook>{if(it.total==0)0.0 else it.seen.toDouble()/it.total}.thenBy{it.name.lowercase()})
                    "progress_asc"->source.sortedWith(compareBy<LibraryBook>{if(it.total==0)0.0 else it.seen.toDouble()/it.total}.thenBy{it.name.lowercase()})
                    else->source.sortedBy{it.name.lowercase()}
                }
            }
''',
'''            val sortedBooks = run {
                val source = list.orEmpty()
                when (sortOrder) {
                    "name_desc" -> source.sortedByDescending { it.name.lowercase() }
                    "questions" -> source.sortedWith(compareByDescending<LibraryBook> { it.total }.thenBy { it.name.lowercase() })
                    "progress_desc" -> source.sortedWith(compareByDescending<LibraryBook> { if (it.total == 0) 0.0 else it.seen.toDouble() / it.total }.thenBy { it.name.lowercase() })
                    "progress_asc" -> source.sortedWith(compareBy<LibraryBook> { if (it.total == 0) 0.0 else it.seen.toDouble() / it.total }.thenBy { it.name.lowercase() })
                    else -> source.sortedBy { it.name.lowercase() }
                }
            }
''',
]

new_sort = '''            val sortedBooks = run {
                val q = searchQuery.trim().lowercase()
                val filtered = if (q.isEmpty()) list.orEmpty() else list.orEmpty().filter { it.name.lowercase().contains(q) }
                when (sortOrder) {
                    "name_desc" -> filtered.sortedByDescending { it.name.lowercase() }
                    "questions" -> filtered.sortedWith(compareByDescending<LibraryBook> { it.total }.thenBy { it.name.lowercase() })
                    "progress_desc" -> filtered.sortedWith(compareByDescending<LibraryBook> { if (it.total == 0) 0.0 else it.seen.toDouble() / it.total }.thenBy { it.name.lowercase() })
                    "progress_asc" -> filtered.sortedWith(compareBy<LibraryBook> { if (it.total == 0) 0.0 else it.seen.toDouble() / it.total }.thenBy { it.name.lowercase() })
                    else -> filtered.sortedBy { it.name.lowercase() }
                }
            }
'''

applied_sort = False
for old in old_sort_blocks:
    if old in source:
        source = source.replace(old, new_sort, 1)
        applied_sort = True
        break

if not applied_sort:
    # Try to inject filter into any existing sortedBooks block
    if "val sortedBooks" in source and "searchQuery" in source:
        # already partially there
        pass
    elif "items(list.orEmpty()" in source:
        source = source.replace(
            "items(list.orEmpty()",
            "val sortedBooks = list.orEmpty().let { src ->\n                val q = searchQuery.trim().lowercase()\n                val filtered = if (q.isEmpty()) src else src.filter { it.name.lowercase().contains(q) }\n                filtered.sortedBy { it.name.lowercase() }\n            }\n            items(sortedBooks",
            1,
        )

# ---------------------------------------------------------------------------
# 4. Insert the SearchAndSortBar into the LazyColumn (before overall progress)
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

if "key = \"search_sort\"" not in source:
    # Prefer before overall_progress
    if 'item(key = "overall_progress")' in source:
        source = source.replace(
            'item(key = "overall_progress")',
            bar_call + '            item(key = "overall_progress")',
            1,
        )
    elif "if (!list.isNullOrEmpty())" in source:
        source = source.replace(
            "if (!list.isNullOrEmpty()) {",
            bar_call + "            if (!list.isNullOrEmpty()) {",
            1,
        )
    else:
        # last resort before first items(
        idx = source.find("items(")
        if idx > 0:
            source = source[:idx] + bar_call + source[idx:]

path.write_text(source, encoding="utf-8")
print("Library search bar + proper sort menu applied.")
