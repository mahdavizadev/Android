package com.mcqbooks.study.ui.facts

import org.junit.Assert.*
import org.junit.Test

class FactsTextDirectionTest {
    private fun iso(v: String) = "\u2066$v\u2069"
    private fun check(source: String, expected: String) = assertEquals(expected, readerBidiText(source, true))

    @Test fun englishPhrasesStayWhole() {
        check("در fine inspiratory crackle است", "در ${iso("fine inspiratory crackle")} است")
        check("خشن (coarse) در", "خشن (${iso("coarse")}) در")
        check("تشخیص DVT (deep vein thrombosis) است", "تشخیص ${iso("DVT (deep vein thrombosis)")} است")
        check("دوز 5 mg/kg بین 2-3 روز", "دوز ${iso("5 mg/kg")} بین ${iso("2-3")} روز")
        check("1) Pneumonia شایع", "${iso("1")}) ${iso("Pneumonia")} شایع")
        check("سطح Na+ و EF <40% است", "سطح ${iso("Na+")} و ${iso("EF <40%")} است")
    }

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

    @Test fun printArrowsReverseOnlyInPersianParagraphs() {
        assertEquals("COPD: ائوزینوفیل ≥100 ← افزودن ICS", pdfDisplayText("COPD: ائوزینوفیل ≥100 → افزودن ICS"))
        assertEquals("COPD: ائوزینوفیل ≥100 ⇐ افزودن ICS", pdfDisplayText("COPD: ائوزینوفیل ≥100 ⇒ افزودن ICS"))
        assertEquals("A → B ⇒ C", pdfDisplayText("A → B ⇒ C"))
        assertEquals("200-300، <100", pdfDisplayText("شدت ARDS: خفیف 200-300، شدید <100").substringAfter(": ").replace("خفیف ", "").replace("شدید ", ""))
    }

    @Test fun digitsAndPunctuationDoNotTriggerRightToLeft() {
        assertFalse(containsPersianArabic("A-a gradient: 12.5 mmHg"))
    }
}
