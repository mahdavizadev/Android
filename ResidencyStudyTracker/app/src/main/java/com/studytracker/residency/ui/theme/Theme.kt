package com.studytracker.residency.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.studytracker.residency.domain.ThemeMode

val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

private fun AppColors.toColorScheme(): ColorScheme {
    val base = if (isDark) darkColorScheme() else lightColorScheme()
    val onBrand = if (isDark) Color(0xFF062F2B) else Color.White
    return base.copy(
        primary = brand,
        onPrimary = onBrand,
        primaryContainer = highlight,
        onPrimaryContainer = text,
        secondary = muted,
        onSecondary = background,
        secondaryContainer = outline,
        onSecondaryContainer = text,
        tertiary = groupA,
        onTertiary = background,
        background = background,
        onBackground = text,
        surface = surface,
        onSurface = text,
        surfaceVariant = surfaceAlt,
        onSurfaceVariant = muted,
        surfaceTint = Color.Transparent,
        outline = muted.copy(alpha = 0.6f),
        outlineVariant = outline,
        error = bad,
        onError = if (isDark) background else Color.White,
        errorContainer = if (isDark) Color(0xFF3B1F1F) else Color(0xFFFBE4E4),
        onErrorContainer = text,
        surfaceBright = surface,
        surfaceDim = background,
        surfaceContainerLowest = surface,
        surfaceContainerLow = surface,
        surfaceContainer = surface,
        surfaceContainerHigh = surface,
        surfaceContainerHighest = surfaceAlt
    )
}

/**
 * The app theme. Follows the system unless [themeMode] forces light or dark.
 * Dynamic colour is off on purpose.
 */
@Composable
fun ResidencyTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val colors = if (dark) DarkAppColors else LightAppColors
    val scheme = remember(dark) { colors.toColorScheme() }
    CompositionLocalProvider(LocalAppColors provides colors) {
        MaterialTheme(
            colorScheme = scheme,
            typography = AppTypography,
            shapes = AppShapes,
            content = content
        )
    }
}
