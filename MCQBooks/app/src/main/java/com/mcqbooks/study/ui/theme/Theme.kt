package com.mcqbooks.study.ui.theme

import com.mcqbooks.study.data.settings.AppFont
import com.mcqbooks.study.R
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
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

/** One variable font file gives all four weights. */
@OptIn(ExperimentalTextApi::class)
private fun variableFont(res: Int) = FontFamily(
    listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold).map {
        Font(res, it, variationSettings = FontVariation.Settings(FontVariation.weight(it.weight)))
    },
)

private val Vazirmatn = variableFont(R.font.vazirmatn)
private val Estedad = variableFont(R.font.estedad)

fun appFontFamily(font: AppFont): FontFamily = when (font) {
    AppFont.VAZIRMATN -> Vazirmatn
    AppFont.ESTEDAD -> Estedad
    AppFont.PHONE -> FontFamily.Default
}

/** Small sizes for marks and tight bars. The family comes from the current text style. */
object McqType {
    val small = TextStyle(fontSize = 11.sp, lineHeight = 14.sp)
    val mark = TextStyle(fontSize = 9.sp, lineHeight = 12.sp)
}

/** The one type scale of the app. */
private fun typography(family: FontFamily): Typography {
    fun TextStyle.at(size: Int, line: Int, weight: FontWeight = FontWeight.Normal) =
        copy(fontFamily = family, fontSize = size.sp, lineHeight = line.sp, fontWeight = weight, letterSpacing = 0.sp)
    fun TextStyle.plain() = copy(fontFamily = family, letterSpacing = 0.sp)
    val b = Typography()
    val title = b.titleLarge.at(24, 34, FontWeight.Bold)
    val card = b.titleMedium.at(16, 26, FontWeight.SemiBold)
    val body = b.bodyLarge.at(15, 26)
    val label = b.labelLarge.at(13, 20, FontWeight.Medium)
    return b.copy(
        displayLarge = b.displayLarge.plain(), displayMedium = b.displayMedium.plain(), displaySmall = b.displaySmall.plain(),
        headlineLarge = title, headlineMedium = title, headlineSmall = b.headlineSmall.at(18, 28, FontWeight.SemiBold),
        titleLarge = title, titleMedium = card, titleSmall = body.copy(fontWeight = FontWeight.SemiBold),
        bodyLarge = body, bodyMedium = body, bodySmall = b.bodySmall.at(13, 20),
        labelLarge = label, labelMedium = label, labelSmall = label,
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
    font: AppFont = AppFont.VAZIRMATN,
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
        ThemePalette.OCEAN -> Triple(Color(0xFF0B6E99), Color(0xFFB8E7F7), Color(0xFF001F2A))
        ThemePalette.FOREST -> Triple(Color(0xFF1B7A3D), Color(0xFFC5F0D0), Color(0xFF042010))
        ThemePalette.LAVENDER -> Triple(Color(0xFF6B3FA0), Color(0xFFE8D6FF), Color(0xFF1E0A3D))
        ThemePalette.AMBER -> Triple(Color(0xFFB86A00), Color(0xFFFFE0A3), Color(0xFF2A1600))
        ThemePalette.SLATE -> Triple(Color(0xFF3D5A80), Color(0xFFD6E4F0), Color(0xFF0D1B2A))
        ThemePalette.CRIMSON -> Triple(Color(0xFF9B1D20), Color(0xFFFFD5D5), Color(0xFF2B0002))
        ThemePalette.MINT -> Triple(Color(0xFF0F766E), Color(0xFFCCFBF1), Color(0xFF042F2E))
        ThemePalette.MIDNIGHT -> Triple(Color(0xFF7C3AED), Color(0xFFEDE9FE), Color(0xFF1E1B4B))
    }
    val paletteScheme = base.copy(
        primary = accent.first,
        onPrimary = Color.White,
        background = if (darkTheme) base.background else when (palette) {
            ThemePalette.ROSE -> Color(0xFFFBF6EF)
            ThemePalette.OCEAN -> Color(0xFFE8F4FA)
            ThemePalette.FOREST -> Color(0xFFEAF6EC)
            ThemePalette.LAVENDER -> Color(0xFFF3ECFB)
            ThemePalette.AMBER -> Color(0xFFFFF4DF)
            ThemePalette.SLATE -> Color(0xFFE8EEF4)
            ThemePalette.CRIMSON -> Color(0xFFFAEEED)
            ThemePalette.MINT -> Color(0xFFE6F7F4)
            ThemePalette.MIDNIGHT -> Color(0xFFEEE9FE)
        },
        surface = if (darkTheme) base.surface else when (palette) {
            ThemePalette.ROSE -> Color(0xFFFFFBF7)
            ThemePalette.OCEAN -> Color(0xFFF5FBFE)
            ThemePalette.FOREST -> Color(0xFFF5FBF6)
            ThemePalette.LAVENDER -> Color(0xFFFBF8FF)
            ThemePalette.AMBER -> Color(0xFFFFFBF0)
            ThemePalette.SLATE -> Color(0xFFF4F7FA)
            ThemePalette.CRIMSON -> Color(0xFFFFF8F7)
            ThemePalette.MINT -> Color(0xFFF2FCFA)
            ThemePalette.MIDNIGHT -> Color(0xFFF7F5FF)
        },
        surfaceContainerHigh = if (darkTheme) base.surfaceContainerHigh else when (palette) {
            ThemePalette.ROSE -> Color(0xFFECE3D7)
            ThemePalette.OCEAN -> Color(0xFFCDE4F0)
            ThemePalette.FOREST -> Color(0xFFCDE8D4)
            ThemePalette.LAVENDER -> Color(0xFFDFD2F5)
            ThemePalette.AMBER -> Color(0xFFF0DCB0)
            ThemePalette.SLATE -> Color(0xFFCDD8E6)
            ThemePalette.CRIMSON -> Color(0xFFF0D0CE)
            ThemePalette.MINT -> Color(0xFFBFE8E0)
            ThemePalette.MIDNIGHT -> Color(0xFFD6CCF7)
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
            typography = typography(appFontFamily(font)),
            content = content,
        )
    }
}
