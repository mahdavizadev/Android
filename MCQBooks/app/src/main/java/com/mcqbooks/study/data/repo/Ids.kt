package com.mcqbooks.study.data.repo

import com.mcqbooks.study.data.db.ChapterMetaEntity
import com.mcqbooks.study.data.db.ORIGIN_MANUAL
import com.mcqbooks.study.data.db.QuestionEntity
import kotlin.math.floor
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** page*100000 + col*10000 + y. col 0 = right column (read first), 1 = left. */
fun sortKey(page: Int, col: Int, y: Int): Long = page.toLong() * 100000L + col * 10000L + y

/** 0 = right column when the box centre is at or right of the page middle. */
fun columnOf(box: NormBox): Int = if ((box.x0 + box.x1) / 2f >= 0.5f) 0 else 1

/** Top edge in per-mille of the page height, clamped to 0..999. */
fun yPerMille(box: NormBox): Int = floor(box.y0 * 1000f).toInt().coerceIn(0, 999)

private fun pad(value: Int, width: Int): String = value.toString().padStart(width, '0')

/** p{page:04d}_{col}_{y:04d}. Digits are padded by hand so no locale can change them. */
fun autoId(page: Int, col: Int, y: Int): String = "p${pad(page, 4)}_${col}_${pad(y, 4)}"

/** m{page:04d}_{col}_{y:04d}, taken from the box. */
fun manualId(page: Int, box: NormBox): String = "m" + autoId(page, columnOf(box), yPerMille(box)).removePrefix("p")

fun manualSortKey(page: Int, box: NormBox): Long = sortKey(page, columnOf(box), yPerMille(box))

private val ID_PATTERN = Regex("^[mp](\\d{1,6})_([01])_(\\d{1,4})$")

/** The sortKey encoded in a question id, or null when the id is not in the new style. */
fun sortKeyFromId(id: String): Long? {
    val match = ID_PATTERN.matchEntire(id) ?: return null
    val page = match.groupValues[1].toIntOrNull() ?: return null
    val col = match.groupValues[2].toIntOrNull() ?: return null
    val y = match.groupValues[3].toIntOrNull() ?: return null
    if (y > 999) return null
    return sortKey(page, col, y)
}

fun pageOfId(id: String): Int? =
    ID_PATTERN.matchEntire(id)?.groupValues?.get(1)?.toIntOrNull()

data class NumberingRow(val id: String, val chapter: Int, val sortKey: Long, val removed: Boolean)

/** number = rank in the chapter among non-removed (0 for removed); position = rank over the book. */
data class Numbering(val number: Int, val position: Int)

fun computeNumbers(rows: List<NumberingRow>): Map<String, Numbering> {
    val ordered = rows.sortedWith(compareBy<NumberingRow>({ it.sortKey }, { it.id }))
    val counters = HashMap<Int, Int>()
    val result = LinkedHashMap<String, Numbering>(ordered.size * 2)
    ordered.forEachIndexed { position, row ->
        val number = if (row.removed) {
            0
        } else {
            val next = (counters[row.chapter] ?: 0) + 1
            counters[row.chapter] = next
            next
        }
        result[row.id] = Numbering(number, position)
    }
    return result
}

fun chapterStatus(detected: Int, actual: Int?): ChapterStatus = when {
    actual == null -> ChapterStatus.NO_TOTAL
    detected == actual -> ChapterStatus.MATCH
    detected < actual -> ChapterStatus.MISSING
    else -> ChapterStatus.EXTRA
}

/** Green only on MATCH or when forced. */
fun isChapterGreen(status: ChapterStatus, forcedVerified: Boolean): Boolean =
    forcedVerified || status == ChapterStatus.MATCH

fun buildChapterSummaries(rows: List<QuestionEntity>, metas: List<ChapterMetaEntity>): List<ChapterSummary> {
    val byChapter = rows.groupBy { it.chapter }
    val metaBy = metas.associateBy { it.chapter }
    return (byChapter.keys + metaBy.keys).sorted().map { chapter ->
        val all = byChapter[chapter].orEmpty()
        val live = all.filter { !it.removed }
        val meta = metaBy[chapter]
        val actual = meta?.actualCount
        ChapterSummary(
            chapter = chapter,
            detected = live.size,
            actual = actual,
            status = chapterStatus(live.size, actual),
            diff = if (actual == null) 0 else live.size - actual,
            forcedVerified = meta?.forcedVerified ?: false,
            flagged = live.count { row -> reviewFlags(row.flagsJson).any { it != "answer_missing" } },
            noAnswer = live.count { it.answerLabel == null && it.answerImagePath == null },
            removed = all.count { it.removed },
            starred = live.count { it.starred },
            seen = live.count { it.seen },
            previewPath = meta?.previewPath,
            firstPage = meta?.firstPage,
        )
    }
}

/** (chapters, verified chapters) of one book; chapter 0 is not counted. */
fun chapterTally(detectedByChapter: Map<Int, Int>, metas: List<ChapterMetaEntity>): Pair<Int, Int> {
    val chapters = (detectedByChapter.keys + metas.map { it.chapter }).filter { it >= 1 }.toSet()
    val verified = chapters.count { chapter ->
        val meta = metas.firstOrNull { it.chapter == chapter }
        isChapterGreen(
            chapterStatus(detectedByChapter[chapter] ?: 0, meta?.actualCount),
            meta?.forcedVerified == true,
        )
    }
    return chapters.size to verified
}

fun boxToJson(box: NormBox): String =
    JsonArray(listOf(box.x0, box.y0, box.x1, box.y1).map { JsonPrimitive(it) }).toString()

fun boxFromJson(text: String?): NormBox? {
    if (text.isNullOrBlank()) return null
    val array = runCatching { Json.parseToJsonElement(text) as? JsonArray }.getOrNull() ?: return null
    if (array.size < 4) return null
    val values = ArrayList<Float>(4)
    for (i in 0 until 4) {
        val primitive = array[i] as? JsonPrimitive ?: return null
        if (primitive is JsonNull) return null
        values.add(primitive.content.toFloatOrNull() ?: return null)
    }
    return NormBox(values[0], values[1], values[2], values[3])
}

/** Marks an answer the user chose. It is kept on re-import and is not a warning. */
const val USER_ANSWER_FLAG = "answer_user"

/** The flags that ask the user to check a question. */
fun reviewFlags(text: String): List<String> =
    flagsFromJson(text).filter { it != USER_ANSWER_FLAG && !it.startsWith(ACCEPTED_PREFIX) }

/** "ok:very short" means the user accepted that warning, so importing again does not bring it back. */
const val ACCEPTED_PREFIX = "ok:"

/** The flags of a question after the user accepts it on the check screen. */
fun acceptFlags(flags: List<String>): List<String> {
    val (kept, warnings) = flags.partition {
        it == "answer_missing" || it == USER_ANSWER_FLAG || it.startsWith(ACCEPTED_PREFIX)
    }
    return (kept + warnings.map { ACCEPTED_PREFIX + it }).distinct()
}

fun flagsFromJson(text: String): List<String> =
    runCatching {
        (Json.parseToJsonElement(text) as? JsonArray)
            ?.mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p !is JsonNull }?.content }
            .orEmpty()
    }.getOrDefault(emptyList())

fun pagesToJson(pages: List<PageInfo>): String =
    JsonArray(
        pages.map { page ->
            buildJsonObject {
                put("name", page.name)
                put("chapter", page.chapter)
            }
        },
    ).toString()

fun pagesFromJson(text: String): List<PageInfo> =
    runCatching {
        (Json.parseToJsonElement(text) as? JsonArray)?.map { element ->
            val obj = element as? JsonObject
            val name = (obj?.get("name") as? JsonPrimitive)?.content.orEmpty()
            val chapter = (obj?.get("chapter") as? JsonPrimitive)?.content?.toIntOrNull() ?: 0
            PageInfo(name, chapter)
        }.orEmpty()
    }.getOrDefault(emptyList())

fun sourceKindOf(text: String?): SourceKind =
    SourceKind.entries.firstOrNull { it.name == text } ?: SourceKind.NONE

fun QuestionEntity.toRow(): QuestionRow = QuestionRow(
    questionId = questionId,
    chapter = chapter,
    number = number,
    sortKey = sortKey,
    imagePath = imagePath,
    answerLabel = answerLabel,
    answerImagePath = answerImagePath,
    flags = reviewFlags(flagsJson),
    removed = removed,
    manual = origin == ORIGIN_MANUAL,
    starred = starred,
    seen = seen,
    page = page,
    box = boxFromJson(boxJson),
)
