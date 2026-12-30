from pathlib import Path

path = Path("MCQBooks/app/src/main/java/com/mcqbooks/study/ui/library/LibraryScreen.kt")
source = path.read_text(encoding="utf-8")

# ---------------------------------------------------------------------------
# 1. Refined BookCard — cleaner hierarchy, circular progress, better spacing
# ---------------------------------------------------------------------------
start = source.find("@Composable\nprivate fun BookCard(")
end = source.find("\n@Composable\nprivate fun ImportCard", start)
if start < 0 or end < 0:
    # Fallback: try after the compact version which may already exist
    start = source.find("@Composable\nprivate fun BookCard(")
    end = source.find("\n@Composable\nprivate fun", start + 20)
    if start < 0 or end < 0:
        raise SystemExit("Could not locate BookCard function")

new_card = '''@Composable
private fun BookCard(book: LibraryBook, onClick: () -> Unit, onRename: () -> Unit) {
    val total = rememberAnimatedInt(book.total)
    val progress = if (book.total == 0) 0f else book.seen.toFloat() / book.total.toFloat()
    val progressPct = (progress * 100).toInt()

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Top row: name + rename | circular progress
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = book.name,
                            style = MaterialTheme.typography.titleMedium.copy(
                                textDirection = TextDirection.Content,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "\u270e",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                            modifier = Modifier
                                .clickable(onClick = onRename)
                                .padding(4.dp),
                        )
                    }
                    Text(
                        text = stringResource(R.string.ui_book_chapters, book.chapters),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                // Circular progress with percentage in the center
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(52.dp),
                ) {
                    CircularProgressIndicator(
                        progress = { progress.coerceIn(0f, 1f) },
                        modifier = Modifier.size(52.dp),
                        strokeWidth = 4.dp,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = if (book.total == 0) "\u2014" else "$progressPct%",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }

            // Empty book hint
            if (book.total == 0) {
                Text(
                    text = stringResource(R.string.book_empty_hint),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
            }

            // Soft progress bar
            SoftProgress(progress)

            // Bottom stats row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.book_seen, book.seen, book.total),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                StatusPill(
                    text = stringResource(R.string.ui_starred_count, book.starred),
                    icon = R.drawable.ic_ui_star,
                    tone = PillTone.Neutral,
                )
            }
        }
    }
}
'''

source = source[:start] + new_card + source[end:]

# ---------------------------------------------------------------------------
# 2. Ensure necessary imports exist
# ---------------------------------------------------------------------------
def ensure_import(src: str, imp: str) -> str:
    if imp in src:
        return src
    # Insert after the last import
    last = src.rfind("\nimport ")
    if last < 0:
        return src
    end_of_line = src.find("\n", last + 1)
    return src[:end_of_line + 1] + imp + "\n" + src[end_of_line + 1:]

source = ensure_import(source, "import androidx.compose.material3.CircularProgressIndicator")
source = ensure_import(source, "import androidx.compose.foundation.layout.size")
source = ensure_import(source, "import androidx.compose.ui.text.style.TextOverflow")
source = ensure_import(source, "import androidx.compose.ui.text.font.FontWeight")

# ---------------------------------------------------------------------------
# 3. Slightly cleaner top bar title (remove the sortOrder suffix if present)
# ---------------------------------------------------------------------------
old_title = '''                    Text(
                        text = stringResource(R.string.library_title) + " \u00b7 " + sortOrder,
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable {
                            sortOrder = if (sortOrder == "name_asc") "name_desc"
                                else if (sortOrder == "name_desc") "questions"
                                else if (sortOrder == "questions") "progress_desc"
                                else if (sortOrder == "progress_desc") "progress_asc"
                                else "name_asc"
                        },
                    )'''

new_title = '''                    Text(
                        text = stringResource(R.string.library_title),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                    )'''

if old_title in source:
    source = source.replace(old_title, new_title, 1)
else:
    # Already clean or different form — leave it
    pass

path.write_text(source, encoding="utf-8")
print("Library visual polish applied: refined BookCard + cleaner header.")
