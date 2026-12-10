package com.studytracker.residency.domain

import java.time.LocalDate

/**
 * Enforces the configured page count for each named book independently within each study round.
 *
 * A transition may preserve an already-existing over-limit history (for example, so the user
 * can edit a note or correct another date), but it may never create or worsen an over-limit
 * total. Lowering a book's configured total below its existing logged pages is also rejected.
 */
object BookPageLimits {
    data class Violation(val subject: String, val loggedPages: Int, val pageLimit: Int) {
        fun message(): String =
            "$subject: $loggedPages pages are logged, but the book is set to $pageLimit pages. " +
                "Reduce the logged pages or correct the book's total page count."
    }

    fun canonicalName(config: PlanConfig, name: String): String =
        PaceEngine.resolveSubject(config, name)?.name ?: name.trim()

    fun pagesLogged(
        config: PlanConfig,
        log: List<DayLog>,
        subjectName: String,
        excludingDate: LocalDate? = null
    ): Int {
        val canonical = canonicalName(config, subjectName)
        return log.asSequence()
            .filter { excludingDate == null || it.date != excludingDate }
            .flatMap { it.entries.asSequence() }
            .filter { canonicalName(config, it.subject).equals(canonical, ignoreCase = true) }
            .sumOf { it.pages.coerceAtLeast(0) }
    }

    /** Returns only violations newly introduced or made worse by this proposed data change. */
    fun findNewViolations(
        previousConfig: PlanConfig?,
        previousLog: List<DayLog>,
        nextConfig: PlanConfig,
        nextLog: List<DayLog>
    ): List<Violation> {
        val previousTotals = previousConfig?.let { totals(it, previousLog) }.orEmpty()
        val nextTotals = totals(nextConfig, nextLog)
        val oldSubjects = previousConfig?.subjects.orEmpty()

        return nextConfig.subjects.mapNotNull { subject ->
            val limit = subject.pages?.coerceAtLeast(0) ?: return@mapNotNull null
            val key = subject.name.trim().lowercase()
            val logged = nextTotals[key] ?: 0
            if (logged <= limit) return@mapNotNull null

            val oldSubject = oldSubjects.firstOrNull {
                it.name.trim().equals(subject.name.trim(), ignoreCase = true)
            }
            val oldLimit = oldSubject?.pages
            val oldKey = oldSubject?.name?.trim()?.lowercase() ?: key
            val oldLogged = previousTotals[oldKey] ?: 0

            val newlyInvalid = previousConfig == null ||
                oldLimit == null ||
                oldLogged <= oldLimit.coerceAtLeast(0) ||
                logged > oldLogged ||
                limit < oldLimit.coerceAtLeast(0)

            if (newlyInvalid) Violation(subject.name, logged, limit) else null
        }
    }

    fun requireNoNewViolations(
        previousConfig: PlanConfig?,
        previousLog: List<DayLog>,
        nextConfig: PlanConfig,
        nextLog: List<DayLog>
    ) {
        val violations = findNewViolations(previousConfig, previousLog, nextConfig, nextLog)
        if (violations.isNotEmpty()) {
            throw IllegalArgumentException(violations.joinToString("\n") { it.message() })
        }
    }

    private fun totals(config: PlanConfig, log: List<DayLog>): Map<String, Int> {
        val byRound = LinkedHashMap<Pair<Int, String>, Int>()
        for (day in log) {
            val roundId = config.rounds.firstOrNull {
                !day.date.isBefore(it.start) && !day.date.isAfter(it.end)
            }?.id ?: Int.MIN_VALUE
            for (entry in day.entries) {
                val key = roundId to canonicalName(config, entry.subject).lowercase()
                byRound[key] = (byRound[key] ?: 0) + entry.pages.coerceAtLeast(0)
            }
        }
        return byRound.entries.groupBy({ it.key.second }, { it.value })
            .mapValues { (_, roundTotals) -> roundTotals.maxOrNull() ?: 0 }
    }
}
