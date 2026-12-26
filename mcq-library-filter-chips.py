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
    "import androidx.compose.material3.FilterChip",
    "import androidx.compose.material3.FilterChipDefaults",
    "import androidx.compose.foundation.layout.PaddingValues",
    "import androidx.compose.foundation.lazy.LazyRow",
    "import androidx.compose.foundation.lazy.items",
    "import androidx.compose.foundation.layout.fillMaxWidth",
    "import androidx.compose.foundation.layout.padding",
    "import androidx.compose.runtime.mutableStateOf",
    "import androidx.compose.runtime.remember",
    "import androidx.compose.runtime.getValue",
    "import androidx.compose.runtime.setValue",
    "import androidx.compose.runtime.saveable.rememberSaveable",
    "import androidx.compose.ui.unit.dp",
]:
    source = ensure_import(source, imp)

# ---------------------------------------------------------------------------
# 1. State for filter
# ---------------------------------------------------------------------------
if "var filterMode" not in source:
    # Place near other library state vars
    for anchor in [
        "    var showSortMenu by remember { mutableStateOf(false) }\n",
        "    var sortOrder by rememberSaveable { mutableStateOf(\"name_asc\") }\n",
        "    var searchQuery by rememberSaveable { mutableStateOf(\"\") }\n",
    ]:
        if anchor in source:
            source = source.replace(
                anchor,
                anchor + "    var filterMode by rememberSaveable { mutableStateOf(\"all\") }\n",
                1,
            )
            break

# ---------------------------------------------------------------------------
# 2. FilterChipsBar composable
# ---------------------------------------------------------------------------
chips_fn = '''
@Composable
private fun FilterChipsBar(
    filterMode: String,
    onFilterChange: (String) -> Unit,
) {
    val options = listOf(
        "all" to "All",
        "in_progress" to "In progress",
        "completed" to "Completed",
        "starred" to "Starred",
    )
    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
        contentPadding = PaddingValues(horizontal = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(options) { (key, label) ->
            FilterChip(
                selected = filterMode == key,
                onClick = { onFilterChange(key) },
                label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ),
            )
        }
    }
}

'''

if "fun FilterChipsBar" not in source:
    for marker in [
        "@Composable\nprivate fun SearchAndSortBar",
        "@Composable\nprivate fun OverallProgressHeader",
        "@Composable\nprivate fun BookCard(",
    ]:
        if marker in source:
            source = source.replace(marker, chips_fn + marker, 1)
            break
    else:
        raise SystemExit("Could not find insertion point for FilterChipsBar")

# ---------------------------------------------------------------------------
# 3. Apply filter inside the sortedBooks / filtered list logic
# ---------------------------------------------------------------------------
# We look for the existing search+sort block and extend the filter chain.
old_filter_blocks = [
'''            val sortedBooks = run {
                val q = searchQuery.trim().lowercase()
                val filtered = if (q.isEmpty()) list.orEmpty() else list.orEmpty().filter { it.name.lowercase().contains(q) }
                when (sortOrder) {
''',
'''            val sortedBooks=run {
                val q = searchQuery.trim().lowercase()
                val filtered = if (q.isEmpty()) list.orEmpty() else list.orEmpty().filter { it.name.lowercase().contains(q) }
                when (sortOrder) {
''',
]

new_filter = '''            val sortedBooks = run {
                val q = searchQuery.trim().lowercase()
                var filtered = if (q.isEmpty()) list.orEmpty() else list.orEmpty().filter { it.name.lowercase().contains(q) }
                filtered = when (filterMode) {
                    "in_progress" -> filtered.filter { it.total > 0 && it.seen > 0 && it.seen < it.total }
                    "completed" -> filtered.filter { it.total > 0 && it.seen >= it.total }
                    "starred" -> filtered.filter { it.starred > 0 }
                    else -> filtered
                }
                when (sortOrder) {
'''

applied = False
for old in old_filter_blocks:
    if old in source:
        source = source.replace(old, new_filter, 1)
        applied = True
        break

if not applied:
    # Fallback: try to find any "val sortedBooks" and inject after the search filter line
    if "val sortedBooks" in source and "filterMode" in source:
        pass  # maybe already applied
    elif "val sortedBooks" in source:
        # inject a simple filter after the first filtered assignment if present
        if "val filtered = if (q.isEmpty())" in source:
            source = source.replace(
                "val filtered = if (q.isEmpty()) list.orEmpty() else list.orEmpty().filter { it.name.lowercase().contains(q) }",
                "var filtered = if (q.isEmpty()) list.orEmpty() else list.orEmpty().filter { it.name.lowercase().contains(q) }\n                filtered = when (filterMode) {\n                    \"in_progress\" -> filtered.filter { it.total > 0 && it.seen > 0 && it.seen < it.total }\n                    \"completed\" -> filtered.filter { it.total > 0 && it.seen >= it.total }\n                    \"starred\" -> filtered.filter { it.starred > 0 }\n                    else -> filtered\n                }",
                1,
            )
            applied = True

if not applied:
    print("WARNING: could not wire filterMode into sortedBooks; chips UI will still appear")

# ---------------------------------------------------------------------------
# 4. Insert FilterChipsBar into the LazyColumn (after search_sort, before overall)
# ---------------------------------------------------------------------------
chips_call = '''            item(key = "filter_chips") {
                FilterChipsBar(
                    filterMode = filterMode,
                    onFilterChange = { filterMode = it },
                )
            }
'''

if 'key = "filter_chips"' not in source:
    if 'key = "search_sort"' in source:
        # Insert right after the search_sort item block is hard; put before overall_progress
        if 'item(key = "overall_progress")' in source:
            source = source.replace(
                'item(key = "overall_progress")',
                chips_call + '            item(key = "overall_progress")',
                1,
            )
        else:
            source = source.replace(
                'item(key = "search_sort")',
                'item(key = "search_sort")' ,  # no-op safety
                1,
            )
            # append after search bar call if we can find the closing of that item
            idx = source.find('key = "search_sort"')
            if idx > 0:
                # find end of that item { ... }
                # simpler: insert chips before overall or before items
                pass
            if 'item(key = "overall_progress")' not in source:
                # put after SearchAndSortBar call site
                source = source.replace(
                    "onShowSortMenu = { showSortMenu = it },\n                )\n            }",
                    "onShowSortMenu = { showSortMenu = it },\n                )\n            }\n" + chips_call,
                    1,
                )
    elif 'item(key = "overall_progress")' in source:
        source = source.replace(
            'item(key = "overall_progress")',
            chips_call + '            item(key = "overall_progress")',
            1,
        )
    else:
        idx = source.find("items(")
        if idx > 0:
            source = source[:idx] + chips_call + source[idx:]

path.write_text(source, encoding="utf-8")
print("Library filter chips applied.")
