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
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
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

internal val LightStatus = StatusColors(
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

internal val DarkStatus = StatusColors(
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
    dynamicColor: Boolean = false,
    palette: ThemePalette = ThemePalette.ROSE,
    font: AppFont = AppFont.VAZIRMATN,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    // Wallpaper colors, when chosen, are used completely. Otherwise the picked theme.
    val colors = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        else -> appColorScheme(palette, darkTheme)
    }
    val scheme = if (darkTheme && amoled) colors.amoled() else colors
    CompositionLocalProvider(LocalStatusColors provides (if (darkTheme) DarkStatus else LightStatus)) {
        MaterialTheme(
            colorScheme = scheme,
            shapes = McqShapes,
            typography = typography(appFontFamily(font)),
            content = content,
        )
    }
}
