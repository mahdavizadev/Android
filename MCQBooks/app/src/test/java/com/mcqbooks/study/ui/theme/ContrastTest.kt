package com.mcqbooks.study.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.mcqbooks.study.data.settings.ThemePalette
import org.junit.Assert.assertTrue
import org.junit.Test

class ContrastTest {
    private fun ratio(a: Color, b: Color): Float {
        val x = a.luminance()
        val y = b.luminance()
        return (maxOf(x, y) + 0.05f) / (minOf(x, y) + 0.05f)
    }

    @Test fun textIsReadableInEveryTheme() {
        for (palette in ThemePalette.entries) for (dark in listOf(false, true)) for (black in listOf(false, true)) {
            val c = appColorScheme(palette, dark).let { if (dark && black) it.amoled() else it }
            val s = if (dark) DarkStatus else LightStatus
            val pages = listOf(c.background, c.surface, c.surfaceContainerHigh)
            val pairs = pages.flatMap { listOf(c.onSurface to it, c.onSurfaceVariant to it, c.primary to it) } + listOf(
                c.onPrimary to c.primary, c.onPrimaryContainer to c.primaryContainer,
                c.onSecondaryContainer to c.secondaryContainer, c.onError to c.error,
                c.onErrorContainer to c.errorContainer, c.inverseOnSurface to c.inverseSurface,
                c.onSurface to c.surfaceContainerHighest, s.onSuccess to s.success,
                s.onSuccessContainer to s.successContainer, s.onDangerContainer to s.dangerContainer,
                c.onSurface to s.successContainer, c.onSurface to s.dangerContainer,
            )
            pairs.forEachIndexed { i, (text, back) ->
                assertTrue("$palette dark=$dark black=$black pair $i: ${ratio(text, back)}", ratio(text, back) >= 4.5f)
            }
        }
    }
}
