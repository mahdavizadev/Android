package com.studytracker.residency.domain

/**
 * Decides which compensation-pool cards earn credit today.
 *
 * Compensation work means studying a card for the first time (or suspending it). Reviewing a
 * card that was already studied before today is the "Anki reviews due today" goal, not
 * compensation, and does not shrink the compensation pool.
 */
object CompensationCredit {
    /**
     * @param reviewedToday pool cards whose last review falls on today's local date.
     * @param introducedToday result of Anki's `introduced:1` search (cards first answered
     *   today), or null when this AnkiDroid version cannot run that search.
     * @param dueReviewBaseline today's start-of-day green-review list; used only as a
     *   fallback exclusion when [introducedToday] is unavailable.
     */
    fun firstStudyIds(
        reviewedToday: Set<Long>,
        introducedToday: Set<Long>?,
        dueReviewBaseline: Set<Long>
    ): Set<Long> =
        if (introducedToday != null) reviewedToday.intersect(introducedToday)
        else reviewedToday - dueReviewBaseline
}
