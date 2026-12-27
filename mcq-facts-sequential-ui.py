#!/usr/bin/env python3
"""Wire sequential read UI into FactsReaderScreen: mark/unmark, resume, indicators.
Scrolling never marks a fact studied.
"""
from pathlib import Path

ROOT = Path(__file__).resolve().parent
SCREEN = ROOT / "MCQBooks/app/src/main/java/com/mcqbooks/study/ui/facts/FactsReaderScreen.kt"


def must_replace(text: str, old: str, new: str, label: str) -> str:
    if old not in text:
        probe = new.strip().splitlines()[0] if new.strip() else ""
        if probe and probe in text:
            print(f"skip {label} (already applied)")
            return text
        raise SystemExit(f"marker missing for {label}:\n---\n{old[:180]!r}\n---")
    print(f"patched {label}")
    return text.replace(old, new, 1)


def main():
    text = SCREEN.read_text(encoding="utf-8")
    if "Unmark studied" in text and "canMarkFactStudied" in text and "jumpToFactId" in text:
        print("FactsReaderScreen sequential UI already present")
        return

    text = must_replace(
        text,
        "    var hardMarks by remember { mutableStateOf(emptyList<com.mcqbooks.study.data.db.FactHardEntity>()) }\n"
        "    var chapterDone by remember { mutableStateOf(emptyList<com.mcqbooks.study.data.db.FactsChapterStateEntity>()) }\n",
        "    var hardMarks by remember { mutableStateOf(emptyList<com.mcqbooks.study.data.db.FactHardEntity>()) }\n"
        "    var chapterDone by remember { mutableStateOf(emptyList<com.mcqbooks.study.data.db.FactsChapterStateEntity>()) }\n"
        "    var readProgress by remember { mutableStateOf(emptyList<com.mcqbooks.study.data.db.FactReadProgressEntity>()) }\n"
        "    var jumpToFactId by remember { mutableStateOf<String?>(null) }\n",
        "progress state",
    )

    text = must_replace(
        text,
        "    LaunchedEffect(Unit) {\n"
        "        round = prefs.getInt(\"round\", 2).coerceIn(2, 4)\n"
        "        hardMarks = repo.allHardMarks()\n"
        "        chapterDone = repo.allChapterStates()\n"
        "    }\n",
        "    LaunchedEffect(Unit) {\n"
        "        round = prefs.getInt(\"round\", 2).coerceIn(2, 4)\n"
        "        hardMarks = repo.allHardMarks()\n"
        "        chapterDone = repo.allChapterStates()\n"
        "        readProgress = repo.allReadProgress()\n"
        "    }\n",
        "load progress",
    )

    text = must_replace(
        text,
        "    fun refreshMarks() { scope.launch { hardMarks = repo.allHardMarks(); chapterDone = repo.allChapterStates() } }\n",
        "    fun refreshMarks() { scope.launch { hardMarks = repo.allHardMarks(); chapterDone = repo.allChapterStates(); readProgress = repo.allReadProgress() } }\n"
        "    val progressByBook = remember(readProgress) { readProgress.associateBy { it.book } }\n"
        "    fun isFactSequentiallyRead(f: FactEntity): Boolean {\n"
        "        val frontier = progressByBook[f.book]?.lastReadSortOrder ?: -1L\n"
        "        return f.sortOrder <= frontier\n"
        "    }\n"
        "    fun canMarkFactStudied(f: FactEntity): Boolean {\n"
        "        if (f.deleted) return false\n"
        "        val frontier = progressByBook[f.book]?.lastReadSortOrder ?: -1L\n"
        "        if (f.sortOrder <= frontier) return false\n"
        "        return active.none { !it.deleted && it.book == f.book && it.sortOrder > frontier && it.sortOrder < f.sortOrder }\n"
        "    }\n"
        "    fun markStudied(f: FactEntity) {\n"
        "        scope.launch {\n"
        "            repo.markFactReadSequential(f)\n"
        "            readProgress = repo.allReadProgress()\n"
        "        }\n"
        "    }\n"
        "    fun unmarkStudied(f: FactEntity) {\n"
        "        scope.launch {\n"
        "            repo.unmarkFactReadSequential(f)\n"
        "            readProgress = repo.allReadProgress()\n"
        "        }\n"
        "    }\n",
        "refresh + helpers",
    )

    text = must_replace(
        text,
        "                        TextButton(onClick = {\n"
        "                            val b = prefs.getString(\"last_book\", null)\n"
        "                            val c = prefs.getInt(\"last_chapter\", -1)\n"
        "                            if (b != null && c >= 0 && active.any { it.book == b && it.chapter == c }) openChapter(b, c, restorePosition = true)\n"
        "                        }) { Text(\"Continue\") }\n",
        "                        TextButton(onClick = {\n"
        "                            scope.launch {\n"
        "                                val next = repo.nextUnreadFactAny()\n"
        "                                if (next != null) {\n"
        "                                    jumpToFactId = next.id\n"
        "                                    openChapter(next.book, next.chapter, restorePosition = false)\n"
        "                                } else {\n"
        "                                    val b = prefs.getString(\"last_book\", null)\n"
        "                                    val c = prefs.getInt(\"last_chapter\", -1)\n"
        "                                    if (b != null && c >= 0 && active.any { it.book == b && it.chapter == c }) openChapter(b, c, restorePosition = true)\n"
        "                                    else message = \"All facts are marked studied.\"\n"
        "                                }\n"
        "                            }\n"
        "                        }) { Text(\"Continue\") }\n",
        "Continue sequential",
    )

    text = must_replace(
        text,
        "                            TextButton(onClick = { book = name }) {\n"
        "                                Column(Modifier.fillMaxWidth()) {\n"
        "                                    Text(name, fontWeight = FontWeight.SemiBold)\n"
        "                                    Text(\"$count facts  ·  $hard Hard  ·  ${printSummary.pagesByBook[name] ?: 0} pages in 70  ·  $completed/${bookChapters.size} done\", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)\n"
        "                                }\n"
        "                            }\n",
        "                            val studied = rows.count { isFactSequentiallyRead(it) }\n"
        "                            TextButton(onClick = { book = name }) {\n"
        "                                Column(Modifier.fillMaxWidth()) {\n"
        "                                    Text(name, fontWeight = FontWeight.SemiBold)\n"
        "                                    Text(\"$studied/$count studied  ·  $hard Hard  ·  ${printSummary.pagesByBook[name] ?: 0} pages in 70  ·  $completed/${bookChapters.size} done\", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)\n"
        "                                }\n"
        "                            }\n",
        "book studied count",
    )

    text = must_replace(
        text,
        "                                TextButton(onClick = { openChapter(book!!, ch.number) }, modifier = Modifier.weight(1f)) {\n",
        "                                TextButton(onClick = {\n"
        "                                    scope.launch {\n"
        "                                        val next = repo.nextUnreadFact(book!!)\n"
        "                                        if (next != null && next.chapter == ch.number) jumpToFactId = next.id\n"
        "                                        openChapter(book!!, ch.number)\n"
        "                                    }\n"
        "                                }, modifier = Modifier.weight(1f)) {\n",
        "open chapter jump",
    )

    text = must_replace(
        text,
        "    LaunchedEffect(book, chapter, lines.size, selectedTableName, tablesBookChoice) {\n"
        "        if (chapter != -1) {\n"
        "            readerScrollReady = false\n"
        "            val requestedIndex = if (restoreReaderPosition) prefs.getInt(\"scroll_index\", 0) else 0\n"
        "            val safeIndex = safeReaderStartIndex(requestedIndex, lines.size)\n"
        "            val offset = if (safeIndex == requestedIndex) prefs.getInt(\"scroll_offset\", 0).coerceAtLeast(0) else 0\n"
        "            if (lines.isNotEmpty()) readerState.scrollToItem(safeIndex, offset)\n"
        "            readerScrollReady = true\n"
        "            restoreReaderPosition = false\n"
        "        } else {\n"
        "            readerScrollReady = false\n"
        "        }\n"
        "    }\n",
        "    LaunchedEffect(book, chapter, lines.size, selectedTableName, tablesBookChoice, jumpToFactId) {\n"
        "        if (chapter != -1) {\n"
        "            readerScrollReady = false\n"
        "            val jumpId = jumpToFactId\n"
        "            val jumpIndex = if (jumpId != null) {\n"
        "                lines.indexOfFirst { line ->\n"
        "                    line.fact?.id == jumpId || line.table.any { it.id == jumpId }\n"
        "                }.takeIf { it >= 0 }\n"
        "            } else null\n"
        "            if (jumpIndex != null) {\n"
        "                if (lines.isNotEmpty()) readerState.scrollToItem(jumpIndex, 0)\n"
        "                jumpToFactId = null\n"
        "            } else {\n"
        "                val requestedIndex = if (restoreReaderPosition) prefs.getInt(\"scroll_index\", 0) else 0\n"
        "                val safeIndex = safeReaderStartIndex(requestedIndex, lines.size)\n"
        "                val offset = if (safeIndex == requestedIndex) prefs.getInt(\"scroll_offset\", 0).coerceAtLeast(0) else 0\n"
        "                if (lines.isNotEmpty()) readerState.scrollToItem(safeIndex, offset)\n"
        "            }\n"
        "            readerScrollReady = true\n"
        "            restoreReaderPosition = false\n"
        "        } else {\n"
        "            readerScrollReady = false\n"
        "        }\n"
        "    }\n",
        "scroll jump",
    )

    text = must_replace(
        text,
        "                if (chapter >= 0) TextButton(onClick = {\n",
        "                if (chapter >= 0 && book != null) {\n"
        "                    val bookFacts = active.filter { it.book == book }\n"
        "                    val studiedN = bookFacts.count { isFactSequentiallyRead(it) }\n"
        "                    Text(\"$studiedN/${bookFacts.size}\", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(end = 4.dp))\n"
        "                    val nextMarkable = bookFacts\n"
        "                        .filter { canMarkFactStudied(it) }\n"
        "                        .minWithOrNull(compareBy<FactEntity> { it.sortOrder }.thenBy { it.page }.thenBy { it.id })\n"
        "                    TextButton(onClick = { nextMarkable?.let { markStudied(it) } }, enabled = nextMarkable != null) { Text(\"Mark\") }\n"
        "                    val frontierId = progressByBook[book!!]?.lastReadFactId\n"
        "                    val lastRead = frontierId?.let { id -> active.firstOrNull { it.id == id } }\n"
        "                    TextButton(onClick = { lastRead?.let { unmarkStudied(it) } }, enabled = lastRead != null) { Text(\"Undo\") }\n"
        "                }\n"
        "                if (chapter >= 0) TextButton(onClick = {\n",
        "toolbar mark undo",
    )

    old_tail = "onEdit = { editing = f }, onDelete = { deleting = f })"
    new_tail = (
        "onEdit = { editing = f }, onDelete = { deleting = f }, "
        "studied = isFactSequentiallyRead(f), canMarkStudied = canMarkFactStudied(f), "
        "onMarkStudied = { markStudied(f) }, onUnmarkStudied = { unmarkStudied(f) })"
    )
    if old_tail not in text:
        if "onMarkStudied = { markStudied(f) }" in text:
            print("skip call sites (already applied)")
        else:
            raise SystemExit("marker missing for ReaderFactLine call sites")
    else:
        n = text.count(old_tail)
        text = text.replace(old_tail, new_tail)
        print(f"patched ReaderFactLine call sites ({n})")

    text = must_replace(
        text,
        "private fun ReaderFactLine(\n"
        "    fact: FactEntity, marker: String, hide: Boolean, textSize: Int, hard: Boolean, wasHard: Boolean, rounds: List<Int>,\n"
        "    onTap: () -> Unit, on70: (Boolean) -> Unit, onEdit: () -> Unit, onDelete: () -> Unit,\n"
        "    image: String? = null, onImageClick: (String) -> Unit = {},\n"
        ") {\n",
        "private fun ReaderFactLine(\n"
        "    fact: FactEntity, marker: String, hide: Boolean, textSize: Int, hard: Boolean, wasHard: Boolean, rounds: List<Int>,\n"
        "    onTap: () -> Unit, on70: (Boolean) -> Unit, onEdit: () -> Unit, onDelete: () -> Unit,\n"
        "    image: String? = null, onImageClick: (String) -> Unit = {},\n"
        "    studied: Boolean = false, canMarkStudied: Boolean = false, onMarkStudied: () -> Unit = {}, onUnmarkStudied: () -> Unit = {},\n"
        ") {\n",
        "ReaderFactLine signature",
    )

    text = must_replace(
        text,
        "            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(end = 5.dp, top = 2.dp)) {\n"
        "                Text(marker, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)\n",
        "            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(end = 5.dp, top = 2.dp)) {\n"
        "                Text(if (studied) \"✓$marker\" else marker, color = if (studied) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)\n",
        "studied visual",
    )

    text = must_replace(
        text,
        "    DropdownMenu(menu, { menu = false }) {\n"
        "        DropdownMenuItem(text = { Text(\"Edit\") }, onClick = { menu = false; onEdit() })\n"
        "        DropdownMenuItem(text = { Text(\"Delete\") }, onClick = { menu = false; onDelete() })\n"
        "    }\n"
        "}\n"
        "\n"
        "@OptIn(ExperimentalFoundationApi::class)\n"
        "@Composable\n"
        "private fun ReaderTableCell(\n",
        "    DropdownMenu(menu, { menu = false }) {\n"
        "        if (canMarkStudied) DropdownMenuItem(text = { Text(\"Mark studied\") }, onClick = { menu = false; onMarkStudied() })\n"
        "        if (studied) DropdownMenuItem(text = { Text(\"Unmark studied\") }, onClick = { menu = false; onUnmarkStudied() })\n"
        "        DropdownMenuItem(text = { Text(\"Edit\") }, onClick = { menu = false; onEdit() })\n"
        "        DropdownMenuItem(text = { Text(\"Delete\") }, onClick = { menu = false; onDelete() })\n"
        "    }\n"
        "}\n"
        "\n"
        "@OptIn(ExperimentalFoundationApi::class)\n"
        "@Composable\n"
        "private fun ReaderTableCell(\n",
        "menu mark unmark",
    )

    SCREEN.write_text(text, encoding="utf-8")
    print("FactsReaderScreen sequential UI patch complete")


if __name__ == "__main__":
    main()
