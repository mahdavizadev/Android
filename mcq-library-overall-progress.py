from pathlib import Path

path = Path("MCQBooks/app/src/main/java/com/mcqbooks/study/ui/library/LibraryScreen.kt")
source = path.read_text(encoding="utf-8")

# ---------------------------------------------------------------------------
# Ensure imports
# ---------------------------------------------------------------------------
def ensure_import(src: str, imp: str) -> str:
    if imp in src:
        return src
    last = src.rfind("\nimport ")
    if last < 0:
        return src
    end_of_line = src.find("\n", last + 1)
    return src[:end_of_line + 1] + imp + "\n" + src[end_of_line + 1:]

source = ensure_import(source, "import androidx.compose.material3.LinearProgressIndicator")
source = ensure_import(source, "import androidx.compose.foundation.layout.fillMaxWidth")
source = ensure_import(source, "import androidx.compose.foundation.layout.padding")
source = ensure_import(source, "import androidx.compose.foundation.layout.Column")
source = ensure_import(source, "import androidx.compose.foundation.layout.Row")
source = ensure_import(source, "import androidx.compose.foundation.layout.Arrangement")
source = ensure_import(source, "import androidx.compose.foundation.layout.Spacer")
source = ensure_import(source, "import androidx.compose.foundation.layout.height")
source = ensure_import(source, "import androidx.compose.ui.Alignment")
source = ensure_import(source, "import androidx.compose.ui.text.font.FontWeight")
source = ensure_import(source, "import androidx.compose.ui.unit.dp")

# ---------------------------------------------------------------------------
# 1. Add OverallProgressHeader composable (before BookCard)
# ---------------------------------------------------------------------------
header_fn = '''
@Composable
private fun OverallProgressHeader(books: List<LibraryBook>) {
    val totalQuestions = books.sumOf { it.total }
    val seenQuestions = books.sumOf { it.seen }
    val starredQuestions = books.sumOf { it.starred }
    val progress = if (totalQuestions == 0) 0f else seenQuestions.toFloat() / totalQuestions.toFloat()
    val progressPct = (progress * 100).toInt()
    val bookCount = books.size

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "$bookCount books",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "$seenQuestions / $totalQuestions questions",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Text(
                    text = "$progressPct%",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            LinearProgressIndicator(
                progress = { progress.coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp),
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                color = MaterialTheme.colorScheme.primary,
            )

            if (starredQuestions > 0) {
                Text(
                    text = "$starredQuestions starred",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

'''

# Insert the header function just before BookCard
marker = "@Composable\nprivate fun BookCard("
if marker not in source:
    raise SystemExit("Could not find BookCard to insert OverallProgressHeader before it")
if "OverallProgressHeader" not in source:
    source = source.replace(marker, header_fn + marker, 1)

# ---------------------------------------------------------------------------
# 2. Insert the header into the LazyColumn items area
# ---------------------------------------------------------------------------
# Look for the common pattern after the empty check / before items()
insertion_patterns = [
    # Pattern from library-management + compact
    ('''            if (list != null && list.isEmpty()) item(key = "empty") { EmptyLibrary() }
            val sortedBooks=run {''',
     '''            if (list != null && list.isEmpty()) item(key = "empty") { EmptyLibrary() }
            // Overall progress across all books
            if (!list.isNullOrEmpty()) {
                item(key = "overall_progress") {
                    OverallProgressHeader(books = list.orEmpty())
                }
            }
            val sortedBooks=run {'''),

    ('''            if (list != null && list.isEmpty()) {
                item(key = "empty") { EmptyLibrary() }
            }
            items(list.orEmpty(), key = { it.id }) { book ->''',
     '''            if (list != null && list.isEmpty()) {
                item(key = "empty") { EmptyLibrary() }
            }
            if (!list.isNullOrEmpty()) {
                item(key = "overall_progress") {
                    OverallProgressHeader(books = list.orEmpty())
                }
            }
            items(list.orEmpty(), key = { it.id }) { book ->'''),

    ('''            items(list.orEmpty(), key = { it.id }) { book ->''',
     '''            if (!list.isNullOrEmpty()) {
                item(key = "overall_progress") {
                    OverallProgressHeader(books = list.orEmpty())
                }
            }
            items(list.orEmpty(), key = { it.id }) { book ->'''),
]

applied = False
for old, new in insertion_patterns:
    if old in source:
        source = source.replace(old, new, 1)
        applied = True
        break

if not applied:
    # Last resort: try to find any "items(" that uses list
    idx = source.find("items(")
    if idx < 0:
        raise SystemExit("Could not find a place to insert OverallProgressHeader in the list")
    # Insert just before the first items( call inside the LazyColumn
    # This is a weak fallback
    print("WARNING: used fallback insertion point for OverallProgressHeader")
    source = source[:idx] + '''if (!list.isNullOrEmpty()) {
                item(key = "overall_progress") {
                    OverallProgressHeader(books = list.orEmpty())
                }
            }
            ''' + source[idx:]

path.write_text(source, encoding="utf-8")
print("Overall library progress header applied.")
