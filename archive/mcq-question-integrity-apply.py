from pathlib import Path
root = Path("MCQBooks/app/src/main/java/com/mcqbooks/study")
def edit(rel, old, new, label):
    p = root / rel
    s = p.read_text(encoding="utf-8")
    n = s.count(old)
    if n != 1:
        raise SystemExit(f"{label}: expected one anchor, found {n}")
    p.write_text(s.replace(old, new, 1), encoding="utf-8")

edit("data/db/Daos.kt",
'''data class LibraryBookRow(
    val id: Long,
    val name: String,
    val dirName: String,
    val sourceKind: String,
    val style: String?,
    val total: Int,
    val starred: Int,
    val seen: Int,
)''',
'''data class LibraryBookRow(
    val id: Long,
    val name: String,
    val dirName: String,
    val sourceKind: String,
    val style: String?,
    val total: Int,
    val starred: Int,
    val seen: Int,
    val missingAnswers: Int,
    val optionProblems: Int,
)''', "library row fields")
edit("data/db/Daos.kt",
'''        SELECT b.id AS id, b.name AS name, b.dirName AS dirName, b.sourceKind AS sourceKind, b.style AS style,
               COUNT(q.questionId) AS total,
               COALESCE(SUM(q.starred), 0) AS starred,
               COALESCE(SUM(q.seen), 0) AS seen
        FROM books b LEFT JOIN questions q ON q.bookId = b.id AND q.removed = 0''',
'''        SELECT b.id AS id, b.name AS name, b.dirName AS dirName, b.sourceKind AS sourceKind, b.style AS style,
               COUNT(q.questionId) AS total,
               COALESCE(SUM(q.starred), 0) AS starred,
               COALESCE(SUM(q.seen), 0) AS seen,
               COALESCE(SUM(CASE WHEN q.answerLabel IS NULL AND q.answerImagePath IS NULL THEN 1 ELSE 0 END), 0) AS missingAnswers,
               COALESCE(SUM(CASE WHEN q.flagsJson LIKE '%options<4%' OR q.flagsJson LIKE '%option_problem%' THEN 1 ELSE 0 END), 0) AS optionProblems
        FROM books b LEFT JOIN questions q ON q.bookId = b.id AND q.removed = 0''', "library SQL")
edit("data/repo/Models.kt",
'''    val style: String? = null,
)''',
'''    val style: String? = null,
    val missingAnswers: Int = 0,
    val optionProblems: Int = 0,
)''', "library model")
edit("data/repo/LibraryRepositoryImpl.kt",
'''                    sourceKind = sourceKindOf(row.sourceKind),
                    style = row.style,
''',
'''                    sourceKind = sourceKindOf(row.sourceKind),
                    style = row.style,
                    missingAnswers = row.missingAnswers,
                    optionProblems = row.optionProblems,
''', "library mapping")
edit("ui/library/LibraryScreen.kt",
'''            SoftProgress(if (book.total == 0) 0f else book.seen.toFloat() / book.total)
''',
'''            if (book.missingAnswers > 0 || book.optionProblems > 0) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Dimens.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (book.missingAnswers > 0) Text(
                        text = "⚠ ${book.missingAnswers} missing answers",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.labelSmall,
                    )
                    if (book.optionProblems > 0) Text(
                        text = "⚠ ${book.optionProblems} option issues",
                        color = MaterialTheme.colorScheme.tertiary,
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
            SoftProgress(if (book.total == 0) 0f else book.seen.toFloat() / book.total)
''', "library warning indicators")
edit("ui/study/StudyScreen.kt",
'''    val isZoomed = scale.floatValue > 1f

    LaunchedEffect(isCurrent, isZoomed) {''',
'''    val isZoomed = scale.floatValue > 1f
    val hasMissingAnswer = question.answerLabel.isNullOrBlank() && question.answerImagePath == null
    val hasOptionProblem = question.flagsJson.contains("options<4") || question.flagsJson.contains("option_problem")
    var integrityTonePlayed by rememberSaveable(question.bookId) { mutableStateOf(false) }

    LaunchedEffect(isCurrent, hasMissingAnswer, hasOptionProblem) {
        if (isCurrent && (hasMissingAnswer || hasOptionProblem) && !integrityTonePlayed) {
            integrityTonePlayed = true
            runCatching {
                val tone = android.media.ToneGenerator(android.media.AudioManager.STREAM_NOTIFICATION, 35)
                tone.startTone(android.media.ToneGenerator.TONE_PROP_BEEP, 110)
                kotlinx.coroutines.delay(150)
                tone.release()
            }
        }
    }

    LaunchedEffect(isCurrent, isZoomed) {''', "gentle integrity tone")
edit("ui/study/StudyScreen.kt",
'''        // Book images are never tinted or inverted: they always sit on white.
        Box(''',
'''        if (hasMissingAnswer || hasOptionProblem) {
            Surface(
                color = if (hasMissingAnswer) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.tertiaryContainer,
                contentColor = if (hasMissingAnswer) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onTertiaryContainer,
                shape = RoundedCornerShape(Dimens.cornerSm),
                modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.sm, vertical = Dimens.xs),
            ) {
                Text(
                    text = listOfNotNull(
                        if (hasMissingAnswer) "Missing answer" else null,
                        if (hasOptionProblem) "Check options" else null,
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(horizontal = Dimens.sm, vertical = Dimens.xs),
                )
            }
        }
        // Book images are never tinted or inverted: they always sit on white.
        Box(''', "study warning banner")
print("Question-integrity indicators and gentle study warning applied.")
