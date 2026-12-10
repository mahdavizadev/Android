package com.studytracker.residency.domain

import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit

enum class GroupId { A, B, C }
enum class Institute { KAMRAN, MEDMOSHAVER }
enum class ThemeMode { SYSTEM, LIGHT, DARK }
enum class ThemePalette { ROUNDS, CLAUDE, OCEAN, LAVENDER }
enum class PaceMode { UNIFIED, GROUPS }

data class JDate(val y: Int, val m: Int, val d: Int)

data class Settings(
    val anchor: LocalDate,
    val exam: LocalDate,
    val hoursPerDay: Double = 6.0,
    val blockMinutes: Int = 30,
    val groupOrder: List<GroupId> = listOf(GroupId.A, GroupId.B, GroupId.C),
    val placeholderSegments: Boolean = true,
    val paceRoundId: Int = 1,
    val paceMode: PaceMode = PaceMode.GROUPS,
    val reminder: LocalTime? = null,
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val themePalette: ThemePalette = ThemePalette.CLAUDE
)

data class GroupCfg(val id: GroupId, val total: Int, val baselinePace: Int)
data class Round(val id: Int, val name: String, val start: LocalDate, val end: LocalDate)
data class Segment(val group: GroupId, val fromDay: Int, val toDay: Int)
data class Subject(val name: String, val group: GroupId, val pages: Int?)

/**
 * Moves a book one position within its own group. Group ordering remains controlled separately
 * by Settings.groupOrder, while this list order determines the book sequence inside each group.
 */
fun moveSubjectWithinGroup(subjects: List<Subject>, name: String, delta: Int): List<Subject> {
    if (delta != -1 && delta != 1) return subjects
    val currentIndex = subjects.indexOfFirst { it.name == name }
    if (currentIndex < 0) return subjects

    val group = subjects[currentIndex].group
    val groupIndices = subjects.indices.filter { subjects[it].group == group }
    val groupPosition = groupIndices.indexOf(currentIndex)
    val targetIndex = groupIndices.getOrNull(groupPosition + delta) ?: return subjects

    return subjects.toMutableList().also { ordered ->
        val current = ordered[currentIndex]
        ordered[currentIndex] = ordered[targetIndex]
        ordered[targetIndex] = current
    }
}

data class Exam(
    val id: Int,
    val roundId: Int,
    val date: LocalDate,
    val institute: Institute,
    val subjects: String,
    val questions: Int,
    val note: String,
    val done: Boolean = false,
    val score: String? = null
)

data class PlanConfig(
    val settings: Settings,
    val groups: List<GroupCfg>,
    val rounds: List<Round>,
    val mockDates: List<LocalDate>,
    val segments: List<Segment>,
    val subjects: List<Subject>,
    val exams: List<Exam>,
    val aliases: Map<String, String>,
    val ankiDoneSubjects: Set<String> = emptySet(),
    /** Fraction of a mock day excluded from reading capacity: 1.0 = full day, 0.5 = half day. */
    val mockDayExclusions: Map<LocalDate, Double> = emptyMap()
) {
    fun dayOf(date: LocalDate): Int = ChronoUnit.DAYS.between(settings.anchor, date).toInt() + 1
    fun dateOf(day: Int): LocalDate = settings.anchor.plusDays((day - 1).toLong())
}

data class Entry(val subject: String, val pages: Int)
data class Mock(val n: Int, val score: String?)
data class DayLog(
    val date: LocalDate,
    val entries: List<Entry>,
    val sheet: String?,
    val anki: Int?,
    val mock: Mock?,
    val note: String,
    val rapidReviewDone: Boolean = false,
    val testDone: Boolean = false
)
