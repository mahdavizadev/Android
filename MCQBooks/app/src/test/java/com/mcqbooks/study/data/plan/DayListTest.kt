package com.mcqbooks.study.data.plan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DayListTest {
    @Test fun savedListReadsBack() {
        val list = DayList(5, listOf(PlanItem(1, "a", PlanKind.MISTAKE, 3), PlanItem(2, "b", PlanKind.NEW)), 10, setOf(7L))
        assertEquals(list, decodeDay(encodeDay(list)))
        assertNull(decodeDay("broken"))
        assertNull(decodeDay(null))
    }

    @Test fun namesAreInNumberOrder() {
        assertEquals(listOf("2 b", "10 a"), listOf("10 a", "2 b").sortedWith(bookNameOrder))
    }
}
