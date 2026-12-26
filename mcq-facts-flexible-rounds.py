"""Facts flexible rounds — applied AFTER facts-round-progress patch.

Round 1 → 2: still requires every chapter Done (see all questions).
Round 2+ → next: only chapters that have starred facts must be Done.
Adds optional study focus chips: Starred only / Starred + random non-starred sample.
"""
from pathlib import Path
import re

path = Path("MCQBooks/app/src/main/java/com/mcqbooks/study/ui/facts/FactsReaderScreen.kt")
source = path.read_text(encoding="utf-8")

if "incompleteStarredForRound" in source:
    print("Flexible rounds already present")
    raise SystemExit(0)

if "trySetRound" not in source:
    raise SystemExit("trySetRound not found — run facts-round-progress patch first")

# ---------------------------------------------------------------------------
# 1. After incompleteForRound / allChaptersDoneForRound, add starred incompletes
# ---------------------------------------------------------------------------
anchor = "val allChaptersDoneForRound = incompleteForRound.isEmpty() && active.isNotEmpty()"
if anchor not in source:
    raise SystemExit("allChaptersDoneForRound anchor not found")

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

# ---------------------------------------------------------------------------
# 2. trySetRound: use canAdvanceRound + clearer messages
# ---------------------------------------------------------------------------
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
else:
    # softer match
    m = re.search(r'if \(!allChaptersDoneForRound\) \{.*?return\n        \}', source, re.S)
    if not m:
        raise SystemExit("Could not patch trySetRound gate")
    source = source[:m.start()] + new_gate.strip() + source[m.end():]
    print("trySetRound gate updated (regex)")

# Chip enablement: allChaptersDoneForRound → canAdvanceRound
source = source.replace(
    "enabled = n <= round || (n == round + 1 && allChaptersDoneForRound)",
    "enabled = n <= round || (n == round + 1 && canAdvanceRound)",
    1,
)

# Progress subtitle
old_msg = '''                        Text(
                            if (allChaptersDoneForRound) "Round $round complete for all books — you can move to the next round."
                            else "Round $round progress: $booksDoneCount/${books.size} books fully done. Next round unlocks when every chapter is Done.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 4.dp),
                        )'''

new_msg = '''                        Text(
                            when {
                                canAdvanceRound -> "Round $round ready — you can move to the next round."
                                round <= 1 -> "Round 1: mark every chapter Done (see all facts). Progress: $booksDoneCount/${books.size} books."
                                else -> "Round $round: mark Done on chapters that still have stars (${incompleteStarredForRound.size} left). Optional non-starred study below."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 4.dp),
                        )'''

if old_msg in source:
    source = source.replace(old_msg, new_msg, 1)
    print("Progress subtitle updated")
else:
    print("WARNING: progress subtitle pattern not found")

# ---------------------------------------------------------------------------
# 3. Study focus: state + filter for chapter fact list (optional non-starred sample)
# ---------------------------------------------------------------------------
# Inject state near other vars if possible
if "var studyFocus" not in source:
    # after round state is hard; insert near hardMarks
    if "var hardMarks by remember" in source:
        source = source.replace(
            "var hardMarks by remember",
            "var studyFocus by rememberSaveable { mutableStateOf(\"starred\") } // starred | starred_plus\n    var hardMarks by remember",
            1,
        )
        print("studyFocus state added")

# Add chips UI near round chips row — after progress Text is ideal; if not, skip UI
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

if "Starred only" not in source and "studyFocus" in source:
    if "Round $round ready" in source or "Round 1: mark every chapter" in source:
        # insert after the progress Text block's closing paren of Text(...)
        marker = "modifier = Modifier.padding(bottom = 4.dp),\n                        )"
        if marker in source:
            source = source.replace(marker, marker + chips_ui, 1)
            print("Study focus chips added")
        else:
            print("WARNING: could not place study focus chips")

# Helper filter function before isFactHard or at end of file before last brace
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
    // starred_plus: all starred + stable random 25% of non-starred
    val non = facts.filter { it.displayStars() <= 0 }
    val seed = (book + "/" + chapter + "/" + round).hashCode()
    val rnd = java.util.Random(seed.toLong())
    val sample = non.shuffled(rnd).take(((non.size * 0.25).toInt()).coerceAtLeast(if (non.isEmpty()) 0 else 1))
    return (starred + sample).distinctBy { it.id }.sortedBy { it.sortOrder }
}

'''

if "fun factsForStudyFocus" not in source:
    # append before last closing of file - insert before final few lines
    # Prefer before private fun that uses hard markers
    idx = source.find("private fun isFactHardNow")
    if idx < 0:
        idx = source.rfind("\n}")
    if idx > 0:
        source = source[:idx] + helper + source[idx:]
        print("factsForStudyFocus helper added")

path.write_text(source, encoding="utf-8")
print("Facts flexible rounds applied.")
