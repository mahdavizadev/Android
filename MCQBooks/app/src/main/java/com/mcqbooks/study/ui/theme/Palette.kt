package com.mcqbooks.study.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.mcqbooks.study.data.settings.ThemePalette

private class Neutrals(
    val bg: Long, val surface: Long, val text: Long, val text2: Long, val lines: Long, val lowest: Long,
    val low: Long, val mid: Long, val high: Long, val highest: Long, val outline: Long,
)

private val RoseLight = Neutrals(0xFFFBF6EF, 0xFFFFFBF7, 0xFF1F1B1C, 0xFF524345, 0xFFD8C2C5, 0xFFFFFFFF,
    0xFFF7F0E7, 0xFFF6F0E7, 0xFFF4EDE3, 0xFFECE3D7, 0xFF857375)
private val RoseDark = Neutrals(0xFF121214, 0xFF121214, 0xFFE6E1E2, 0xFFCDC3C4, 0xFF4A4548, 0xFF0E0E10,
    0xFF1A1A1D, 0xFF1F1F23, 0xFF29292E, 0xFF343439, 0xFF978E90)
private val Light = Neutrals(0xFFF6F7F9, 0xFFFFFFFF, 0xFF171A20, 0xFF5B6270, 0xFFE2E5EA, 0xFFFFFFFF,
    0xFFFFFFFF, 0xFFF1F3F6, 0xFFEEF0F3, 0xFFE8EBEF, 0xFF747B88)
private val Dark = Neutrals(0xFF101216, 0xFF181B21, 0xFFE7E9EE, 0xFFA7AEBB, 0xFF2A2F38, 0xFF0C0E11,
    0xFF181B21, 0xFF1C2027, 0xFF22262E, 0xFF2A2F38, 0xFF8A919E)

/** Light accent, its pale container, text on that container, dark accent. */
private fun accents(p: ThemePalette): LongArray = when (p) {
    ThemePalette.ROSE -> longArrayOf(0xFFC62F4D, 0xFFFFD9DE, 0xFF40000F, 0xFFFF8FA3)
    ThemePalette.OCEAN -> longArrayOf(0xFF0B6E99, 0xFFB8E7F7, 0xFF001F2A, 0xFF6CC8EE)
    ThemePalette.FOREST -> longArrayOf(0xFF1B7A3D, 0xFFC5F0D0, 0xFF042010, 0xFF7BD497)
    ThemePalette.LAVENDER -> longArrayOf(0xFF6B3FA0, 0xFFE8D6FF, 0xFF1E0A3D, 0xFFC9A7F5)
    ThemePalette.AMBER -> longArrayOf(0xFF9A5800, 0xFFFFE0A3, 0xFF2A1600, 0xFFFFB95C)
    ThemePalette.SLATE -> longArrayOf(0xFF3D5A80, 0xFFD6E4F0, 0xFF0D1B2A, 0xFFA3C0E8)
    ThemePalette.CRIMSON -> longArrayOf(0xFF9B1D20, 0xFFFFD5D5, 0xFF2B0002, 0xFFFF9A96)
    ThemePalette.MINT -> longArrayOf(0xFF0F766E, 0xFFCCFBF1, 0xFF042F2E, 0xFF5FD4C8)
    ThemePalette.MIDNIGHT -> longArrayOf(0xFF7C3AED, 0xFFEDE9FE, 0xFF1E1B4B, 0xFFBBA4FF)
}

/** Every Material color role is set here, so no default beige or pink can show through. */
fun appColorScheme(palette: ThemePalette, dark: Boolean): ColorScheme {
    val rose = palette == ThemePalette.ROSE
    val n = if (dark) (if (rose) RoseDark else Dark) else (if (rose) RoseLight else Light)
    val a = accents(palette)
    val accent = Color(a[if (dark) 3 else 0])
    val onAccent = if (dark) Color(n.bg) else Color.White
    val container = if (dark) lerp(Color(n.surface), accent, 0.25f) else Color(a[1])
    val onContainer = if (dark) Color.White else Color(a[2])
    val base = if (dark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = accent, onPrimary = onAccent, primaryContainer = container, onPrimaryContainer = onContainer,
        secondary = accent, onSecondary = onAccent, secondaryContainer = container, onSecondaryContainer = onContainer,
        tertiary = accent, onTertiary = onAccent, tertiaryContainer = container, onTertiaryContainer = onContainer,
        background = Color(n.bg), onBackground = Color(n.text), surface = Color(n.surface), onSurface = Color(n.text),
        surfaceVariant = Color(n.high), onSurfaceVariant = Color(n.text2), surfaceTint = accent,
        surfaceBright = Color(if (dark) n.highest else n.surface), surfaceDim = Color(if (dark) n.bg else n.highest),
        surfaceContainerLowest = Color(n.lowest), surfaceContainerLow = Color(n.low), surfaceContainer = Color(n.mid),
        surfaceContainerHigh = Color(n.high), surfaceContainerHighest = Color(n.highest),
        outline = Color(n.outline), outlineVariant = Color(n.lines), scrim = Color.Black,
        inverseSurface = Color(n.text), inverseOnSurface = Color(n.bg), inversePrimary = Color(a[if (dark) 0 else 3]),
        error = Color(if (dark) 0xFFFFB4AB else 0xFFBA1A1A), onError = Color(if (dark) 0xFF690005 else 0xFFFFFFFF),
        errorContainer = Color(if (dark) 0xFF93000A else 0xFFFFDAD6), onErrorContainer = Color(if (dark) 0xFFFFDAD6 else 0xFF410002),
    )
}

/** Black backgrounds for OLED screens. */
fun ColorScheme.amoled() = copy(
    background = Color.Black, surface = Color.Black, surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF0A0A0A), surfaceContainer = Color(0xFF111113),
    surfaceContainerHigh = Color(0xFF18181B), surfaceContainerHighest = Color(0xFF212125),
)
