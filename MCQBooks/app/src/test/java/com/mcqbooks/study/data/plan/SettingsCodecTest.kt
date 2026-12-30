package com.mcqbooks.study.data.plan

import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsCodecTest {
    @Test fun settingsSurviveABackupOnAnotherPhone() {
        val s = PlanSettings(
            listOf(PlanBook(2, 3, setOf(1, 4)), PlanBook(1, on = false)), perDay = 80, finishDay = 20_100,
            reviewPercent = 40, booksAtOnce = 2, parity = PlanParity.ODD, order = PlanOrder.NEW_FIRST,
            restDays = setOf(5), examDay = 20_200,
        )
        val text = encodeSettings(s) { mapOf(1L to "A", 2L to "B")[it] }
        val read = decodeSettings(text, listOf(11, 12, 13)) { mapOf("A" to 11L, "B" to 12L)[it] }
        assertEquals(s.copy(books = listOf(PlanBook(12, 3, setOf(1, 4)), PlanBook(11, on = false), PlanBook(13))), read)
    }

    @Test fun brokenTextGivesDefaults() {
        assertEquals(PlanSettings(listOf(PlanBook(1))), decodeSettings("x", listOf(1)) { null })
    }
}
