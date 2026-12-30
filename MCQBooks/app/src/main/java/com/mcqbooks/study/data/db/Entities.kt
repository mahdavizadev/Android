package com.mcqbooks.study.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

const val ORIGIN_AUTO = "auto"
const val ORIGIN_MANUAL = "manual"

@Entity(tableName = "books", indices = [Index(value = ["name"], unique = true)])
data class BookEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val style: String?,
    /** Folder under filesDir/library that holds this book's files. */
    val dirName: String,
    val importedAt: Long,
    /** 'NONE' | 'PDF' | 'IMAGES'. Added in database version 3. */
    @ColumnInfo(defaultValue = "'NONE'") val sourceKind: String = "NONE",
    val sourcePath: String? = null,
    @ColumnInfo(defaultValue = "0") val pageCount: Int = 0,
    /** JSON array of {"name","chapter"}, one per page. */
    @ColumnInfo(defaultValue = "'[]'") val pagesJson: String = "[]",
)

@Entity(
    tableName = "questions",
    primaryKeys = ["bookId", "questionId"],
    foreignKeys = [
        ForeignKey(
            entity = BookEntity::class,
            parentColumns = ["id"],
            childColumns = ["bookId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class QuestionEntity(
    val bookId: Long,
    val questionId: String,
    val chapter: Int,
    /** Display number: rank among the non-removed questions of the chapter (0 when removed). */
    val number: Int,
    /** Rank by sortKey over the whole book. */
    val position: Int,
    /** Path relative to the book folder, for example images/ch01_q001.webp. */
    val imagePath: String?,
    val answerLabel: String?,
    val answerImagePath: String?,
    val flagsJson: String,
    val starred: Boolean = false,
    val seen: Boolean = false,
    val lastSeenAt: Long? = null,
    /** page*100000 + col*10000 + y. Added in database version 3. */
    @ColumnInfo(defaultValue = "0") val sortKey: Long = 0,
    @ColumnInfo(defaultValue = "0") val removed: Boolean = false,
    @ColumnInfo(defaultValue = "'auto'") val origin: String = "auto",
    val legacyId: String? = null,
    val page: Int? = null,
    /** "[x0,y0,x1,y1]" page fractions of the first piece. */
    val boxJson: String? = null,
    @ColumnInfo(defaultValue = "0") val starHits: Int = 0,
    @ColumnInfo(defaultValue = "0") val seenCount: Int = 0,
)

/** Per chapter: the typed "in the book" total, the manual green flag and the preview. */
@Entity(
    tableName = "chapter_meta",
    primaryKeys = ["bookId", "chapter"],
    foreignKeys = [
        ForeignKey(
            entity = BookEntity::class,
            parentColumns = ["id"],
            childColumns = ["bookId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class ChapterMetaEntity(
    val bookId: Long,
    val chapter: Int,
    val actualCount: Int? = null,
    @ColumnInfo(defaultValue = "0") val forcedVerified: Boolean = false,
    val previewPath: String? = null,
    val firstPage: Int? = null,
)

/** A resumable session: one row per book, chapter selection and filter combination. */
@Entity(
    tableName = "session_state",
    primaryKeys = ["bookId", "mode"],
    foreignKeys = [
        ForeignKey(
            entity = BookEntity::class,
            parentColumns = ["id"],
            childColumns = ["bookId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class SessionStateEntity(
    val bookId: Long,
    val mode: String,
    val shuffled: Boolean,
    val seed: Long,
    val index: Int,
    /** Question shown last; more reliable than the index if the list changed. */
    val questionId: String?,
    /** Comma separated chapter numbers for the by-chapter mode, otherwise empty. */
    val chapters: String,
    val updatedAt: Long,
    /** The session's question ids in order, as a JSON array. Added in database version 2. */
    @ColumnInfo(defaultValue = "''") val questionIds: String,
    /** Ids already answered in this session, so each counts once. Added in database version 11. */
    @ColumnInfo(defaultValue = "''") val answeredIds: String = "",
)

@Entity(tableName = "study_rounds", primaryKeys = ["bookId", "roundNumber"], indices = [Index(value = ["bookId"])])
data class StudyRoundEntity(
    val bookId: Long,
    val roundNumber: Int,
    @ColumnInfo(defaultValue = "'[]'") val scopeQuestionIds: String = "[]",
    val startedAt: Long,
    val completedAt: Long? = null,
)

@Entity(tableName = "round_visits", primaryKeys = ["bookId", "roundNumber", "questionId"], indices = [Index(value = ["bookId", "roundNumber"])])
data class RoundVisitEntity(
    val bookId: Long,
    val roundNumber: Int,
    val questionId: String,
    val visitedAt: Long,
)

@Entity(tableName = "star_events", indices = [Index(value = ["bookId", "questionId", "roundNumber"])])
data class StarEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val bookId: Long,
    val questionId: String,
    val roundNumber: Int,
    val starred: Boolean,
    val changedAt: Long,
)

/** Imported study fact. User edits are stored separately in overridesJson, field by field. */
@Entity(tableName = "facts")
data class FactEntity(
    @androidx.room.PrimaryKey val id: String,
    val book: String,
    val topic: String,
    val page: Int,
    val text: String,
    val stars: Int,
    val type: String,
    val drugs: String,
    val tableName: String,
    val rowName: String,
    val colName: String,
    val final70: Boolean,
    val mine: Boolean,
    val q: Int?,
    /** Optional small JPEG encoded as base64. */
    val image: String?,
    val overridesJson: String,
    val deleted: Boolean,
    val sortOrder: Long,
    val importedAt: Long,
    @ColumnInfo(defaultValue = "0") val chapter: Int = 0,
    @ColumnInfo(defaultValue = "''") val chapterTitle: String = "",
)

@Entity(tableName = "facts_rounds")
data class FactsRoundEntity(
    @androidx.room.PrimaryKey val roundNumber: Int,
    val startedAt: Long,
)

@Entity(tableName = "facts_topic_state", primaryKeys = ["roundNumber", "book", "chapter", "topic"])
data class FactsTopicStateEntity(
    val roundNumber: Int,
    val book: String,
    val topic: String,
    val done: Boolean,
    val updatedAt: Long,
    @ColumnInfo(defaultValue = "0") val chapter: Int = 0,
)

@Entity(tableName = "facts_forgot")
data class FactForgotEntity(
    @androidx.room.PrimaryKey val factId: String,
    val markedAt: Long,
)

@Entity(tableName = "facts_meta")
data class FactsMetaEntity(
    @androidx.room.PrimaryKey val key: String,
    val value: String,
)


/** Hard marks are independent for each fact and study round. */
@Entity(tableName = "facts_hard", primaryKeys = ["factId", "roundNumber"], indices = [Index(value = ["roundNumber"])])
data class FactHardEntity(
    val factId: String,
    val roundNumber: Int,
    val markedAt: Long,
)

/** Chapter completion is stable across topic renames and re-imports. */
@Entity(tableName = "facts_chapter_state", primaryKeys = ["roundNumber", "book", "chapter"])
data class FactsChapterStateEntity(
    val roundNumber: Int,
    val book: String,
    val chapter: Int,
    val done: Boolean,
    val updatedAt: Long,
)

/** Sequential read frontier per Facts book. Facts with sortOrder <= lastReadSortOrder are read. */
@Entity(tableName = "facts_read_progress")
data class FactReadProgressEntity(
    @androidx.room.PrimaryKey val book: String,
    val lastReadSortOrder: Long,
    val lastReadFactId: String?,
    val updatedAt: Long,
)

/** Per-fact studied mark (✓), one per round. Screen-order sequential rules use the current round. */
@Entity(tableName = "facts_studied", primaryKeys = ["factId", "roundNumber"])
data class FactStudiedEntity(
    val factId: String,
    val markedAt: Long,
    val roundNumber: Int,
)

/** Small key/value store of the daily plan (settings, today's list). Added in database version 13. */
@Entity(tableName = "plan_meta")
data class PlanMetaEntity(
    @PrimaryKey val key: String,
    val value: String,
)

/**
 * Right/wrong history of one question, counted once per study day. No foreign key on purpose:
 * re-importing or removing a question must never delete its history. Added in database version 13.
 */
@Entity(tableName = "question_stats", primaryKeys = ["bookId", "questionId"])
data class QuestionStatEntity(
    val bookId: Long,
    val questionId: String,
    val answered: Int,
    val wrong: Int,
    /** Last results, oldest first: R right, W wrong, G guessed. */
    val recent: String,
    val lastAt: Long,
    /** Study day (days since 1970, a day starts at 4 a.m.). */
    val lastDay: Long,
    /** Right answers in a row, and the same before today's answer, so it can be corrected. */
    val streak: Int,
    val prevStreak: Int,
)
