from pathlib import Path

ROOT = Path("MCQBooks/app/src/main/java/com/mcqbooks/study")
TESTS = Path("MCQBooks/app/src/test/java/com/mcqbooks/study/ProgressTest.kt")

def replace_once(path: Path, old: str, new: str, label: str):
    source = path.read_text(encoding="utf-8")
    count = source.count(old)
    if count != 1:
        raise SystemExit(f"{path}: expected exactly one anchor for {label}, found {count}")
    path.write_text(source.replace(old, new, 1), encoding="utf-8")

# Count a question as visited when it is actually opened in the pager. This
# covers scanned/image questions as well as structured text questions.
p = ROOT / "ui/study/StudyScreen.kt"
replace_once(
    p,
    '    LaunchedEffect(question.questionId) {\n        if (revealedId != question.questionId) revealedId = null\n    }\n',
    '    LaunchedEffect(question.questionId) {\n        // A page visit is durable progress for every question type, including scanned images.\n        viewModel.markSeen(question)\n        if (revealedId != question.questionId) revealedId = null\n    }\n',
    "mark every opened question as seen",
)

# Serialize position timestamps before launching asynchronous Room writes, and
# reject an older write if it reaches SQLite after a newer position.
p = ROOT / "ui/study/StudyViewModel.kt"
replace_once(
    p,
    '    private var opened: Pair<Long, String>? = null\n    private var job: Job? = null\n',
    '    private var opened: Pair<Long, String>? = null\n    private var job: Job? = null\n    private var lastPositionWriteAt: Long = 0L\n',
    "position write clock",
)
replace_once(
    p,
    '        val question = mutableState.value?.items?.getOrNull(index) ?: return\n        viewModelScope.launch {\n            database.sessionStateDao().updatePosition(\n                bookId,\n                sessionKey,\n                index,\n                question.questionId,\n                System.currentTimeMillis(),\n            )\n        }\n',
    '        val question = mutableState.value?.items?.getOrNull(index) ?: return\n        // Allocate a strictly increasing timestamp before launching: rapid swipes cannot\n        // let a delayed older write overwrite the newest resume position.\n        val writeAt = maxOf(System.currentTimeMillis(), lastPositionWriteAt + 1L)\n        lastPositionWriteAt = writeAt\n        viewModelScope.launch {\n            database.sessionStateDao().updatePosition(\n                bookId,\n                sessionKey,\n                index,\n                question.questionId,\n                writeAt,\n            )\n        }\n',
    "monotonic resume position writes",
)

p = ROOT / "data/db/Daos.kt"
replace_once(
    p,
    '            "WHERE bookId = :bookId AND mode = :mode",\n',
    '            "WHERE bookId = :bookId AND mode = :mode AND updatedAt <= :time",\n',
    "reject stale resume position writes",
)
replace_once(
    p,
    '    @Query("SELECT * FROM star_events WHERE bookId = :bookId ORDER BY changedAt, id")\n    suspend fun allStarEvents(bookId: Long): List<StarEventEntity>\n',
    '    @Query("SELECT * FROM star_events WHERE bookId = :bookId ORDER BY changedAt, id")\n    suspend fun allStarEvents(bookId: Long): List<StarEventEntity>\n\n    @Query(\n        "UPDATE questions SET " +\n            "seenCount = MAX(seenCount, (SELECT COUNT(*) FROM round_visits v WHERE v.bookId = questions.bookId AND v.questionId = questions.questionId)), " +\n            "starHits = MAX(starHits, (SELECT COUNT(*) FROM star_events s WHERE s.bookId = questions.bookId AND s.questionId = questions.questionId AND s.starred = 1)), " +\n            "lastSeenAt = CASE WHEN EXISTS (SELECT 1 FROM round_visits v WHERE v.bookId = questions.bookId AND v.questionId = questions.questionId) " +\n            "THEN MAX(COALESCE(lastSeenAt, 0), (SELECT MAX(v.visitedAt) FROM round_visits v WHERE v.bookId = questions.bookId AND v.questionId = questions.questionId)) " +\n            "ELSE lastSeenAt END " +\n            "WHERE bookId = :bookId",\n    )\n    suspend fun reconcileHistoryCounters(bookId: Long)\n',
    "reconcile restored history counters",
)

p = ROOT / "data/progress/ProgressStore.kt"
replace_once(
    p,
    '                    for (event in book.starEvents) {\n                        if (questionDao.find(row.id, event.questionId) != null &&\n                            roundDao.hasStarEvent(row.id, event.questionId, event.roundNumber, event.starred, event.changedAt) == 0) {\n                            roundDao.insertStarEvent(com.mcqbooks.study.data.db.StarEventEntity(\n                                bookId = row.id, questionId = event.questionId, roundNumber = event.roundNumber,\n                                starred = event.starred, changedAt = event.changedAt,\n                            ))\n                        }\n                    }\n\n                    if (removedChanged.isNotEmpty()) renumberBook(database, row.id)\n',
    '                    for (event in book.starEvents) {\n                        if (questionDao.find(row.id, event.questionId) != null &&\n                            roundDao.hasStarEvent(row.id, event.questionId, event.roundNumber, event.starred, event.changedAt) == 0) {\n                            roundDao.insertStarEvent(com.mcqbooks.study.data.db.StarEventEntity(\n                                bookId = row.id, questionId = event.questionId, roundNumber = event.roundNumber,\n                                starred = event.starred, changedAt = event.changedAt,\n                            ))\n                        }\n                    }\n                    // Restore derived counters from the union of local and imported history.\n                    // MAX semantics preserve legacy counts that existed before round history.\n                    roundDao.reconcileHistoryCounters(row.id)\n\n                    if (removedChanged.isNotEmpty()) renumberBook(database, row.id)\n',
    "reconcile counters after backup restore",
)

p = ROOT / "data/progress/Progress.kt"
replace_once(
    p,
    '            seen = row.seen || entry.seen,\n            lastSeenAt = listOfNotNull(row.lastSeenAt, entry.lastSeenAt).maxOrNull(),\n',
    '            seen = row.seen || entry.seen,\n            starHits = maxOf(row.starHits, if (row.starred || entry.starred) 1 else 0),\n            seenCount = maxOf(row.seenCount, if (row.seen || entry.seen) 1 else 0),\n            lastSeenAt = listOfNotNull(row.lastSeenAt, entry.lastSeenAt).maxOrNull(),\n',
    "preserve legacy backup counters",
)

replace_once(
    TESTS,
    '        assertTrue(a.starred)\n        assertTrue(a.seen)\n        assertEquals(20L, a.lastSeenAt)\n',
    '        assertTrue(a.starred)\n        assertTrue(a.seen)\n        assertEquals(1, a.starHits)\n        assertEquals(1, a.seenCount)\n        assertEquals(20L, a.lastSeenAt)\n',
    "legacy backup counter assertions",
)

replace_once(
    TESTS,
    '        val existing = listOf(question(1, "a", starred = true, seen = true, lastSeenAt = 3))\n',
    '        val existing = listOf(question(1, "a", starred = true, seen = true, lastSeenAt = 3).copy(starHits = 1, seenCount = 1))\n',
    "idempotent import starts with normalized legacy counters",
)

print("Applied MCQ Books progress-safety hardening.")
