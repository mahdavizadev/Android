package com.mcqbooks.study

import com.mcqbooks.study.ui.facts.bookPageLimit
import org.junit.Assert.assertEquals
import org.junit.Test

class FactsFocusTest {
    @Test fun limitFollowsBookSize() {
        assertEquals(1, bookPageLimit(0))
        assertEquals(3, bookPageLimit(300))
        assertEquals(70, bookPageLimit(8200))
    }
}
