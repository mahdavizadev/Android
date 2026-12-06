package com.studytracker.residency.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.studytracker.residency.domain.GroupId
import com.studytracker.residency.domain.ThemePalette

@Immutable
data class AppColors(
    val isDark: Boolean,
    val brand: Color,
    val background: Color,
    val surface: Color,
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
    fun groupTint(id: GroupId): Color = group(id).copy(alpha = if (isDark) 0.22f else 0.14f)
}

private data class PalettePair(val light: AppColors, val dark: AppColors)

private val rounds = PalettePair(
    AppColors(false, Color(0xFF087F78), Color(0xFFF6F8F8), Color.White, Color(0xFFEAF1F1), Color(0xFF172B36), Color(0xFF5D6E77), Color(0xFFDCE6E7), Color(0xFF2878C8), Color(0xFFD18A28), Color(0xFF8962BD), Color(0xFF1F7962), Color(0xFFAE4949), Color(0xFFDDF4F0)),
    AppColors(true, Color(0xFF63D6C6), Color(0xFF0D1720), Color(0xFF14232D), Color(0xFF1C303B), Color(0xFFE8F0F2), Color(0xFF9BAEB5), Color(0xFF2C414B), Color(0xFF79B5F1), Color(0xFFF0B45C), Color(0xFFC0A0EF), Color(0xFF65CFA8), Color(0xFFEF8585), Color(0xFF183C3A))
)
// Warm ivory, soft graphite and muted terracotta inspired by Claude's visual identity.
private val claude = PalettePair(
    AppColors(false, Color(0xFFB65D42), Color(0xFFF7F3ED), Color(0xFFFFFCF7), Color(0xFFEDE5DA), Color(0xFF302B27), Color(0xFF72685F), Color(0xFFE3D8CC), Color(0xFF648A82), Color(0xFFC28A52), Color(0xFF9A7AA8), Color(0xFF4B7261), Color(0xFFAB4949), Color(0xFFF3E2D8)),
    AppColors(true, Color(0xFFE39A7D), Color(0xFF211F1D), Color(0xFF2B2825), Color(0xFF39332E), Color(0xFFF2EDE6), Color(0xFFB7A99D), Color(0xFF4A4039), Color(0xFF8FB6A9), Color(0xFFD6A36D), Color(0xFFC1A0CE), Color(0xFF82B89A), Color(0xFFE28B83), Color(0xFF49352D))
)
private val ocean = PalettePair(
    AppColors(false, Color(0xFF286DAB), Color(0xFFF2F6FA), Color.White, Color(0xFFE4EDF5), Color(0xFF192C40), Color(0xFF5B6E81), Color(0xFFD6E2ED), Color(0xFF2878C8), Color(0xFFD18A28), Color(0xFF8962BD), Color(0xFF23866D), Color(0xFFC65353), Color(0xFFDCEBFA)),
    AppColors(true, Color(0xFF83BDF0), Color(0xFF101B29), Color(0xFF172638), Color(0xFF21364B), Color(0xFFEAF2FA), Color(0xFF9DB2C7), Color(0xFF30465C), Color(0xFF83BDF0), Color(0xFFF0B45C), Color(0xFFC0A0EF), Color(0xFF65CFA8), Color(0xFFEF8585), Color(0xFF1D3853))
)
private val lavender = PalettePair(
    AppColors(false, Color(0xFF7662A8), Color(0xFFF6F4FA), Color.White, Color(0xFFECE8F4), Color(0xFF29263A), Color(0xFF6D697C), Color(0xFFDED9E9), Color(0xFF537FB7), Color(0xFFC18A49), Color(0xFF8A6CB8), Color(0xFF4C7362), Color(0xFFAD4A4A), Color(0xFFEAE3F5)),
    AppColors(true, Color(0xFFB9A5E8), Color(0xFF191724), Color(0xFF242133), Color(0xFF302C43), Color(0xFFF0EDF8), Color(0xFFAAA4BD), Color(0xFF403A55), Color(0xFF83B4E8), Color(0xFFE2B875), Color(0xFFB9A5E8), Color(0xFF82B89A), Color(0xFFE28B83), Color(0xFF39314F))
)

fun appColors(palette: ThemePalette, dark: Boolean): AppColors {
    val pair = when (palette) {
        ThemePalette.ROUNDS -> rounds
        ThemePalette.CLAUDE -> claude
        ThemePalette.OCEAN -> ocean
        ThemePalette.LAVENDER -> lavender
    }
    return if (dark) pair.dark else pair.light
}

val LightAppColors = rounds.light
val DarkAppColors = rounds.dark
val LocalAppColors = staticCompositionLocalOf { LightAppColors }

@Composable
@ReadOnlyComposable
fun groupColor(group: GroupId): Color = LocalAppColors.current.group(group)

@Composable
@ReadOnlyComposable
fun groupTintColor(group: GroupId): Color = LocalAppColors.current.groupTint(group)
