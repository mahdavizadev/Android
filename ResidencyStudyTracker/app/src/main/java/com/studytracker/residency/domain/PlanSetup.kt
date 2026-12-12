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
        rapidReviewDays: Int,
        customRoundDays: List<Int>? = null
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
        val lengths = if (customRoundDays != null) {
            require(customRoundDays.size == readingRoundCount) {
                "Enter one custom duration for each of the $readingRoundCount reading rounds."
            }
            require(customRoundDays.all { it > 0 }) { "Every round must have at least one day." }
            require(customRoundDays.sum() == readingDays) {
                "Custom round durations must add up to $readingDays reading days."
            }
            customRoundDays
        } else {
            val weightSum = weights.sum()
            val exact = weights.map { readingDays * it / weightSum }
            val result = exact.map { floor(it).toInt() }.toMutableList()
            var remaining = readingDays - result.sum()
            val order = exact.indices.sortedWith(
                compareByDescending<Int> { exact[it] - floor(exact[it]) }.thenBy { it }
            )
            var cursor = 0
            while (remaining > 0) {
                result[order[cursor % order.size]]++
                cursor++
                remaining--
            }
            result
        }

        val rounds = mutableListOf<Round>()
        var next = start
        lengths.forEachIndexed { index, days ->
            val end = next.plusDays(days.toLong() - 1L)
            rounds += Round(index + 1, "Round ${index + 1}", next, end)
            next = end.plusDays(1)
        }
        if (rapidReviewDays > 0) {
            val reviewStart = exam.minusDays(rapidReviewDays.toLong())
            rounds += Round(readingRoundCount + 1, "Rapid review", reviewStart, exam.minusDays(1))
        }
        return rounds
    }

    /**
     * Recalculates only the uncompleted part of the schedule. Completed rounds keep their
     * original dates; an in-progress round keeps its original start date so earlier logs
     * remain inside it. The caller retains the log table unchanged.
     */
    fun recalculateFutureRounds(
        existing: List<Round>,
        today: LocalDate,
        exam: LocalDate,
        rapidReviewDays: Int
    ): List<Round> {
        require(rapidReviewDays in 0..60) { "Rapid review must be between 0 and 60 days." }
        require(exam.isAfter(today)) { "The exam date must be in the future to recalculate." }
        val ordered = existing.sortedBy { it.id }
        val review = ordered.lastOrNull { isReview(it) }
        val reading = ordered.filterNot { isReview(it) }
        require(reading.size in 1..6) { "The proportional scheduler supports 1 to 6 reading rounds." }

        val completed = reading.filter { it.end.isBefore(today) }
        val current = reading.firstOrNull { !it.start.isAfter(today) && !it.end.isBefore(today) }
        val completedIds = completed.map { it.id }.toSet()
        val remaining = reading.filterNot { it.id in completedIds }
        val scheduleStart = if (today.isBefore(reading.first().start)) reading.first().start else today
        val reviewStart = exam.minusDays(rapidReviewDays.toLong())
        val available = ChronoUnit.DAYS.between(scheduleStart, reviewStart).toInt()
        if (remaining.isNotEmpty()) {
            require(available >= remaining.size) {
                "There are not enough future days for the remaining rounds and rapid review."
            }
        }

        // The stored round dates are the source of truth: they already encode either the
        // default ratio or the user's custom durations. Reuse those proportions instead of
        // silently replacing custom schedules with the built-in defaults.
        val weights = remaining.map { oldRound ->
            (ChronoUnit.DAYS.between(oldRound.start, oldRound.end) + 1L).toDouble().coerceAtLeast(1.0)
        }
        val lengths = if (remaining.isEmpty()) emptyList() else {
            val exact = weights.map { available * it / weights.sum() }
            val result = exact.map { floor(it).toInt() }.toMutableList()
            var extra = available - result.sum()
            val order = exact.indices.sortedWith(
                compareByDescending<Int> { exact[it] - floor(exact[it]) }.thenBy { it }
            )
            var cursor = 0
            while (extra > 0) {
                result[order[cursor % order.size]]++
                cursor++
                extra--
            }
            result
        }

        val rebuilt = mutableListOf<Round>()
        rebuilt += completed
        var next = scheduleStart
        remaining.forEachIndexed { index, old ->
            val start = if (index == 0 && current?.id == old.id) old.start else next
            val end = next.plusDays(lengths[index].toLong() - 1L)
            rebuilt += old.copy(start = start, end = end)
            next = end.plusDays(1)
        }
        if (rapidReviewDays > 0) {
            val reviewId = review?.id ?: ((ordered.maxOfOrNull { it.id } ?: 0) + 1)
            rebuilt += Round(reviewId, review?.name ?: "Rapid review", reviewStart, exam.minusDays(1))
        }
        return rebuilt.sortedBy { it.id }
    }

    private fun isReview(round: Round): Boolean =
        round.name.contains("review", ignoreCase = true) ||
            round.name.contains("quick", ignoreCase = true)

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
        hoursPerDay: Double,
        customRoundDays: List<Int>? = null
    ): PlanConfig {
        val rounds = buildRounds(start, exam, readingRoundCount, rapidReviewDays, customRoundDays)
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
