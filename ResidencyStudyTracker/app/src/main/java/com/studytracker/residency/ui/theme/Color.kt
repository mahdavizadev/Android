package com.studytracker.residency.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.studytracker.residency.domain.GroupId

/** All app colours. Read with `LocalAppColors.current`. Dynamic color is deliberately off. */
@Immutable
data class AppColors(
    val isDark: Boolean,
    val brand: Color,
    val background: Color,
    val surface: Color,
    /** Slightly darker/lighter than [surface]: tracks, chips, selected indicator. */
    val surfaceAlt: Color,
    val text: Color,
    val muted: Color,
    val outline: Color,
    val groupA: Color,
    val groupB: Color,
    val groupC: Color,
    val ok: Color,
    val bad: Color,
    val highlight: Color
) {
    fun group(id: GroupId): Color = when (id) {
        GroupId.A -> groupA
        GroupId.B -> groupB
        GroupId.C -> groupC
    }

    /** Soft background tint of a group accent (badges, banners). */
    fun groupTint(id: GroupId): Color = group(id).copy(alpha = if (isDark) 0.22f else 0.14f)
}

val LightAppColors = AppColors(
    isDark = false,
    brand = Color(0xFF087F78),
    background = Color(0xFFF6F8F8),
    surface = Color(0xFFFFFFFF),
    surfaceAlt = Color(0xFFEAF1F1),
    text = Color(0xFF172B36),
    muted = Color(0xFF647680),
    outline = Color(0xFFDCE6E7),
    groupA = Color(0xFF2878C8),
    groupB = Color(0xFFD18A28),
    groupC = Color(0xFF8962BD),
    ok = Color(0xFF23866D),
    bad = Color(0xFFC65353),
    highlight = Color(0xFFDDF4F0)
)

val DarkAppColors = AppColors(
    isDark = true,
    brand = Color(0xFF63D6C6),
    background = Color(0xFF0D1720),
    surface = Color(0xFF14232D),
    surfaceAlt = Color(0xFF1C303B),
    text = Color(0xFFE8F0F2),
    muted = Color(0xFF9BAEB5),
    outline = Color(0xFF2C414B),
    groupA = Color(0xFF79B5F1),
    groupB = Color(0xFFF0B45C),
    groupC = Color(0xFFC0A0EF),
    ok = Color(0xFF65CFA8),
    bad = Color(0xFFEF8585),
    highlight = Color(0xFF183C3A)
)

val LocalAppColors = staticCompositionLocalOf { LightAppColors }

/** The accent colour of a group in the current theme. */
@Composable
@ReadOnlyComposable
fun groupColor(group: GroupId): Color = LocalAppColors.current.group(group)

/** The soft tint of a group accent in the current theme. */
@Composable
@ReadOnlyComposable
fun groupTintColor(group: GroupId): Color = LocalAppColors.current.groupTint(group)
