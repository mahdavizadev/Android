package com.mcqbooks.study.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mcqbooks.study.data.settings.ThemeMode
import com.mcqbooks.study.data.settings.ThemePalette

/** Spacing and corner sizes shared by every screen. */
object Dimens {
    val xs: Dp = 4.dp
    val sm: Dp = 8.dp
    val md: Dp = 16.dp
    val lg: Dp = 24.dp
    val xl: Dp = 32.dp
    val corner: Dp = 28.dp
    val cornerSm: Dp = 16.dp
}

/** Colours for success, warning and danger. Always pair them with an icon and text. */
@Immutable
data class StatusColors(
    val success: Color,
    val onSuccess: Color,
    val successContainer: Color,
    val onSuccessContainer: Color,
    val warning: Color,
    val onWarning: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val danger: Color,
    val onDanger: Color,
    val dangerContainer: Color,
    val onDangerContainer: Color,
)

private val LightStatus = StatusColors(
    success = Color(0xFF1E7B4A),
    onSuccess = Color(0xFFFFFFFF),
    successContainer = Color(0xFFCDEFD9),
    onSuccessContainer = Color(0xFF00391E),
    warning = Color(0xFF8A5A00),
    onWarning = Color(0xFFFFFFFF),
    warningContainer = Color(0xFFFFDEA8),
    onWarningContainer = Color(0xFF2B1A00),
    danger = Color(0xFFBA1A1A),
    onDanger = Color(0xFFFFFFFF),
    dangerContainer = Color(0xFFFFDAD6),
    onDangerContainer = Color(0xFF410002),
)

private val DarkStatus = StatusColors(
    success = Color(0xFF7DD9A0),
    onSuccess = Color(0xFF00391E),
    successContainer = Color(0xFF135233),
    onSuccessContainer = Color(0xFFA6F2C0),
    warning = Color(0xFFFFB950),
    onWarning = Color(0xFF462A00),
    warningContainer = Color(0xFF664000),
    onWarningContainer = Color(0xFFFFDEA8),
    danger = Color(0xFFFFB4AB),
    onDanger = Color(0xFF690005),
    dangerContainer = Color(0xFF93000A),
    onDangerContainer = Color(0xFFFFDAD6),
)

private val LocalStatusColors = staticCompositionLocalOf { LightStatus }

val MaterialTheme.status: StatusColors
    @Composable get() = LocalStatusColors.current

// Warm paper in light mode, one rose accent (around #E0405F).
private val LightColors = lightColorScheme(
    primary = Color(0xFFC62F4D),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFD9DE),
    onPrimaryContainer = Color(0xFF40000F),
    secondary = Color(0xFF75565B),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFFFD9DE),
    onSecondaryContainer = Color(0xFF2C1519),
    background = Color(0xFFFBF6EF),
    onBackground = Color(0xFF1F1B1C),
    surface = Color(0xFFFBF6EF),
    onSurface = Color(0xFF1F1B1C),
    surfaceVariant = Color(0xFFF1E4E0),
    onSurfaceVariant = Color(0xFF524345),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF7F0E7),
    surfaceContainer = Color(0xFFF2EADF),
    surfaceContainerHigh = Color(0xFFECE3D7),
    surfaceContainerHighest = Color(0xFFE6DCCF),
    outline = Color(0xFF857375),
    outlineVariant = Color(0xFFD8C2C5),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFF2677F),
    onPrimary = Color(0xFF3F0010),
    primaryContainer = Color(0xFF6B1226),
    onPrimaryContainer = Color(0xFFFFD9DE),
    secondary = Color(0xFFE5BDC2),
    onSecondary = Color(0xFF43292D),
    secondaryContainer = Color(0xFF5C3F43),
    onSecondaryContainer = Color(0xFFFFD9DE),
    background = Color(0xFF121214),
    onBackground = Color(0xFFE6E1E2),
    surface = Color(0xFF121214),
    onSurface = Color(0xFFE6E1E2),
    surfaceVariant = Color(0xFF4A4548),
    onSurfaceVariant = Color(0xFFCDC3C4),
    surfaceContainerLowest = Color(0xFF0E0E10),
    surfaceContainerLow = Color(0xFF1A1A1D),
    surfaceContainer = Color(0xFF1F1F23),
    surfaceContainerHigh = Color(0xFF29292E),
    surfaceContainerHighest = Color(0xFF343439),
    outline = Color(0xFF978E90),
    outlineVariant = Color(0xFF4A4548),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
)

private val McqTypography = Typography().let { base ->
    base.copy(
        displayLarge = base.displayLarge.copy(fontFamily = FontFamily.SansSerif),
        displayMedium = base.displayMedium.copy(fontFamily = FontFamily.SansSerif),
        displaySmall = base.displaySmall.copy(fontFamily = FontFamily.SansSerif),
        headlineLarge = base.headlineLarge.copy(fontFamily = FontFamily.SansSerif),
        headlineMedium = base.headlineMedium.copy(fontFamily = FontFamily.SansSerif),
        headlineSmall = base.headlineSmall.copy(fontFamily = FontFamily.SansSerif),
        titleLarge = base.titleLarge.copy(fontFamily = FontFamily.SansSerif),
        titleMedium = base.titleMedium.copy(fontFamily = FontFamily.SansSerif),
        titleSmall = base.titleSmall.copy(fontFamily = FontFamily.SansSerif),
        bodyLarge = base.bodyLarge.copy(fontFamily = FontFamily.SansSerif),
        bodyMedium = base.bodyMedium.copy(fontFamily = FontFamily.SansSerif),
        bodySmall = base.bodySmall.copy(fontFamily = FontFamily.SansSerif),
        labelLarge = base.labelLarge.copy(fontFamily = FontFamily.SansSerif),
        labelMedium = base.labelMedium.copy(fontFamily = FontFamily.SansSerif),
        labelSmall = base.labelSmall.copy(fontFamily = FontFamily.SansSerif),
    )
}

private val McqShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(Dimens.cornerSm),
    large = RoundedCornerShape(Dimens.corner),
    extraLarge = RoundedCornerShape(Dimens.corner),
)

/** Whether the app should be dark. Only the app chrome changes: book images are never inverted. */
@Composable
fun ThemeMode.isDark(): Boolean = when (this) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

@Composable
fun McqTheme(
    darkTheme: Boolean,
    amoled: Boolean = false,
    dynamicColor: Boolean = true,
    palette: ThemePalette = ThemePalette.ROSE,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val base: ColorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)

        darkTheme -> DarkColors
        else -> LightColors
    }
    val accent = when (palette) {
        ThemePalette.ROSE -> Triple(Color(0xFFC62F4D), Color(0xFFFFD9DE), Color(0xFF40000F))
        ThemePalette.OCEAN -> Triple(Color(0xFF176B87), Color(0xFFC8EAF5), Color(0xFF001F2A))
        ThemePalette.FOREST -> Triple(Color(0xFF39734B), Color(0xFFD2EBD7), Color(0xFF092713))
        ThemePalette.LAVENDER -> Triple(Color(0xFF7056A8), Color(0xFFE9DDFF), Color(0xFF251047))
        ThemePalette.AMBER -> Triple(Color(0xFF986000), Color(0xFFFFE2B3), Color(0xFF2D1900))
    }
    val paletteScheme = base.copy(
        primary = accent.first,
        onPrimary = Color.White,
        background = if (darkTheme) base.background else when (palette) {
            ThemePalette.ROSE -> Color(0xFFFBF6EF)
            ThemePalette.OCEAN -> Color(0xFFF0F7FA)
            ThemePalette.FOREST -> Color(0xFFF2F7F0)
            ThemePalette.LAVENDER -> Color(0xFFF6F2FB)
            ThemePalette.AMBER -> Color(0xFFFAF5E9)
        },
        surface = if (darkTheme) base.surface else when (palette) {
            ThemePalette.ROSE -> Color(0xFFFBF6EF)
            ThemePalette.OCEAN -> Color(0xFFF7FBFD)
            ThemePalette.FOREST -> Color(0xFFF8FBF6)
            ThemePalette.LAVENDER -> Color(0xFFFBF9FE)
            ThemePalette.AMBER -> Color(0xFFFFFBF2)
        },
        surfaceContainerHigh = if (darkTheme) base.surfaceContainerHigh else when (palette) {
            ThemePalette.ROSE -> Color(0xFFECE3D7)
            ThemePalette.OCEAN -> Color(0xFFE0EDF2)
            ThemePalette.FOREST -> Color(0xFFE2EDE0)
            ThemePalette.LAVENDER -> Color(0xFFEAE3F3)
            ThemePalette.AMBER -> Color(0xFFF0E6D1)
        },
        primaryContainer = if (darkTheme) accent.first.copy(alpha = 0.34f) else accent.second,
        onPrimaryContainer = if (darkTheme) Color.White else accent.third,
        secondary = accent.first,
        secondaryContainer = if (darkTheme) accent.first.copy(alpha = 0.25f) else accent.second,
        onSecondaryContainer = if (darkTheme) Color.White else accent.third,
    )
    val scheme = if (darkTheme && amoled) {
        paletteScheme.copy(
            background = Color.Black,
            surface = Color.Black,
            surfaceContainerLowest = Color.Black,
            surfaceContainerLow = Color(0xFF0A0A0A),
            surfaceContainer = Color(0xFF111113),
            surfaceContainerHigh = Color(0xFF18181B),
            surfaceContainerHighest = Color(0xFF212125),
        )
    } else {
        paletteScheme
    }
    CompositionLocalProvider(LocalStatusColors provides (if (darkTheme) DarkStatus else LightStatus)) {
        MaterialTheme(
            colorScheme = scheme,
            shapes = McqShapes,
            typography = McqTypography,
            content = content,
        )
    }
}
