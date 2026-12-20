from pathlib import Path

path = Path("MCQBooks/app/src/main/java/com/mcqbooks/study/ui/library/LibraryScreen.kt")
source = path.read_text(encoding="utf-8")
imports = [
    "import androidx.compose.material.icons.Icons",
    "import androidx.compose.material.icons.outlined.Edit",
    "import androidx.compose.material3.Icon",
    "import androidx.compose.material3.IconButton",
]
package_line = "package com.mcqbooks.study.ui.library\\n"
if package_line not in source:
    raise SystemExit("Could not locate LibraryScreen package declaration")
for line in imports:
    if line not in source:
        source = source.replace(package_line, package_line + line + "\\n", 1)
start = source.find("@Composable\nprivate fun BookCard(")
end = source.find("\n@Composable\nprivate fun ImportCard", start)
if start < 0 or end < 0:
    raise SystemExit("Could not locate the complete BookCard function")

replacement = '''@Composable
private fun BookCard(book: LibraryBook, onClick: () -> Unit, onRename: () -> Unit) {
    val total = rememberAnimatedInt(book.total)
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Dimens.corner))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(Dimens.corner),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = Dimens.md, vertical = Dimens.sm),
            verticalArrangement = Arrangement.spacedBy(Dimens.xs),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.sm),
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = book.name,
                        style = MaterialTheme.typography.titleMedium.copy(textDirection = TextDirection.Content),
                        modifier = Modifier.fillMaxWidth(),
                        maxLines = 1,
                    )
                    Text(
                        text = stringResource(R.string.ui_book_chapters, book.chapters),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(0.dp)) {
                    Text(
                        text = total.toString(),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = stringResource(R.string.ui_questions_word),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (book.total == 0) {
                Text(
                    text = stringResource(R.string.book_empty_hint),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            SoftProgress(if (book.total == 0) 0f else book.seen.toFloat() / book.total)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.book_seen, book.seen, book.total),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                IconButton(onClick = onRename) {
                    Icon(
                        imageVector = Icons.Outlined.Edit,
                        contentDescription = "Rename book",
                        modifier = Modifier.size(18.dp),
                    )
                }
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

path.write_text(source[:start] + replacement + source[end:], encoding="utf-8")
print("Compact book cards applied.")
