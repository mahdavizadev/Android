package com.mcqbooks.study.data.merge

import com.mcqbooks.study.data.repo.flagsFromJson
import com.mcqbooks.study.data.repo.ACCEPTED_PREFIX
import com.mcqbooks.study.data.exam.isExamStar
import com.mcqbooks.study.data.repo.USER_ANSWER_FLAG
import com.mcqbooks.study.data.db.ORIGIN_AUTO
import com.mcqbooks.study.data.db.ORIGIN_MANUAL
import com.mcqbooks.study.data.db.QuestionEntity
import com.mcqbooks.study.data.parse.ParsedQuestion
import com.mcqbooks.study.data.repo.boxToJson
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive

/** Rows to write and ids of old rows that were replaced by a re-keyed row. */
data class MergeResult(
    val upserts: List<QuestionEntity>,
    val deleteIds: List<String>,
    /** Old id to new id, so round and star history can follow a re-keyed question. */
    val renames: Map<String, String> = emptyMap(),
)

/**
 * Builds the changes to apply when a book is (re-)imported. Content comes from the new
 * book.json; stars, seen, lastSeenAt, both counters and removed come from the matching existing row.
 * Matching: by id, then by legacyId (against the old row's id or legacyId).
 * Manual questions are never touched.
 *
 * With [legacyFormat] false (format 2), an existing auto question that is absent from [incoming]
 * is returned as removed (progress stays). With true (format 1), absent rows stay untouched.
 */
fun mergeBook(
    bookId: Long,
    existing: List<QuestionEntity>,
    incoming: List<ParsedQuestion>,
    legacyFormat: Boolean,
): MergeResult {
    val auto = existing.filter { it.origin != ORIGIN_MANUAL }
    val byId = auto.associateBy { it.questionId }
    val byLegacy = HashMap<String, QuestionEntity>()
    for (row in auto) {
        row.legacyId?.let { byLegacy.putIfAbsent(it, row) }
    }
    for (row in auto) byLegacy.putIfAbsent(row.questionId, row)

    val used = HashSet<String>()
    val upserts = ArrayList<QuestionEntity>(incoming.size)
    val deletes = ArrayList<String>()
    val renames = LinkedHashMap<String, String>()

    // Older versions wrote edited exam questions into the book's source file.
    val examStars = existing.filter { it.origin == ORIGIN_MANUAL && isExamStar(it.questionId) }.mapTo(HashSet()) { it.questionId }

    incoming.forEachIndexed { index, q ->
        if (q.id in examStars) return@forEachIndexed
        var previous = byId[q.id]?.takeIf { it.questionId !in used }
        if (previous == null && q.legacyId != null) {
            previous = byLegacy[q.legacyId]?.takeIf { it.questionId !in used }
            if (previous != null && previous.questionId != q.id) {
                deletes.add(previous.questionId)
                renames[previous.questionId] = q.id
            }
        }
        previous?.let { used.add(it.questionId) }

        // A chosen answer wins over the file; so does any answer when the file has none.
        val chosen = previous != null && USER_ANSWER_FLAG in flagsFromJson(previous.flagsJson)
        val answer = if (chosen) previous?.answerLabel else q.answer ?: previous?.answerLabel
        // Warnings the user accepted stay accepted. A re-keyed question is a new cut, so it is checked again.
        val accepted = previous?.takeIf { it.questionId == q.id }
            ?.let { row -> flagsFromJson(row.flagsJson).filter { it.startsWith(ACCEPTED_PREFIX) } }.orEmpty()
        val flags = q.flags.filter { (answer == null || it != "answer_missing") && ACCEPTED_PREFIX + it !in accepted } +
            accepted + if (chosen) listOf(USER_ANSWER_FLAG) else emptyList()

        upserts.add(
            QuestionEntity(
                bookId = bookId,
                questionId = q.id,
                chapter = q.chapter,
                number = q.number,
                position = index,
                imagePath = q.image,
                answerLabel = answer,
                answerImagePath = q.answerImage,
                flagsJson = JsonArray(flags.map { JsonPrimitive(it) }).toString(),
                starred = previous?.starred ?: false,
                seen = previous?.seen ?: false,
                lastSeenAt = previous?.lastSeenAt,
                sortKey = if (legacyFormat) index.toLong() else q.sortKey,
                removed = previous?.removed ?: false,
                origin = ORIGIN_AUTO,
                legacyId = q.legacyId ?: previous?.legacyId,
                page = q.page ?: previous?.page,
                boxJson = q.box?.let { boxToJson(it) } ?: previous?.boxJson,
                starHits = previous?.starHits ?: 0,
                seenCount = previous?.seenCount ?: 0,
            ),
        )
    }

    if (!legacyFormat && incoming.isNotEmpty()) {
        for (row in auto) {
            if (row.questionId !in used && !row.removed) {
                upserts.add(row.copy(removed = true, number = 0))
            }
        }
    }
    return MergeResult(upserts, deletes, renames)
}

/** Format 1 behaviour: only the rows of [incoming]; the others stay untouched. */
fun mergeQuestions(
    bookId: Long,
    existing: List<QuestionEntity>,
    incoming: List<ParsedQuestion>,
): List<QuestionEntity> = mergeBook(bookId, existing, incoming, legacyFormat = true).upserts
