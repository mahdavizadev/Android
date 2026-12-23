package com.mcqbooks.study.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PageMathTest {
    @Test
    fun a4At200Dpi() {
        assertEquals(Pair(1653, 2339), PageMath.sizeAtDpi(595, 842, 200))
    }

    @Test
    fun hugePagesAreCapped() {
        val (w, h) = PageMath.sizeAtDpi(5000, 5000, 200)
        assertEquals(PageMath.MAX_SIDE, w)
        assertEquals(PageMath.MAX_SIDE, h)
    }

    @Test
    fun widthKeepsTheAspectRatio() {
        assertEquals(Pair(1000, 1415), PageMath.sizeAtWidth(595, 842, 1000))
    }

    @Test
    fun badInputStaysPositive() {
        val (w, h) = PageMath.sizeAtWidth(0, 0, 0)
        assertTrue(w >= 1 && h >= 1)
        val (w2, h2) = PageMath.sizeAtDpi(0, 0, 0)
        assertTrue(w2 >= 1 && h2 >= 1)
    }
}
