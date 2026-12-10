package com.studytracker.residency.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.studytracker.residency.domain.DayLog
import com.studytracker.residency.domain.Entry
import com.studytracker.residency.domain.Exam
import com.studytracker.residency.domain.GroupCfg
import com.studytracker.residency.domain.GroupId
import com.studytracker.residency.domain.Institute
import com.studytracker.residency.domain.Mock
import com.studytracker.residency.domain.PlanConfig
import com.studytracker.residency.domain.PaceMode
import com.studytracker.residency.domain.Round
import com.studytracker.residency.domain.Segment
import com.studytracker.residency.domain.Settings
import com.studytracker.residency.domain.Subject
import com.studytracker.residency.domain.ThemeMode
import com.studytracker.residency.domain.ThemePalette
import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.LocalTime

// ---------------------------------------------------------------------------
// Room entities. Dates are ISO strings (yyyy-MM-dd), enums are stored by name.
// The same classes are used inside the backup JSON, so they are @Serializable.
// ---------------------------------------------------------------------------

@Serializable
@Entity(tableName = "plan_settings")
data class SettingsEntity(
    @PrimaryKey val id: Int = 1,
    val anchor: String,
    val exam: String,
    val hoursPerDay: Double,
    val blockMinutes: Int,
    val groupOrder: String,
    val placeholderSegments: Boolean,
    val paceRoundId: Int,
    val reminder: String?,
    val theme: String,
    val ankiDoneSubjects: String = "",
    val paceMode: String = "GROUPS",
    @ColumnInfo(defaultValue = "'ROUNDS'") val themePalette: String = "CLAUDE"
)

@Serializable
@Entity(tableName = "plan_groups")
data class GroupEntity(
    @PrimaryKey val id: String,
    val total: Int,
    val baselinePace: Int
)

@Serializable
@Entity(tableName = "plan_rounds")
data class RoundEntity(
    @PrimaryKey val id: Int,
    val name: String,
    val startDate: String,
    val endDate: String
)

@Serializable
@Entity(tableName = "plan_mocks")
data class MockDateEntity(
    @PrimaryKey val date: String,
    @ColumnInfo(defaultValue = "1.0") val excludedDays: Double = 1.0
)

@Serializable
@Entity(tableName = "plan_segments")
data class SegmentEntity(
    @PrimaryKey val position: Int,
    val groupId: String,
    val fromDay: Int,
    val toDay: Int
)

@Serializable
@Entity(tableName = "plan_subjects")
data class SubjectEntity(
    @PrimaryKey val name: String,
    val position: Int,
    val groupId: String,
    val pages: Int?
)

@Serializable
@Entity(tableName = "plan_aliases")
data class AliasEntity(
    @PrimaryKey val alias: String,
    val subject: String
)

@Serializable
@Entity(tableName = "plan_exams")
data class ExamEntity(
    @PrimaryKey val id: Int,
    val roundId: Int,
    val date: String,
    val institute: String,
    val subjects: String,
    val questions: Int,
    val note: String,
    val done: Boolean,
    val score: String?
)

@Serializable
@Entity(tableName = "log_days")
data class LogDayEntity(
    @PrimaryKey val date: String,
    val sheet: String?,
    val anki: Int?,
    val mockN: Int?,
    val mockScore: String?,
    val note: String,
    @ColumnInfo(defaultValue = "0") val rapidReviewDone: Boolean = false,
    @ColumnInfo(defaultValue = "0") val testDone: Boolean = false
)

@Serializable
@Entity(tableName = "log_entries", indices = [Index("date")])
data class LogEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val date: String,
    val position: Int,
    val subject: String,
    val pages: Int
)

/** One row per change domain. Writers bump the row, readers observe it (see RoomPlanRepository). */
@Entity(tableName = "plan_revision")
data class RevisionEntity(
    @PrimaryKey val id: Int,
    val stamp: Long
)

// ---------------------------------------------------------------------------
// Row bundles (also the payload of the backup file)
// ---------------------------------------------------------------------------

@Serializable
data class ConfigRows(
    val settings: SettingsEntity,
    val groups: List<GroupEntity>,
    val rounds: List<RoundEntity>,
    val mocks: List<MockDateEntity>,
    val segments: List<SegmentEntity>,
    val subjects: List<SubjectEntity>,
    val aliases: List<AliasEntity>,
    val exams: List<ExamEntity>
)

@Serializable
data class LogRows(
    val days: List<LogDayEntity>,
    val entries: List<LogEntryEntity>
)

// ---------------------------------------------------------------------------
// Mapping: model -> rows
// ---------------------------------------------------------------------------

private fun encodeOrder(order: List<GroupId>): String = order.joinToString(",") { it.name }

private fun decodeOrder(text: String): List<GroupId> =
    text.split(',').map { it.trim() }.filter { it.isNotEmpty() }.map { GroupId.valueOf(it) }

internal fun Settings.toEntity(): SettingsEntity = SettingsEntity(
    id = 1,
    anchor = anchor.toString(),
    exam = exam.toString(),
    hoursPerDay = hoursPerDay,
    blockMinutes = blockMinutes,
    groupOrder = encodeOrder(groupOrder),
    placeholderSegments = placeholderSegments,
    paceRoundId = paceRoundId,
    reminder = reminder?.withSecond(0)?.withNano(0)?.toString(),
    theme = theme.name,
    paceMode = paceMode.name,
    themePalette = themePalette.name
)

/**
 * [segmentsToStore] is what goes into the segments table. The repository passes an empty list
 * when the segments are auto-built, so they are rebuilt whenever the config changes.
 */
internal fun PlanConfig.toRows(segmentsToStore: List<Segment> = segments): ConfigRows = ConfigRows(
    settings = settings.toEntity().copy(ankiDoneSubjects = ankiDoneSubjects.joinToString("\u001F")),
    groups = groups.map { GroupEntity(it.id.name, it.total, it.baselinePace) },
    rounds = rounds.map { RoundEntity(it.id, it.name, it.start.toString(), it.end.toString()) },
    mocks = mockDates.map { it.toString() }.distinct().sorted().map { date ->
        MockDateEntity(date, mockDayExclusions[LocalDate.parse(date)]?.coerceIn(0.5, 1.0) ?: 1.0)
    },
    segments = segmentsToStore.mapIndexed { i, s -> SegmentEntity(i, s.group.name, s.fromDay, s.toDay) },
    subjects = subjects.mapIndexed { i, s -> SubjectEntity(s.name, i, s.group.name, s.pages) },
    aliases = aliases.map { (alias, subject) -> AliasEntity(alias, subject) },
    exams = exams.map {
        ExamEntity(
            id = it.id,
            roundId = it.roundId,
            date = it.date.toString(),
            institute = it.institute.name,
            subjects = it.subjects,
            questions = it.questions,
            note = it.note,
            done = it.done,
            score = it.score
        )
    }
)

internal fun List<DayLog>.toLogRows(): LogRows {
    val byDate = LinkedHashMap<LocalDate, DayLog>()
    for (d in this) byDate[d.date] = d // a later day with the same date wins
    val ordered = byDate.values.sortedBy { it.date }
    return LogRows(
        days = ordered.map {
            LogDayEntity(
                date = it.date.toString(),
                sheet = it.sheet,
                anki = it.anki,
                mockN = it.mock?.n,
                mockScore = it.mock?.score,
                note = it.note,
                rapidReviewDone = it.rapidReviewDone,
                testDone = it.testDone
            )
        },
        entries = ordered.flatMap { d ->
            d.entries.mapIndexed { i, e -> LogEntryEntity(0L, d.date.toString(), i, e.subject, e.pages) }
        }
    )
}

// ---------------------------------------------------------------------------
// Mapping: rows -> model. Strict: invalid dates or enum names throw
// (DateTimeException / IllegalArgumentException).
// ---------------------------------------------------------------------------

internal fun SettingsEntity.toModel(): Settings = Settings(
    anchor = LocalDate.parse(anchor),
    exam = LocalDate.parse(exam),
    hoursPerDay = hoursPerDay,
    blockMinutes = blockMinutes,
    groupOrder = decodeOrder(groupOrder),
    placeholderSegments = placeholderSegments,
    paceRoundId = paceRoundId,
    reminder = reminder?.let { LocalTime.parse(it) },
    theme = runCatching { ThemeMode.valueOf(theme) }.getOrDefault(ThemeMode.SYSTEM),
    paceMode = runCatching { PaceMode.valueOf(paceMode) }.getOrDefault(PaceMode.GROUPS),
    themePalette = runCatching { ThemePalette.valueOf(themePalette) }.getOrDefault(ThemePalette.CLAUDE)
)

internal fun ConfigRows.toConfig(): PlanConfig = PlanConfig(
    settings = settings.toModel(),
    groups = groups.sortedBy { it.id }.map { GroupCfg(GroupId.valueOf(it.id), it.total, it.baselinePace) },
    rounds = rounds.sortedBy { it.id }.map {
        Round(it.id, it.name, LocalDate.parse(it.startDate), LocalDate.parse(it.endDate))
    },
    mockDates = mocks.map { LocalDate.parse(it.date) }.sorted(),
    mockDayExclusions = mocks.associate { LocalDate.parse(it.date) to it.excludedDays.coerceIn(0.5, 1.0) },
    segments = segments.sortedBy { it.position }.map {
        Segment(GroupId.valueOf(it.groupId), it.fromDay, it.toDay)
    },
    subjects = subjects.sortedBy { it.position }.map {
        Subject(it.name, GroupId.valueOf(it.groupId), it.pages)
    },
    exams = exams.sortedBy { it.id }.map {
        Exam(
            id = it.id,
            roundId = it.roundId,
            date = LocalDate.parse(it.date),
            institute = Institute.valueOf(it.institute),
            subjects = it.subjects,
            questions = it.questions,
            note = it.note,
            done = it.done,
            score = it.score
        )
    },
    aliases = aliases.associate { it.alias to it.subject },
    ankiDoneSubjects = settings.ankiDoneSubjects.split("\u001F").filter { it.isNotBlank() }.toSet()
)

internal fun logFromRows(days: List<LogDayEntity>, entries: List<LogEntryEntity>): List<DayLog> {
    val byDate = entries.groupBy { it.date }
    return days.sortedBy { it.date }.map { d ->
        DayLog(
            date = LocalDate.parse(d.date),
            entries = (byDate[d.date] ?: emptyList())
                .sortedBy { it.position }
                .map { Entry(it.subject, it.pages) },
            sheet = d.sheet,
            anki = d.anki,
            mock = d.mockN?.let { Mock(it, d.mockScore) },
            note = d.note,
            rapidReviewDone = d.rapidReviewDone,
            testDone = d.testDone
        )
    }
}
