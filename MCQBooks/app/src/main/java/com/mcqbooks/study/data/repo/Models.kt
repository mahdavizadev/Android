package com.mcqbooks.study.data.repo

/** A box in fractions of the page (0..1). */
data class NormBox(val x0: Float, val y0: Float, val x1: Float, val y1: Float)

enum class ChapterStatus { NO_TOTAL, MATCH, MISSING, EXTRA }

enum class SourceKind { NONE, PDF, IMAGES }

/** diff = detected - actual (0 if actual is null); chapter 0 = pages before the first opener. */
data class ChapterSummary(
    val chapter: Int,
    val detected: Int,
    val actual: Int?,
    val status: ChapterStatus,
    val diff: Int,
    val forcedVerified: Boolean,
    val flagged: Int,
    val noAnswer: Int,
    val removed: Int,
    val starred: Int,
    val seen: Int,
    val previewPath: String?,
    val firstPage: Int?,
)

data class LibraryBook(
    val id: Long,
    val name: String,
    val dirName: String,
    val total: Int,
    val starred: Int,
    val seen: Int,
    val chapters: Int,
    val verifiedChapters: Int,
    val sourceKind: SourceKind,
    val style: String? = null,
    val missingAnswers: Int = 0,
    val optionProblems: Int = 0,
)

data class PageInfo(val name: String, val chapter: Int)

data class BookInfo(
    val id: Long,
    val name: String,
    val dirName: String,
    val style: String?,
    val sourceKind: SourceKind,
    val pages: List<PageInfo>,
)

/** Paths are relative to the book folder. */
data class QuestionRow(
    val questionId: String,
    val chapter: Int,
    val number: Int,
    val sortKey: Long,
    val imagePath: String?,
    val answerLabel: String?,
    val answerImagePath: String?,
    val flags: List<String>,
    val removed: Boolean,
    val manual: Boolean,
    val starred: Boolean,
    val seen: Boolean,
    val page: Int?,
    val box: NormBox?,
)
