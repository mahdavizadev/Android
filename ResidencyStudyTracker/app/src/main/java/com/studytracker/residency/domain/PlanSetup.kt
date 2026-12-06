package com.studytracker.residency.domain

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.floor

/**
 * Builds a fresh plan from onboarding inputs. Each reading round is a complete pass
 * over the same subject list; the round weights only distribute calendar time.
 */
object PlanSetup {
    private val roundWeights = listOf(12.0, 9.0, 6.0, 4.5, 3.0, 3.0)

    fun buildRounds(
        start: LocalDate,
        exam: LocalDate,
        readingRoundCount: Int,
        rapidReviewDays: Int
    ): List<Round> {
        require(readingRoundCount in 1..6) { "Choose between 1 and 6 reading rounds." }
        require(rapidReviewDays in 0..60) { "Rapid review must be between 0 and 60 days." }
        require(exam.isAfter(start)) { "The exam date must be after the study start date." }

        val totalDays = ChronoUnit.DAYS.between(start, exam).toInt()
        val readingDays = totalDays - rapidReviewDays
        require(readingDays >= readingRoundCount) {
            "There are not enough days for these rounds and the rapid-review period."
        }

        // Fewer rounds discard weights from the beginning, as requested.
        val weights = roundWeights.takeLast(readingRoundCount)
        val weightSum = weights.sum()
        val exact = weights.map { readingDays * it / weightSum }
        val lengths = exact.map { floor(it).toInt() }.toMutableList()
        var remaining = readingDays - lengths.sum()
        val order = exact.indices.sortedWith(
            compareByDescending<Int> { exact[it] - floor(exact[it]) }.thenBy { it }
        )
        var cursor = 0
        while (remaining > 0) {
            lengths[order[cursor % order.size]]++
            cursor++
            remaining--
        }

        val rounds = mutableListOf<Round>()
        var next = start
        lengths.forEachIndexed { index, days ->
            val end = next.plusDays(days.toLong() - 1L)
            rounds += Round(index + 1, "Round ${index + 1}", next, end)
            next = end.plusDays(1)
        }
        val reviewStart = exam.minusDays(rapidReviewDays.toLong())
        rounds += Round(readingRoundCount + 1, "Rapid review", reviewStart, exam.minusDays(1))
        return rounds
    }

    /**
     * Subject line format: Subject name | total pages | optional group (A/B/C).
     * Example: Cardiology | 470 | A
     */
    fun parseSubjects(text: String, grouped: Boolean): List<Subject> {
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        require(lines.isNotEmpty()) { "Add at least one book or subject." }
        val parsed = lines.mapIndexed { index, line ->
            val parts = line.split('|').map { it.trim() }
            require(parts.size in 2..3) {
                "Line ${index + 1}: use Subject | total pages | optional group."
            }
            val name = parts[0]
            require(name.isNotBlank()) { "Line ${index + 1}: subject name is missing." }
            val pages = parts[1].toIntOrNull()
            require(pages != null && pages > 0) {
                "Line ${index + 1}: enter a positive total page count."
            }
            val group = if (grouped && parts.size == 3 && parts[2].isNotBlank()) {
                runCatching { GroupId.valueOf(parts[2].uppercase()) }.getOrElse {
                    throw IllegalArgumentException("Line ${index + 1}: group must be A, B or C.")
                }
            } else GroupId.B
            Subject(name, group, pages)
        }
        val duplicate = parsed.groupBy { it.name.trim().lowercase() }.entries.firstOrNull { it.value.size > 1 }
        require(duplicate == null) { "Subject '${duplicate?.value?.first()?.name}' is listed more than once." }
        return parsed
    }

    /** Mock dates are entered as Jalali dates: YYYY-MM-DD, separated by commas or new lines. */
    fun parseMockDates(text: String): List<LocalDate> = text
        .split(',', '\n', ';')
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .map { raw ->
            val parts = raw.split('-', '/').map { it.trim().toIntOrNull() }
            require(parts.size == 3 && parts.all { it != null }) {
                "Mock date '$raw' must use Jalali YYYY-MM-DD."
            }
            val (year, month, day) = parts.filterNotNull()
            require(Jalali.isValid(year, month, day)) { "Mock date '$raw' is not valid." }
            Jalali.toGregorian(JDate(year, month, day))
        }.distinct().sorted()

    fun createConfig(
        start: LocalDate,
        exam: LocalDate,
        readingRoundCount: Int,
        rapidReviewDays: Int,
        subjects: List<Subject>,
        mockDates: List<LocalDate>,
        paceMode: PaceMode,
        hoursPerDay: Double
    ): PlanConfig {
        val rounds = buildRounds(start, exam, readingRoundCount, rapidReviewDays)
        val totals = GroupId.entries.associateWith { group ->
            subjects.filter { it.group == group }.sumOf { it.pages ?: 0 }
        }
        val groups = GroupId.entries.map { group ->
            GroupCfg(group, totals[group] ?: 0, 100)
        }
        return PlanConfig(
            settings = Settings(
                anchor = start,
                exam = exam,
                hoursPerDay = hoursPerDay,
                blockMinutes = 30,
                groupOrder = listOf(GroupId.A, GroupId.B, GroupId.C),
                placeholderSegments = true,
                paceRoundId = 1,
                paceMode = paceMode
            ),
            groups = groups,
            rounds = rounds,
            mockDates = mockDates,
            segments = emptyList(),
            subjects = subjects,
            exams = emptyList(),
            aliases = emptyMap()
        )
    }
}
