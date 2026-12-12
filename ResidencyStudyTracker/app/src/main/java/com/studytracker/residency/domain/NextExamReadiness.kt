package com.studytracker.residency.domain

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.ceil

data class ExamBookReadiness(
    val name: String,
    val pages: Int?,
    val readPages: Int,
    val projectedCompletion: LocalDate?,
    val complete: Boolean
) {
    val atRisk: Boolean
        get() = !complete && projectedCompletion != null
}

data class NextExamReadiness(
    val exam: Exam,
    val daysUntil: Int,
    val books: List<ExamBookReadiness>,
    val unmatched: Boolean,
    val projectionAvailable: Boolean,
    val projectionUsesDefaultSchedule: Boolean = false
)

/**
 * Evaluates only the nearest upcoming unfinished exam. Exam subject text is matched
 * against configured book names and aliases; unmatched text is never guessed.
 */
object NextExamReadinessCalculator {
    fun calculate(
        config: PlanConfig,
        log: List<DayLog>,
        today: LocalDate,
        autoCompletionOverrides: Set<Int> = emptySet()
    ): NextExamReadiness? {
        val next = config.exams
            .filter { exam ->
                !exam.date.isBefore(today) &&
                    !exam.done &&
                    !(exam.roundId == config.settings.paceRoundId &&
                        exam.id !in autoCompletionOverrides &&
                        log.any { it.date == exam.date && it.mock != null })
            }
            .minByOrNull { it.date } ?: return null

        val matched = config.subjects.filter { subject ->
            val terms = buildList {
                add(subject.name)
                config.aliases.filterValues { it.equals(subject.name, ignoreCase = true) }
                    .keys.forEach(::add)
            }
            terms.any { term -> containsWholeTerm(next.subjects, term) }
        }
        if (matched.isEmpty()) {
            return NextExamReadiness(
                next, ChronoUnit.DAYS.between(today, next.date).toInt(),
                emptyList(), unmatched = true, projectionAvailable = false
            )
        }

        val round = config.rounds.firstOrNull { it.id == next.roundId }
        val roundLogs = if (round == null) emptyList() else log.filter {
            !it.date.isBefore(round.start) && !it.date.isAfter(minOf(today, round.end))
        }
        // Custom segments belong to the currently selected pace round. For a later
        // exam round, build a fresh proportional schedule rather than reusing old dates.
        val projectionConfig = when {
            round == null -> null
            next.roundId == config.settings.paceRoundId -> config
            else -> config.copy(
                settings = config.settings.copy(paceRoundId = next.roundId),
                segments = emptyList()
            )
        }
        val readByBook = HashMap<String, Int>()
        for (day in roundLogs) for (entry in day.entries) {
            val subject = PaceEngine.resolveSubject(config, entry.subject) ?: continue
            readByBook[subject.name] = (readByBook[subject.name] ?: 0) + entry.pages.coerceAtLeast(0)
        }

        val activeRange = projectionConfig?.let(PaceEngine::roundDayRange)
        val projectionAvailable = activeRange != null
        val baseline = if (projectionAvailable) PaceEngine.baselineCumulative(projectionConfig!!) else emptyList()
        val through = if (activeRange != null && today >= config.dateOf(activeRange.first)) {
            minOf(config.dayOf(today), activeRange.last)
        } else 0
        val plannedToday = if (through >= 1 && through <= baseline.size) baseline[through - 1] else 0.0
        val actualFrontier = if (projectionAvailable) {
            BookPageProgressCalculator.calculate(
                projectionConfig!!, log, through, plannedToday
            ).studied?.cumulativePages ?: 0
        } else 0
        val readingDaysElapsed = if (through >= 1) {
            GroupId.entries.flatMap { PaceEngine.readingDays(projectionConfig!!, it) }
                .distinct().count { it <= through }
        } else 0
        val averagePlannedPages = if (readingDaysElapsed > 0) plannedToday / readingDaysElapsed else 0.0
        val delayDays = if (averagePlannedPages > 0.0) {
            ceil((plannedToday - actualFrontier).coerceAtLeast(0.0) / averagePlannedPages).toInt()
        } else 0

        val orderedBooks = (config.settings.groupOrder + GroupId.entries)
            .distinct()
            .flatMap { group -> config.subjects.filter { it.group == group } }
        var cumulativeEnd = 0
        var unknownPageCountBefore = false
        val plannedFinishByName = HashMap<String, LocalDate>()
        if (projectionAvailable && baseline.isNotEmpty()) {
            for (book in orderedBooks) {
                val pages = book.pages
                if (pages == null || pages <= 0) {
                    unknownPageCountBefore = true
                    continue
                }
                cumulativeEnd += pages
                if (unknownPageCountBefore) continue
                val plannedDay = baseline.indexOfFirst { it + 0.0001 >= cumulativeEnd.toDouble() } + 1
                if (plannedDay > 0 && plannedDay <= baseline.size) {
                    plannedFinishByName[book.name] = config.dateOf(plannedDay).plusDays(delayDays.toLong())
                }
            }
        }

        val books = matched.map { subject ->
            val total = subject.pages
            val read = (readByBook[subject.name] ?: 0).coerceAtLeast(0)
            val complete = total != null && total > 0 && read >= total
            ExamBookReadiness(
                name = subject.name,
                pages = total,
                readPages = if (total != null && total > 0) read.coerceAtMost(total) else read,
                projectedCompletion = if (complete) null else plannedFinishByName[subject.name],
                complete = complete
            )
        }
        return NextExamReadiness(
            exam = next,
            daysUntil = ChronoUnit.DAYS.between(today, next.date).toInt(),
            books = books,
            unmatched = false,
            projectionAvailable = projectionAvailable,
            projectionUsesDefaultSchedule = next.roundId != config.settings.paceRoundId
        )
    }

    private fun containsWholeTerm(text: String, term: String): Boolean {
        val clean = term.trim()
        if (clean.isEmpty()) return false
        val pattern = Regex(
            "(?<![\\p{L}\\p{N}])" + Regex.escape(clean) + "(?![\\p{L}\\p{N}])",
            RegexOption.IGNORE_CASE
        )
        return pattern.containsMatchIn(text)
    }
}
