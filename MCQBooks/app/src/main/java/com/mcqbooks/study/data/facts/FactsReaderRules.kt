package com.mcqbooks.study.data.facts

import com.mcqbooks.study.data.db.FactHardEntity
import com.mcqbooks.study.data.db.FactsChapterStateEntity
import com.mcqbooks.study.data.db.FactEntity

/** A chapter review in a later round closes the earlier Hard mark for all facts in that chapter. */
fun isFactHardNow(fact: FactEntity, marks: List<FactHardEntity>, chapterStates: List<FactsChapterStateEntity>, throughRound: Int = Int.MAX_VALUE): Boolean {
    val latestMark = marks.asSequence().filter { it.factId == fact.id && it.roundNumber <= throughRound }.maxOfOrNull { it.roundNumber } ?: return false
    val latestChapterReview = chapterStates.asSequence()
        .filter { it.book == fact.book && it.chapter == fact.chapter && it.done && it.roundNumber <= throughRound }
        .maxOfOrNull { it.roundNumber } ?: 0
    return latestMark >= latestChapterReview
}

/** A fact that was marked Hard but has since been reviewed in a later completed round. */
fun wasFactHard(fact: FactEntity, marks: List<FactHardEntity>, chapterStates: List<FactsChapterStateEntity>, throughRound: Int = Int.MAX_VALUE): Boolean {
    val latestMark = marks.asSequence().filter { it.factId == fact.id && it.roundNumber <= throughRound }.maxOfOrNull { it.roundNumber } ?: return false
    val latestChapterReview = chapterStates.asSequence()
        .filter { it.book == fact.book && it.chapter == fact.chapter && it.done && it.roundNumber <= throughRound }
        .maxOfOrNull { it.roundNumber } ?: 0
    return latestChapterReview > latestMark
}
