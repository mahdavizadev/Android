package com.mcqbooks.study.engine

import kotlin.math.max
import kotlin.math.roundToInt

/** Pure pixel-size maths for rendering PDF pages (a PDF page is measured in 1/72 inch). */
object PageMath {
    const val MAX_SIDE = 6000

    fun sizeAtDpi(widthPts: Int, heightPts: Int, dpi: Int): Pair<Int, Int> {
        val scale = dpi.coerceAtLeast(1) / 72.0
        var w = widthPts.coerceAtLeast(1) * scale
        var h = heightPts.coerceAtLeast(1) * scale
        val biggest = max(w, h)
        if (biggest > MAX_SIDE) {
            val f = MAX_SIDE / biggest
            w *= f
            h *= f
        }
        return Pair(max(1, w.roundToInt()), max(1, h.roundToInt()))
    }

    fun sizeAtWidth(widthPts: Int, heightPts: Int, widthPx: Int): Pair<Int, Int> {
        val w = widthPx.coerceIn(1, MAX_SIDE)
        val h = (w.toDouble() * heightPts.coerceAtLeast(1) / widthPts.coerceAtLeast(1)).roundToInt()
        return Pair(w, h.coerceIn(1, MAX_SIDE * 2))
    }
}
