package com.mcqbooks.study.data.plan

import org.junit.Assert.assertEquals
import org.junit.Test

class ExamCalendarRoundsTest {
    private fun day(y: Int, m: Int, d: Int) = jalaliDay(y, m, d)!!
    private fun rounds(list: List<Entry>) = list.filter { it.kind == EntryKind.ROUND }

    @Test fun newRoundsFollowEachOtherWithTheRightLengths() {
        val r = rounds(defaultCalendar())
        assertEquals(listOf(52L, 31L, 27L, 7L), r.map { it.end - it.start + 1 })
        assertEquals(r.dropLast(1).map { it.end + 1 }, r.drop(1).map { it.start })
        assertEquals(day(1405, 10, 12), r.first().start)
    }

    @Test fun savedOldRoundsAreReplacedAndExamsKept() {
        val exam = Entry(EntryKind.EXAM, "x", day(1405, 11, 5), done = true)
        val old = listOf(Entry(EntryKind.ROUND, "دور ۴", day(1406, 1, 9), day(1406, 2, 1)), exam)
        val loaded = decodeCalendar(encodeCalendar(old))
        assertEquals(rounds(defaultCalendar()), rounds(loaded))
        assertEquals(listOf(exam), loaded.filter { it.kind != EntryKind.ROUND })
        assertEquals(loaded, decodeCalendar(encodeCalendar(loaded)))
    }

    @Test fun ownRoundsAreLeftAlone() {
        val own = listOf(Entry(EntryKind.ROUND, "دور من", day(1405, 10, 1), day(1405, 10, 20)))
        assertEquals(own, decodeCalendar(encodeCalendar(own)))
    }
}
