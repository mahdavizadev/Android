package com.studytracker.residency.domain

import java.time.LocalDate

/**
 * Converts user-entered absolute page positions into the daily page deltas used by the existing
 * study-plan engine and backup format. Positions are scoped to the round containing the date.
 */
object LastPageLog {
    fun canonicalName(config: PlanConfig, name: String): String =
        PaceEngine.resolveSubject(config, name)?.name ?: name.trim()

    private fun roundOf(config: PlanConfig, date: LocalDate): Round? =
        config.rounds.firstOrNull { !date.isBefore(it.start) && !date.isAfter(it.end) }

    private fun inDateScope(config: PlanConfig, date: LocalDate, selected: LocalDate): Boolean =
        roundOf(config, date)?.id == roundOf(config, selected)?.id

    fun positionBefore(config: PlanConfig, log: List<DayLog>, date: LocalDate, subjectName: String): Int {
        val canonical = canonicalName(config, subjectName)
        return log.asSequence().filter { it.date.isBefore(date) && inDateScope(config, it.date, date) }
            .flatMap { it.entries.asSequence() }
            .filter { canonicalName(config, it.subject).equals(canonical, ignoreCase = true) }
            .sumOf { it.pages.coerceAtLeast(0) }
    }

    fun positionAtEndOfDate(config: PlanConfig, log: List<DayLog>, date: LocalDate, subjectName: String): Int {
        val canonical = canonicalName(config, subjectName)
        return positionBefore(config, log, date, canonical) + log.asSequence().filter { it.date == date }
            .flatMap { it.entries.asSequence() }
            .filter { canonicalName(config, it.subject).equals(canonical, ignoreCase = true) }
            .sumOf { it.pages.coerceAtLeast(0) }
    }

    /** Preserve later saved endpoints when an older day's last-page position is edited. */
    fun replaceDay(config: PlanConfig, existingLog: List<DayLog>, day: DayLog, lastPages: Map<String, Int>): List<DayLog> {
        val targets = lastPages.entries.associate { canonicalName(config, it.key) to it.value }
        val touched = linkedSetOf<String>()
        touched += targets.keys
        existingLog.firstOrNull { it.date == day.date }?.entries?.forEach { touched += canonicalName(config, it.subject) }

        val scoped = existingLog.filter { inDateScope(config, it.date, day.date) }.sortedBy { it.date }
        val original = existingLog.associateBy { it.date }
        val updated = existingLog.associateBy { it.date }.toMutableMap()
        val currentEntries = mutableListOf<Entry>()

        for (name in touched) {
            val before = positionBefore(config, existingLog, day.date, name)
            val desired = targets[name] ?: before
            require(desired >= before) {
                "$name: the previous saved position is page $before. The last page cannot move backwards."
            }
            val limit = config.subjects.firstOrNull { it.name.equals(name, ignoreCase = true) }?.pages
            require(limit == null || desired <= limit) { "$name: the book ends at page $limit." }
            if (desired > before) currentEntries += Entry(name, desired - before)

            var newPosition = desired
            var oldPosition = positionAtEndOfDate(config, existingLog, day.date, name)
            val laterDays = scoped.filter { it.date.isAfter(day.date) && it.entries.any {
                canonicalName(config, it.subject).equals(name, ignoreCase = true)
            } }
            for (later in laterDays) {
                val oldDelta = original[later.date]?.entries.orEmpty()
                    .filter { canonicalName(config, it.subject).equals(name, ignoreCase = true) }
                    .sumOf { it.pages.coerceAtLeast(0) }
                oldPosition += oldDelta
                val newDelta = oldPosition - newPosition
                require(newDelta >= 0) {
                    "$name: this would move the last page beyond a later saved position (page $oldPosition). Adjust the later log first."
                }
                val row = updated[later.date] ?: later
                val kept = row.entries.filterNot { canonicalName(config, it.subject).equals(name, ignoreCase = true) }
                updated[later.date] = row.copy(entries = kept + if (newDelta > 0) listOf(Entry(name, newDelta)) else emptyList())
                newPosition = oldPosition
            }
        }

        updated[day.date] = day.copy(entries = currentEntries)
        return updated.values.filter { it.date == day.date || it.entries != original[it.date]?.entries }.sortedBy { it.date }
    }
}
