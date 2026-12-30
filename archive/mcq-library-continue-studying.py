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
    "import androidx.compose.ui.platform.LocalContext",
    "import android.content.Context",
]:
    source = ensure_import(source, imp)

# ---------------------------------------------------------------------------
# ContinueStudyingCard composable
# ---------------------------------------------------------------------------
card_fn = '''
@Composable
private fun ContinueStudyingCard(
    book: LibraryBook,
    onContinue: () -> Unit,
) {
    val progress = if (book.total == 0) 0f else book.seen.toFloat() / book.total.toFloat()
    val progressPct = (progress * 100).toInt()
    val remaining = (book.total - book.seen).coerceAtLeast(0)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onContinue),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f)
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "Continue studying",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.8f),
                )
                Text(
                    text = book.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "$progressPct% \u00b7 $remaining left",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.75f),
                )
            }
            Text(
                text = "\u25b6",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
            )
        }
    }
}

'''

if "fun ContinueStudyingCard" not in source:
    for marker in [
        "@Composable\nprivate fun FilterChipsBar",
        "@Composable\nprivate fun SearchAndSortBar",
        "@Composable\nprivate fun OverallProgressHeader",
        "@Composable\nprivate fun BookCard(",
    ]:
        if marker in source:
            source = source.replace(marker, card_fn + marker, 1)
            break
    else:
        raise SystemExit("Could not find insertion point for ContinueStudyingCard")

# ---------------------------------------------------------------------------
# Remember last opened book + compute continue candidate
# ---------------------------------------------------------------------------
# Inject LocalContext near top of LibraryScreen body if missing
if "val context = LocalContext.current" not in source:
    # after tick = rememberTick
    if "val tick = rememberTick(haptics)" in source:
        source = source.replace(
            "val tick = rememberTick(haptics)\n",
            "val tick = rememberTick(haptics)\n    val context = LocalContext.current\n",
            1,
        )
    else:
        source = source.replace(
            "val books by viewModel.libraryBooks.collectAsStateWithLifecycle()\n",
            "val books by viewModel.libraryBooks.collectAsStateWithLifecycle()\n    val context = LocalContext.current\n",
            1,
        )

# Helper: save last book when opening — wrap existing onOpenBook calls in list
# We change BookCard onClick and continue card to persist last id.

# Insert continue card item after overall_progress / before search or after search
continue_block = '''            // Continue studying: last opened in-progress, else most progressed incomplete
            val continueBook = run {
                val all = list.orEmpty()
                val prefs = context.getSharedPreferences("library_prefs", Context.MODE_PRIVATE)
                val lastId = prefs.getLong("last_book_id", -1L)
                val last = all.firstOrNull { it.id == lastId && it.total > 0 && it.seen < it.total }
                last ?: all
                    .filter { it.total > 0 && it.seen > 0 && it.seen < it.total }
                    .maxByOrNull { it.seen }
            }
            if (continueBook != null) {
                item(key = "continue_studying") {
                    ContinueStudyingCard(
                        book = continueBook,
                        onContinue = {
                            context.getSharedPreferences("library_prefs", Context.MODE_PRIVATE)
                                .edit()
                                .putLong("last_book_id", continueBook.id)
                                .apply()
                            onOpenBook(continueBook.id)
                        },
                    )
                }
            }
'''

if 'key = "continue_studying"' not in source:
    if 'item(key = "overall_progress")' in source:
        # insert after overall_progress block is hard; put before search_sort or after overall
        # Prefer right after overall_progress item declaration pattern
        source = source.replace(
            'item(key = "overall_progress")',
            'item(key = "overall_progress")',
            1,
        )
        # insert before search_sort if present
        if 'item(key = "search_sort")' in source:
            source = source.replace(
                'item(key = "search_sort")',
                continue_block + '            item(key = "search_sort")',
                1,
            )
        elif 'item(key = "filter_chips")' in source:
            source = source.replace(
                'item(key = "filter_chips")',
                continue_block + '            item(key = "filter_chips")',
                1,
            )
        else:
            # after overall_progress closing is messy; place before val sortedBooks
            if "val sortedBooks" in source:
                source = source.replace(
                    "val sortedBooks",
                    continue_block + "            val sortedBooks",
                    1,
                )
            else:
                raise SystemExit("Could not place Continue studying card")
    elif 'item(key = "search_sort")' in source:
        source = source.replace(
            'item(key = "search_sort")',
            continue_block + '            item(key = "search_sort")',
            1,
        )
    elif "val sortedBooks" in source:
        source = source.replace(
            "val sortedBooks",
            continue_block + "            val sortedBooks",
            1,
        )
    else:
        raise SystemExit("Could not place Continue studying card")

# Persist last_book_id when opening any book from a card
old_click = "BookCard(book,onClick={onOpenBook(book.id)},onRename={renameBook=book;renameText=book.name;renameError=null})"
new_click = (
    "BookCard(book,onClick={"
    "context.getSharedPreferences(\"library_prefs\", Context.MODE_PRIVATE)"
    ".edit().putLong(\"last_book_id\", book.id).apply(); "
    "onOpenBook(book.id)},onRename={renameBook=book;renameText=book.name;renameError=null})"
)
if old_click in source:
    source = source.replace(old_click, new_click, 1)
else:
    # spaced variant
    old2 = "BookCard(book, onClick = { onOpenBook(book.id) }, onRename = { renameBook = book; renameText = book.name; renameError = null })"
    new2 = (
        "BookCard(book, onClick = { "
        "context.getSharedPreferences(\"library_prefs\", Context.MODE_PRIVATE)"
        ".edit().putLong(\"last_book_id\", book.id).apply(); "
        "onOpenBook(book.id) }, onRename = { renameBook = book; renameText = book.name; renameError = null })"
    )
    if old2 in source:
        source = source.replace(old2, new2, 1)
    elif "onOpenBook(book.id)" in source and "last_book_id" not in source:
        source = source.replace(
            "onOpenBook(book.id)",
            "run { context.getSharedPreferences(\"library_prefs\", Context.MODE_PRIVATE).edit().putLong(\"last_book_id\", book.id).apply(); onOpenBook(book.id) }",
            1,
        )

path.write_text(source, encoding="utf-8")
print("Continue studying quick action applied.")
