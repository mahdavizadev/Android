"""Facts flexible rounds — applied AFTER facts-round-progress patch.

Round 1 → 2: every chapter Done.
Round 2+ → next: only chapters with starred facts need Done.
Adds study focus chips (Starred only / Stars + 25% other).
"""
from pathlib import Path
import re

path = Path("MCQBooks/app/src/main/java/com/mcqbooks/study/ui/facts/FactsReaderScreen.kt")
source = path.read_text(encoding="utf-8")

def ensure_import(src: str, imp: str) -> str:
    if imp in src:
        return src
    last = src.rfind("\nimport ")
    if last < 0:
        return src
    end = src.find("\n", last + 1)
    return src[:end + 1] + imp + "\n" + src[end + 1:]

# Strip a bad nested helper from earlier attempts
source = re.sub(
    r"\nprivate fun factsForStudyFocus\([\s\S]*?\n\}\n",
    "\n",
    source,
    count=1,
)
# Also strip non-private nested copy if present inside composable (best-effort)
source = re.sub(
    r"\nfun factsForStudyFocus\([\s\S]*?\n\}\n",
    "\n",
    source,
    count=1,
)

source = ensure_import(source, "import androidx.compose.runtime.saveable.rememberSaveable")
source = ensure_import(source, "import androidx.compose.foundation.horizontalScroll")
source = ensure_import(source, "import androidx.compose.foundation.rememberScrollState")
source = ensure_import(source, "import kotlin.random.Random")

if "trySetRound" not in source:
    raise SystemExit("trySetRound not found — run facts-round-progress patch first")

anchor = "val allChaptersDoneForRound = incompleteForRound.isEmpty() && active.isNotEmpty()"
if anchor not in source:
    raise SystemExit("allChaptersDoneForRound anchor not found")

if "incompleteStarredForRound" not in source:
    extra = '''
    // Round 2+: only chapters that still have starred facts need to be Done.
    val incompleteStarredForRound = remember(active, chapterDone, round) {
        active
            .map { it.book to it.chapter }
            .distinct()
            .filter { (b, ch) ->
                val hasStars = active.any { it.book == b && it.chapter == ch && it.displayStars() > 0 }
                if (!hasStars) false
                else chapterDone.none { it.roundNumber == round && it.book == b && it.chapter == ch && it.done }
            }
            .sortedWith(compareBy({ it.first.lowercase() }, { it.second }))
    }
    val allStarredChaptersDoneForRound = incompleteStarredForRound.isEmpty() && active.isNotEmpty()
    val canAdvanceRound = if (round <= 1) allChaptersDoneForRound else allStarredChaptersDoneForRound
'''
    source = source.replace(anchor, anchor + extra, 1)
    print("Starred incompletes + canAdvanceRound added")
else:
    print("Starred incompletes already present")

old_gate = '''        if (!allChaptersDoneForRound) {
            val sample = incompleteForRound.take(5).joinToString("; ") { (b, ch) ->
                if (ch == 0) "$b · unchaptered" else "$b · ch.$ch"
            }
            val more = if (incompleteForRound.size > 5) " (+${incompleteForRound.size - 5} more)" else ""
            message = "Finish every chapter in round $round first ($booksDoneCount/${books.size} books done). Still open: $sample$more"
            return
        }'''

new_gate = '''        if (!canAdvanceRound) {
            if (round <= 1) {
                val sample = incompleteForRound.take(5).joinToString("; ") { (b, ch) ->
                    if (ch == 0) "$b · unchaptered" else "$b · ch.$ch"
                }
                val more = if (incompleteForRound.size > 5) " (+${incompleteForRound.size - 5} more)" else ""
                message = "Round 1 needs every chapter Done before round 2 ($booksDoneCount/${books.size} books). Still open: $sample$more"
            } else {
                val sample = incompleteStarredForRound.take(5).joinToString("; ") { (b, ch) ->
                    if (ch == 0) "$b · unchaptered" else "$b · ch.$ch"
                }
                val more = if (incompleteStarredForRound.size > 5) " (+${incompleteStarredForRound.size - 5} more)" else ""
                message = "Round $round → next: finish chapters that still have stars ($sample$more). Non-starred chapters are optional."
            }
            return
        }'''

if old_gate in source:
    source = source.replace(old_gate, new_gate, 1)
    print("trySetRound gate updated")
elif "if (!canAdvanceRound)" in source:
    print("trySetRound gate already flexible")
else:
    m = re.search(r'if \(!allChaptersDoneForRound\) \{.*?return\n        \}', source, re.S)
    if not m:
        raise SystemExit("Could not patch trySetRound gate")
    source = source[:m.start()] + new_gate.strip() + source[m.end():]
    print("trySetRound gate updated (regex)")

if "n == round + 1 && allChaptersDoneForRound" in source:
    source = source.replace(
        "enabled = n <= round || (n == round + 1 && allChaptersDoneForRound)",
        "enabled = n <= round || (n == round + 1 && canAdvanceRound)",
        1,
    )
    print("Chip enablement uses canAdvanceRound")

old_msg_snip = "Round $round complete for all books — you can move to the next round."
if old_msg_snip in source:
    source = source.replace(
        '''                        Text(
                            if (allChaptersDoneForRound) "Round $round complete for all books — you can move to the next round."
                            else "Round $round progress: $booksDoneCount/${books.size} books fully done. Next round unlocks when every chapter is Done.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 4.dp),
                        )''',
        '''                        Text(
                            when {
                                canAdvanceRound -> "Round $round ready — you can move to the next round."
                                round <= 1 -> "Round 1: mark every chapter Done (see all facts). Progress: $booksDoneCount/${books.size} books."
                                else -> "Round $round: mark Done on chapters that still have stars (${incompleteStarredForRound.size} left). Optional non-starred study below."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 4.dp),
                        )''',
        1,
    )
    print("Progress subtitle updated")

if "var studyFocus" not in source and "var hardMarks by remember" in source:
    source = source.replace(
        "var hardMarks by remember",
        'var studyFocus by rememberSaveable { mutableStateOf("starred") }\n    var hardMarks by remember',
        1,
    )
    print("studyFocus state added")

if "Starred only" not in source and "var studyFocus" in source:
    marker = "modifier = Modifier.padding(bottom = 4.dp),\n                        )"
    chips_ui = '''
                        if (round >= 2) {
                            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = studyFocus == "starred",
                                    onClick = { studyFocus = "starred" },
                                    label = { Text("Starred only") },
                                )
                                FilterChip(
                                    selected = studyFocus == "starred_plus",
                                    onClick = { studyFocus = "starred_plus" },
                                    label = { Text("Stars + 25% other") },
                                )
                            }
                        }
'''
    if marker in source:
        source = source.replace(marker, marker + chips_ui, 1)
        print("Study focus chips added")

# File-scope helper only (append once at EOF)
if "fun factsForStudyFocus(" not in source:
    helper = '''

private fun factsForStudyFocus(
    facts: List<FactEntity>,
    focus: String,
    round: Int,
    book: String,
    chapter: Int,
): List<FactEntity> {
    if (round <= 1 || focus == "all") return facts
    val starred = facts.filter { it.displayStars() > 0 }
    if (focus == "starred") return starred.ifEmpty { facts }
    val non = facts.filter { it.displayStars() <= 0 }
    val seed = (book + "/" + chapter + "/" + round).hashCode()
    val sample = non.shuffled(Random(seed.toLong())).take(
        ((non.size * 0.25).toInt()).coerceAtLeast(if (non.isEmpty()) 0 else 1)
    )
    return (starred + sample).distinctBy { it.id }.sortedBy { it.sortOrder }
}
'''
    source = source.rstrip() + helper + "\n"
    print("factsForStudyFocus helper appended at file scope")

if "canAdvanceRound" not in source:
    raise SystemExit("canAdvanceRound missing after patch")

path.write_text(source, encoding="utf-8")
print("Facts flexible rounds applied.")
