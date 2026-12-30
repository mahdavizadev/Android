"""MCQ selectRoundQuestionIds: R2+ = starred first + optional random non-starred %."""
from pathlib import Path

path = Path("MCQBooks/app/src/main/java/com/mcqbooks/study/data/session/RoundStudy.kt")
source = path.read_text(encoding="utf-8")

old = '''fun selectRoundQuestionIds(
    questions: List<QuestionEntity>,
    roundNumber: Int,
    settings: RoundStudySettings = RoundStudySettings(),
): List<String> {
    val live = questions.filterNot { it.removed }
    if (roundNumber <= 1) return live.sortedWith(questionOrder).map { it.questionId }

    val selected = when (roundNumber) {
        2, 3 -> live.groupBy { it.chapter }.values.flatMap { chapter ->
            val ordered = chapter.sortedWith(questionOrder)
            ordered.filterIndexed { index, _ -> index % 2 == if (roundNumber == 2) 0 else 1 }
        }.toMutableList().apply {
            if (settings.includeStarredInRoundsTwoAndThree) {
                val selectedIds = mapTo(HashSet()) { it.questionId }
                addAll(live.filter { it.starred && it.questionId !in selectedIds })
            }
        }
        else -> {
            val priority = live.filter { question ->
                when (settings.roundFourPlusMode) {
                    RoundFourPlusMode.CURRENTLY_STARRED -> question.starred
                    RoundFourPlusMode.EVER_STARRED -> question.starHits > 0 || question.starred
                    RoundFourPlusMode.STARRED_FIRST -> true
                }
            }.sortedWith(
                compareByDescending<QuestionEntity> { it.starred }
                    .thenByDescending { it.starHits }
                    .thenBy { it.seenCount }
                    .thenBy { it.chapter }
                    .thenBy { it.number }
                    .thenBy { it.position }
                    .thenBy { it.questionId },
            )
            val limit = (live.size * settings.roundFourPlusLimitPercent.coerceIn(1, 100) / 100.0)
                .toInt().coerceAtLeast(1)
            (priority.take(limit) + live.filter { it.starred }).distinctBy { it.questionId }
        }
    }
    return selected.distinctBy { it.questionId }.sortedWith(questionOrder).map { it.questionId }
}'''

new = '''fun selectRoundQuestionIds(
    questions: List<QuestionEntity>,
    roundNumber: Int,
    settings: RoundStudySettings = RoundStudySettings(),
): List<String> {
    val live = questions.filterNot { it.removed }
    // Round 1: every live question (star while studying).
    if (roundNumber <= 1) return live.sortedWith(questionOrder).map { it.questionId }

    // Rounds 2+: focus on stars first; optional spare-time sample of non-starred.
    val currentlyStarred = live.filter { it.starred }
    val everStarred = live.filter { it.starred || it.starHits > 0 }
    val core = when (settings.roundFourPlusMode) {
        RoundFourPlusMode.CURRENTLY_STARRED -> currentlyStarred
        RoundFourPlusMode.EVER_STARRED -> everStarred
        RoundFourPlusMode.STARRED_FIRST -> currentlyStarred
    }

    val selected = core.toMutableList()
    // STARRED_FIRST (default): after stars, add a stable random fraction of non-starred
    // for spare time. Percent is the non-starred sample size (0 = stars only).
    if (settings.roundFourPlusMode == RoundFourPlusMode.STARRED_FIRST) {
        val coreIds = selected.mapTo(HashSet()) { it.questionId }
        val nonStarred = live.filter { it.questionId !in coreIds }
        val pct = settings.roundFourPlusLimitPercent.coerceIn(0, 100)
        if (pct > 0 && nonStarred.isNotEmpty()) {
            val want = (nonStarred.size * pct / 100.0).toInt()
                .coerceAtLeast(1)
                .coerceAtMost(nonStarred.size)
            // Stable order by questionId hash so the sample does not reshuffle every open.
            val sample = nonStarred.sortedBy { it.questionId.hashCode() xor (roundNumber * 31) }.take(want)
            selected.addAll(sample)
        }
    }

    // Rounds 2–3 legacy toggle: still force currently starred in if user left it on.
    if (roundNumber in 2..3 && settings.includeStarredInRoundsTwoAndThree) {
        val selectedIds = selected.mapTo(HashSet()) { it.questionId }
        selected.addAll(live.filter { it.starred && it.questionId !in selectedIds })
    }

    return selected.distinctBy { it.questionId }.sortedWith(questionOrder).map { it.questionId }
}'''

if old not in source:
    if "Rounds 2+: focus on stars first" in source:
        print("MCQ round selection already updated")
    else:
        raise SystemExit("selectRoundQuestionIds block not found")
else:
    source = source.replace(old, new, 1)
    print("selectRoundQuestionIds updated for starred + optional non-starred %")

# Default percent 25 for spare-time sample
source = source.replace(
    "val roundFourPlusLimitPercent: Int = 50,",
    "val roundFourPlusLimitPercent: Int = 25,",
    1,
)

path.write_text(source, encoding="utf-8")
print("RoundStudy.kt written")
