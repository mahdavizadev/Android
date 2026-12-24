package com.mcqbooks.study.ui.facts

import org.junit.Assert.*
import org.junit.Test

class FactsTextDirectionTest {
    @Test fun englishOnlyTextStaysLeftToRight() {
        assertFalse(containsPersianArabic("Hypoxemia A-a gradient"))
    }

    @Test fun persianAfterAnEnglishWordSelectsRightToLeft() {
        assertTrue(containsPersianArabic("hypoxemia: قدم اول برای افتراق"))
    }

    @Test fun arabicScriptAnywhereSelectsRightToLeft() {
        assertTrue(containsPersianArabic("Step one — محاسبه گرادیان A-a"))
        assertTrue(containsPersianArabic("English then العربية"))
    }

    @Test fun digitsAndPunctuationDoNotTriggerRightToLeft() {
        assertFalse(containsPersianArabic("A-a gradient: 12.5 mmHg"))
    }
}
