"""Visual polish for FactsScreen — UI only, no study/round logic changes."""
from pathlib import Path
import re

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
    "import androidx.compose.foundation.shape.RoundedCornerShape",
    "import androidx.compose.ui.text.font.FontWeight",
]:
    source = ensure_import(source, imp)

# ---------------------------------------------------------------------------
# 1. Tab row → FilterChip
# ---------------------------------------------------------------------------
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

# ---------------------------------------------------------------------------
# 2. Round title emphasis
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
# 3. TopicList progress text — keep simple (no LinearProgressIndicator)
# ---------------------------------------------------------------------------
old_topic_progress = 'Text("$doneCount of ${keys.size} topics done", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)'
if old_topic_progress in source:
    source = source.replace(
        old_topic_progress,
        'Text("$doneCount of ${keys.size} topics done · ${if (keys.isEmpty()) 0 else (doneCount * 100 / keys.size)}%", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.SemiBold)',
        1,
    )
    print("TopicList progress text refined")

# ---------------------------------------------------------------------------
# 4. Topic cards — softer surface; keep Checkbox + repo logic identical
# ---------------------------------------------------------------------------
old_card_open = 'Card(Modifier.fillMaxWidth().clickable { onOpen(key) }, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {'
new_card_open = 'Card(Modifier.fillMaxWidth().clickable { onOpen(key) }, shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = if (done) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f) else MaterialTheme.colorScheme.surfaceContainerHigh)) {'
if old_card_open in source:
    source = source.replace(old_card_open, new_card_open, 1)
    print("Topic card colors/shape refined")
else:
    print("WARNING: topic card open pattern not found")

old_pad = 'Row(Modifier.fillMaxWidth().padding(9.dp), verticalAlignment = Alignment.CenterVertically)'
new_pad = 'Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically)'
if old_pad in source:
    source = source.replace(old_pad, new_pad, 1)
    print("Topic card padding refined")

# ---------------------------------------------------------------------------
# 5. FactRow surface
# ---------------------------------------------------------------------------
old_fact = 'Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {'
new_fact = 'Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {'
if old_fact in source:
    source = source.replace(old_fact, new_fact, 1)
    print("FactRow card refined")
else:
    print("WARNING: FactRow pattern not found")

old_fact_pad = 'Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp))'
new_fact_pad = 'Column(Modifier.padding(horizontal = 12.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp))'
if old_fact_pad in source:
    source = source.replace(old_fact_pad, new_fact_pad, 1)
    print("FactRow padding refined")

# ---------------------------------------------------------------------------
# 6. Section headers
# ---------------------------------------------------------------------------
old_section = 'Card(Modifier.fillMaxWidth().clickable(onClick = onClick), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {'
new_section = 'Card(Modifier.fillMaxWidth().clickable(onClick = onClick), shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {'
if old_section in source:
    source = source.replace(old_section, new_section, 1)
    print("Section headers refined")

path.write_text(source, encoding="utf-8")
print("Facts visual polish applied (UI only, conservative).")
