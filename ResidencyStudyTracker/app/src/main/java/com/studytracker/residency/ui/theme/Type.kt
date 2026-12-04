package com.studytracker.residency.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

/**
 * Every style uses TextDirection.Content so Persian text is laid out right-to-left
 * and English left-to-right, decided by the content itself.
 */
private fun style(
    size: Int,
    line: Int,
    weight: FontWeight = FontWeight.Normal,
    tabular: Boolean = false,
    spacing: Double = 0.0
) = TextStyle(
    fontSize = size.sp,
    lineHeight = line.sp,
    fontWeight = weight,
    letterSpacing = spacing.sp,
    fontFeatureSettings = if (tabular) "tnum" else null,
    textDirection = TextDirection.Content
)

val AppTypography = Typography(
    displayLarge = style(56, 60, FontWeight.Bold, tabular = true, spacing = -1.0),
    displayMedium = style(44, 48, FontWeight.Bold, tabular = true, spacing = -0.5),
    displaySmall = style(36, 40, FontWeight.Bold, tabular = true),
    headlineLarge = style(32, 38, FontWeight.SemiBold),
    headlineMedium = style(28, 34, FontWeight.SemiBold),
    headlineSmall = style(24, 30, FontWeight.SemiBold),
    titleLarge = style(20, 26, FontWeight.SemiBold),
    titleMedium = style(16, 22, FontWeight.SemiBold),
    titleSmall = style(14, 20, FontWeight.SemiBold),
    bodyLarge = style(16, 24),
    bodyMedium = style(14, 20),
    bodySmall = style(13, 18),
    labelLarge = style(14, 20, FontWeight.Medium),
    labelMedium = style(12, 16, FontWeight.Medium),
    labelSmall = style(11, 16, FontWeight.Medium)
)

/** Extra styles of the design language (colour is applied by the caller). */
object AppText {
    /** Small muted caption, 13sp. */
    val caption: TextStyle = style(13, 18)

    /** Large key figure: bold with tabular numerals. Default 56sp. */
    fun figure(size: TextUnit = 56.sp): TextStyle = TextStyle(
        fontSize = size,
        lineHeight = size * 1.1f,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.5).sp,
        fontFeatureSettings = "tnum",
        textDirection = TextDirection.Content
    )

    /** Medium figure used by [com.studytracker.residency.ui.components.StatChip]. */
    val statValue: TextStyle = style(20, 26, FontWeight.SemiBold, tabular = true)
}
