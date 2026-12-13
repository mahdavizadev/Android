package com.studytracker.residency.ui.anki

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AnkiRoundsManagerLogicTest {
    @Test
    fun countsEveryQueueAndDueTodayWithoutDroppingSuspendedFromTotal() {
        val result = countAnkiRoundCards(
            deckIds = setOf(10L, 20L),
            rows = listOf(
                AnkiRoundCardRow(10L, -1, 2, dueToday = false),
                AnkiRoundCardRow(10L, 0, 0, dueToday = true),
                AnkiRoundCardRow(10L, 1, 1, dueToday = true),
                AnkiRoundCardRow(10L, 2, 2, dueToday = true),
                AnkiRoundCardRow(10L, 3, 3, dueToday = false),
                AnkiRoundCardRow(20L, 2, 2, dueToday = false),
                AnkiRoundCardRow(20L, 99, 0, dueToday = false),
                AnkiRoundCardRow(999L, 2, 2, dueToday = true)
            )
        )

        assertEquals(5, result.getValue(10L).total)
        assertEquals(1, result.getValue(10L).suspended)
        assertEquals(1, result.getValue(10L).newCards)
        assertEquals(2, result.getValue(10L).learning)
        assertEquals(1, result.getValue(10L).review)
        assertEquals(3, result.getValue(10L).dueToday)
        assertEquals(20.0, result.getValue(10L).suspendedPercent, 0.001)

        assertEquals(2, result.getValue(20L).total)
        assertEquals(1, result.getValue(20L).review)
        assertEquals(1, result.getValue(20L).newCards)
        assertTrue(result.getValue(20L).suspendedPercent == 0.0)
    }

    @Test
    fun defaultsOnlyPharmacologyAndRadiologyToMajor() {
        assertEquals(AnkiRoundGroup.MAJOR, defaultAnkiRoundGroup("The Daughter::14 Pharmacology"))
        assertEquals(AnkiRoundGroup.MAJOR, defaultAnkiRoundGroup("The Daughter::15 Radiology"))
        assertEquals(AnkiRoundGroup.MINOR, defaultAnkiRoundGroup("The Daughter::01 Pulmonogy"))
        assertEquals(AnkiRoundGroup.MINOR, defaultAnkiRoundGroup("The Daughter::Surgery 2"))
    }

    @Test
    fun marksSurgeryTwoAndThreeAsNotReady() {
        assertTrue(isAnkiRoundDeckNotReady("The Daughter::Surgery 2"))
        assertTrue(isAnkiRoundDeckNotReady("The Daughter::27 Surgery 3"))
    }
}
