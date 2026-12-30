"""UI pack 2 (safe): star undo snackbar + Facts Today/batch Done.
Pin/density deferred — previous injection broke LibraryScreen compile.
"""
from pathlib import Path

# =============================================================================
# Study: star undo via snackbar
# =============================================================================
ss = Path("MCQBooks/app/src/main/java/com/mcqbooks/study/ui/study/StudyScreen.kt")
st = ss.read_text(encoding="utf-8")

if "onStarToggle" not in st:
    anchor = "    val onRemove: (QuestionEntity) -> Unit = { question ->"
    if anchor not in st:
        raise SystemExit("onRemove block not found")
    star_block = """
    val onStarToggle: (QuestionEntity) -> Unit = { question ->
        thump()
        val wasStarred = question.starred
        viewModel.toggleStar(question)
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val result = snackbar.showSnackbar(
                message = if (wasStarred) "Unstarred" else "Starred",
                actionLabel = undoText,
                duration = SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) {
                viewModel.toggleStar(question)
            }
        }
    }
"""
    st = st.replace(anchor, star_block + "\n" + anchor, 1)
    print("onStarToggle added")

    st = st.replace(
        "onRemove = onRemove,\n                    onMessage = onMessage,",
        "onRemove = onRemove,\n                    onStarToggle = onStarToggle,\n                    onMessage = onMessage,",
        1,
    )
    st = st.replace(
        "onRemove: (QuestionEntity) -> Unit,\n    onMessage: (String) -> Unit,",
        "onRemove: (QuestionEntity) -> Unit,\n    onStarToggle: (QuestionEntity) -> Unit,\n    onMessage: (String) -> Unit,",
        1,
    )
    print("StudyPager signature + call updated")
else:
    print("onStarToggle already present")

variants = [
    """                            IconButton(
                                onClick = {
                                    thump()
                                    val wasStarred = question.starred
                                    viewModel.toggleStar(question)
                                    onMessage(
                                        if (wasStarred) "Unstarred — tap star again to undo"
                                        else "Starred — tap star again to undo"
                                    )
                                },
                                modifier = Modifier.size(52.dp),
                            )""",
    """                            IconButton(
                                onClick = {
                                    thump()
                                    viewModel.toggleStar(question)
                                },
                            )""",
]
replacement = """                            IconButton(
                                onClick = { onStarToggle(question) },
                                modifier = Modifier.size(52.dp),
                            )"""
for p in variants:
    if p in st:
        n = st.count(p)
        st = st.replace(p, replacement)
        print(f"Star buttons -> onStarToggle x{n}")

ss.write_text(st, encoding="utf-8")
print("Study star undo done")

# =============================================================================
# Facts: Today summary + batch Done
# =============================================================================
fs = Path("MCQBooks/app/src/main/java/com/mcqbooks/study/ui/facts/FactsScreen.kt")
ft = fs.read_text(encoding="utf-8")

if "Mark all done" not in ft and "fun TopicList" in ft:
    anchor = "topics done"
    idx = ft.find(anchor)
    if idx > 0:
        nl = ft.find("\n", idx)
        batch = """
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = {
                    scope.launch {
                        keys.forEach { key ->
                            repo.setTopicDone(round, key.book, key.topic, true, key.chapter)
                        }
                        doneCount = keys.size
                    }
                },
                enabled = doneCount < keys.size,
            ) { Text("Mark all done") }
            if (doneCount > 0) {
                TextButton(
                    onClick = {
                        scope.launch {
                            keys.forEach { key ->
                                repo.setTopicDone(round, key.book, key.topic, false, key.chapter)
                            }
                            doneCount = 0
                        }
                    },
                ) { Text("Clear done") }
            }
        }
"""
        ft = ft[: nl + 1] + batch + ft[nl + 1 :]
        print("TopicList batch Done added")
    else:
        print("WARNING: topics done anchor missing")
else:
    print("Mark all done already present or TopicList missing")

if "Today's plan" not in ft:
    needle = 'Button(onClick = { openTopics(todayTopics, 0) }, enabled = todayTopics.isNotEmpty())'
    idx = ft.find(needle)
    if idx > 0:
        line_start = ft.rfind("\n", 0, idx) + 1
        summary = """                                Text(
                                    "Today's plan · ${todayTopics.size} topics from ${ranges.size} range(s)",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
"""
        ft = ft[:line_start] + summary + ft[line_start:]
        print("Today plan summary added")
    else:
        print("WARNING: Start review button not found")
else:
    print("Today plan already present")

fs.write_text(ft, encoding="utf-8")
print("UI pack 2 complete (star undo + Facts only)")
