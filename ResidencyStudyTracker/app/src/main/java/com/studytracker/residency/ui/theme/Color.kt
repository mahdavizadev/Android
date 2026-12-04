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
    background = Color(0xFFF6F6F3),
    surface = Color(0xFFFFFFFF),
    surfaceAlt = Color(0xFFEEEEE8),
    text = Color(0xFF1C1C1A),
    muted = Color(0xFF6B6B66),
    outline = Color(0xFFE2E2DC),
    groupA = Color(0xFF2A6FDB),
    groupB = Color(0xFFD98A0B),
    groupC = Color(0xFF8A4FD0),
    ok = Color(0xFF2E7D32),
    bad = Color(0xFFC62828),
    highlight = Color(0xFFFFF6D6)
)

val DarkAppColors = AppColors(
    isDark = true,
    background = Color(0xFF141413),
    surface = Color(0xFF201F1D),
    surfaceAlt = Color(0xFF2A2927),
    text = Color(0xFFECECE6),
    muted = Color(0xFF9A9A92),
    outline = Color(0xFF34332F),
    groupA = Color(0xFF6EA2F5),
    groupB = Color(0xFFF0B04A),
    groupC = Color(0xFFB890F0),
    ok = Color(0xFF6FCF74),
    bad = Color(0xFFEF6B6B),
    highlight = Color(0xFF3A3418)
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
