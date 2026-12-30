package com.mcqbooks.study.data.exam

import org.junit.Assert.*
import org.junit.Test

class ExamTimerTest {
    @Test fun countsRealTime() {
        assertEquals(600, secondsLeftAfter(600, 999))
        assertEquals(599, secondsLeftAfter(600, 1000))
        assertEquals(300, secondsLeftAfter(600, 300_000)) // phone locked for five minutes
        assertEquals(0, secondsLeftAfter(600, 3_600_000))
        assertNull(secondsLeftAfter(null, 5000))
    }
}
