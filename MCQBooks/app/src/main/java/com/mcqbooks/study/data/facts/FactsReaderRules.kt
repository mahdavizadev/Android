package com.mcqbooks.study.data.facts

import com.mcqbooks.study.data.db.FactHardEntity
import com.mcqbooks.study.data.db.FactsChapterStateEntity
import com.mcqbooks.study.data.db.FactsTopicStateEntity
import com.mcqbooks.study.data.db.FactEntity
import com.mcqbooks.study.data.db.FactStudiedEntity
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** The Facts reader offers rounds 2 to 5. Marks made before rounds existed are round 2. */
const val FIRST_FACTS_ROUND = 2
const val LAST_FACTS_ROUND = 5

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

/** Upgrade old topic-based Done ticks to stable chapter-based completion during backup restore. */
fun legacyDoneChapterStates(
    topicStates: List<FactsTopicStateEntity>,
    facts: List<FactEntity>,
): List<FactsChapterStateEntity> = topicStates.filter { it.done }.flatMap { state ->
    val chapters = facts.filter { it.book == state.book && it.topic == state.topic }.map { it.chapter }.distinct()
        .ifEmpty { listOf(state.chapter) }
    chapters.map { chapter ->
        FactsChapterStateEntity(state.roundNumber, state.book, chapter, true, state.updatedAt)
    }
}.distinctBy { Triple(it.roundNumber, it.book, it.chapter) }

internal fun studiedToBackupJson(row: FactStudiedEntity) = buildJsonObject {
    put("factId", JsonPrimitive(row.factId)); put("markedAt", JsonPrimitive(row.markedAt)); put("roundNumber", JsonPrimitive(row.roundNumber))
}

/** Backups made before rounds had no "roundNumber": their ✓ marks are round 2 marks. */
internal fun parseStudiedBackup(array: JsonArray): List<FactStudiedEntity> = array.mapNotNull { element ->
    val o = element.jsonObject
    val id = o["factId"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
    val at = o["markedAt"]?.jsonPrimitive?.content?.toLongOrNull() ?: 0L
    FactStudiedEntity(id, at, o["roundNumber"]?.jsonPrimitive?.intOrNull ?: FIRST_FACTS_ROUND)
}
