package com.studytracker.residency.ui.anki

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
        assertEquals(AnkiRoundGroup.MAJOR, defaultAnkiRoundGroup("The Daughter::13 Radiology"))
        assertEquals(AnkiRoundGroup.MAJOR, defaultAnkiRoundGroup("The Daughter::14 Pharmacology"))
        assertEquals(AnkiRoundGroup.MINOR, defaultAnkiRoundGroup("The Daughter::26 Surgery 2"))
        assertEquals(AnkiRoundGroup.MINOR, defaultAnkiRoundGroup("The Daughter::01 Pulmonogy"))
    }

    @Test
    fun marksSurgeryTwoAndThreeAsNotReady() {
        assertTrue(isAnkiRoundDeckNotReady("The Daughter::Surgery 2"))
        assertTrue(isAnkiRoundDeckNotReady("The Daughter::27 Surgery 3"))
        assertFalse(isAnkiRoundDeckNotReady("The Daughter::25 Surgery 1"))
        assertFalse(isAnkiRoundDeckNotReady("The Daughter::Surgery 20"))
    }

    @Test
    fun buriedAndPreviewQueuesFallBackToCardType() {
        val result = countAnkiRoundCards(
            deckIds = setOf(1L),
            rows = listOf(
                AnkiRoundCardRow(1L, -2, 2),
                AnkiRoundCardRow(1L, -3, 0),
                AnkiRoundCardRow(1L, 4, 1)
            )
        ).getValue(1L)

        assertEquals(3, result.total)
        assertEquals(0, result.suspended)
        assertEquals(1, result.review)
        assertEquals(1, result.newCards)
        assertEquals(1, result.learning)
    }

    @Test
    fun emptyDeckHasZeroTotalAndSuspendedPercent() {
        val result = countAnkiRoundCards(setOf(7L), emptyList()).getValue(7L)

        assertEquals(0, result.total)
        assertEquals(0.0, result.suspendedPercent, 0.0)
    }

    @Test
    fun unknownQueueWithNullTypeCountsOnlyInTotal() {
        val result = countAnkiRoundCards(
            setOf(8L),
            listOf(AnkiRoundCardRow(8L, 99, null))
        ).getValue(8L)

        assertEquals(1, result.total)
        assertEquals(0, result.suspended)
        assertEquals(0, result.newCards)
        assertEquals(0, result.learning)
        assertEquals(0, result.review)
    }

    @Test
    fun roundGroupsEncodeAndDecodeAndIgnoreMalformedEntries() {
        val groups = mapOf(
            11L to AnkiRoundGroup.MAJOR,
            22L to AnkiRoundGroup.MINOR
        )

        assertEquals(groups, decodeAnkiRoundGroups(encodeAnkiRoundGroups(groups)))
        assertEquals(
            mapOf(11L to AnkiRoundGroup.MAJOR),
            decodeAnkiRoundGroups(setOf("11\tMAJOR", "bad", "x\tMINOR", "22\tUNKNOWN"))
        )
    }


    @Test
    fun dueSearchIsTrustedOnlyWhenNoSuspendedOrNewCardIsDue() {
        val good = listOf(
            AnkiRoundCardRow(1L, 2, 2, dueToday = true),
            AnkiRoundCardRow(1L, -1, 2, dueToday = false),
            AnkiRoundCardRow(1L, 0, 0, dueToday = false)
        )
        assertTrue(isAnkiDueSearchTrustworthy(good))
        assertFalse(isAnkiDueSearchTrustworthy(good + AnkiRoundCardRow(1L, -1, 2, dueToday = true)))
        assertFalse(isAnkiDueSearchTrustworthy(good + AnkiRoundCardRow(1L, 0, 0, dueToday = true)))
    }
}
