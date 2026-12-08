package com.studytracker.residency.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class BookOrderTest {
    private val subjects = listOf(
        Subject("Pulmonology", GroupId.A, 100),
        Subject("Cardiology", GroupId.A, 200),
        Subject("Nephrology", GroupId.B, 300),
        Subject("Rheumatology", GroupId.A, 150),
        Subject("Hematology", GroupId.B, 250)
    )

    @Test
    fun movesBookEarlierWithinItsGroupWithoutChangingOtherGroups() {
        val moved = moveSubjectWithinGroup(subjects, "Rheumatology", -1)

        assertEquals(
            listOf("Pulmonology", "Rheumatology", "Nephrology", "Cardiology", "Hematology"),
            moved.map { it.name }
        )
        assertEquals(
            listOf("Nephrology", "Hematology"),
            moved.filter { it.group == GroupId.B }.map { it.name }
        )
    }

    @Test
    fun movesBookLaterWithinItsGroup() {
        val moved = moveSubjectWithinGroup(subjects, "Pulmonology", 1)
        assertEquals(
            listOf("Cardiology", "Pulmonology", "Nephrology", "Rheumatology", "Hematology"),
            moved.map { it.name }
        )
    }

    @Test
    fun firstAndLastBooksCannotMovePastTheirGroupBoundary() {
        assertEquals(subjects, moveSubjectWithinGroup(subjects, "Pulmonology", -1))
        assertEquals(subjects, moveSubjectWithinGroup(subjects, "Hematology", 1))
    }

    @Test
    fun unknownBookAndInvalidDirectionAreNoOps() {
        assertEquals(subjects, moveSubjectWithinGroup(subjects, "Unknown", 1))
        assertEquals(subjects, moveSubjectWithinGroup(subjects, "Pulmonology", 0))
    }
}
