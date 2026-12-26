"""Visual polish for FactsScreen — UI only, no study/round logic changes."""
from pathlib import Path

path = Path("MCQBooks/app/src/main/java/com/mcqbooks/study/ui/facts/FactsScreen.kt")
source = path.read_text(encoding="utf-8")

def ensure_import(src: str, imp: str) -> str:
    if imp in src:
        return src
    last = src.rfind("\nimport ")
    if last < 0:
        return src
    end = src.find("\n", last + 1)
    return src[:end + 1] + imp + "\n" + src[end + 1:]

for imp in [
    "import androidx.compose.material3.FilterChip",
    "import androidx.compose.material3.FilterChipDefaults",
    "import androidx.compose.material3.LinearProgressIndicator",
    "import androidx.compose.foundation.layout.heightIn",
    "import androidx.compose.foundation.shape.RoundedCornerShape",
    "import androidx.compose.ui.text.font.FontWeight",
]:
    source = ensure_import(source, imp)

# ---------------------------------------------------------------------------
# 1. Tab row: Button/OutlinedButton → FilterChip (same onClick / state)
# ---------------------------------------------------------------------------
old_tabs = '''                    listOf("Today", "Books", "Forgot", "Deleted", "Easy to forget", "By drug", "Pathology", "All tables", "Search").forEach { label ->
                        if (tab == label) Button(onClick = { tab = label }) { Text(label) } else OutlinedButton(onClick = { tab = label }) { Text(label) }
                    }'''

# tolerate slight whitespace differences
if old_tabs not in source:
    # try multiline flexible match
    import re
    m = re.search(
        r'listOf\("Today".*?\)\.forEach \{ label ->\s*'
        r'if \(tab == label\) Button\(onClick = \{ tab = label \}\) \{ Text\(label\) \} else OutlinedButton\(onClick = \{ tab = label \}\) \{ Text\(label\) \}\s*'
        r'\}',
        source,
        re.S,
    )
    if m:
        new_tabs = '''listOf("Today", "Books", "Forgot", "Deleted", "Easy to forget", "By drug", "Pathology", "All tables", "Search").forEach { label ->
                        FilterChip(
                            selected = tab == label,
                            onClick = { tab = label },
                            label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            ),
                        )
                    }'''
        source = source[:m.start()] + new_tabs + source[m.end():]
        print("Tabs -> FilterChip")
    else:
        print("WARNING: tab row pattern not found")
else:
    source = source.replace(old_tabs, '''                    listOf("Today", "Books", "Forgot", "Deleted", "Easy to forget", "By drug", "Pathology", "All tables", "Search").forEach { label ->
                        FilterChip(
                            selected = tab == label,
                            onClick = { tab = label },
                            label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            ),
                        )
                    }''', 1)
    print("Tabs -> FilterChip")

# ---------------------------------------------------------------------------
# 2. Round header strip — clearer, still same buttons/actions
# ---------------------------------------------------------------------------
old_round = 'Text("Round $round", style = MaterialTheme.typography.titleSmall)'
if old_round in source:
    source = source.replace(
        old_round,
        'Text("Round $round", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)',
        1,
    )
    print("Round title emphasized")

# ---------------------------------------------------------------------------
# 3. TopicList: progress line + refined cards (same Checkbox / repo calls)
# ---------------------------------------------------------------------------
old_topic_progress = 'Text("$doneCount of ${keys.size} topics done", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)'
if old_topic_progress in source:
    source = source.replace(
        old_topic_progress,
        '''Column(Modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("$doneCount of ${keys.size} topics done", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                val pct = if (keys.isEmpty()) 0 else (doneCount * 100 / keys.size)
                Text("$pct%", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
            }
            LinearProgressIndicator(
                progress = { if (keys.isEmpty()) 0f else doneCount.toFloat() / keys.size.toFloat() },
                modifier = Modifier.fillMaxWidth().heightIn(min = 6.dp, max = 6.dp),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            )
        }''',
        1,
    )
    print("TopicList progress bar added")

old_topic_card = '''            Card(Modifier.fillMaxWidth().clickable { onOpen(key) }, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                Row(Modifier.fillMaxWidth().padding(9.dp), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(done, {
                val changed = it != done
                done = it
                if (changed) doneCount = (doneCount + if (it) 1 else -1).coerceIn(0, keys.size)
                scope.launch { repo.setTopicDone(round, key.book, key.topic, it, key.chapter) }
            })
                    Column(Modifier.weight(1f)) { Text(key.topic, fontWeight = FontWeight.SemiBold); Text("${key.book} · p.${rows.minOfOrNull { it.page } ?: 0} · ${rows.size} facts · $q questions", style = MaterialTheme.typography.labelSmall) }
                    Text("›", style = MaterialTheme.typography.titleLarge)
                }
            }'''

new_topic_card = '''            Card(
                modifier = Modifier.fillMaxWidth().clickable { onOpen(key) },
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (done) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                    else MaterialTheme.colorScheme.surfaceContainerHigh
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            ) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(done, {
                val changed = it != done
                done = it
                if (changed) doneCount = (doneCount + if (it) 1 else -1).coerceIn(0, keys.size)
                scope.launch { repo.setTopicDone(round, key.book, key.topic, it, key.chapter) }
            })
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(key.topic, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleSmall)
                        Text("${key.book} · p.${rows.minOfOrNull { it.page } ?: 0} · ${rows.size} facts · $q questions", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text("›", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }'''

if old_topic_card in source:
    source = source.replace(old_topic_card, new_topic_card, 1)
    print("Topic cards refined")
else:
    print("WARNING: topic card pattern not found")

# ---------------------------------------------------------------------------
# 4. FactRow card polish (same callbacks)
# ---------------------------------------------------------------------------
old_fact = '''    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(if (reveal) f.displayText() else "Tap to reveal", Modifier.fillMaxWidth().clickable {
                if (hide && !reveal) reveal = true else actionsOpen = !actionsOpen
            }, style = MaterialTheme.typography.bodyLarge)'''

new_fact = '''    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(if (reveal) f.displayText() else "Tap to reveal", Modifier.fillMaxWidth().clickable {
                if (hide && !reveal) reveal = true else actionsOpen = !actionsOpen
            }, style = MaterialTheme.typography.bodyLarge)'''

if old_fact in source:
    source = source.replace(old_fact, new_fact, 1)
    print("FactRow card refined")
else:
    print("WARNING: FactRow pattern not found")

# ---------------------------------------------------------------------------
# 5. Section headers slightly clearer
# ---------------------------------------------------------------------------
old_section = '''    Card(Modifier.fillMaxWidth().clickable(onClick = onClick), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) { Text(title, fontWeight = FontWeight.SemiBold);'''

if old_section in source:
    source = source.replace(
        old_section,
        '''    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) { Text(title, fontWeight = FontWeight.SemiBold);''',
        1,
    )
    print("Section headers refined")

# ---------------------------------------------------------------------------
# 6. Main screen title weight
# ---------------------------------------------------------------------------
# "Facts" headline — leave logic alone; optional typography bump is risky due to long lines.
# Skip if ambiguous.

path.write_text(source, encoding="utf-8")
print("Facts visual polish applied (UI only).")
