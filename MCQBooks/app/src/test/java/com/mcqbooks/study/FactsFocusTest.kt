package com.mcqbooks.study

import com.mcqbooks.study.ui.facts.bookPageLimit
import org.junit.Assert.assertEquals
import org.junit.Test

class FactsFocusTest {
    @Test fun sharesAddUpAndFollowExamWeight() {
        val s = com.mcqbooks.study.ui.facts.bookShares((1..27).associateWith { 300 })
        assertEquals(69.0, s.values.sum(), 0.001)
        org.junit.Assert.assertTrue(s.getValue(10) > s.getValue(17))
    }
    @Test fun limitFollowsBookSize() {
        assertEquals(1, bookPageLimit(0))
        assertEquals(3, bookPageLimit(300))
        assertEquals(70, bookPageLimit(8200))
    }
}
