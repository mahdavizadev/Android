package com.mcqbooks.study.data.settings

import android.content.Context
import com.mcqbooks.study.data.session.RoundFourPlusMode
import com.mcqbooks.study.data.session.RoundStudySettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode { SYSTEM, LIGHT, DARK }
enum class ThemePalette { ROSE, OCEAN, FOREST, LAVENDER, AMBER, SLATE, CRIMSON, MINT, MIDNIGHT }

enum class QuestionTextSize { COMPACT, COMFORTABLE, LARGE }

/** The user settings, kept in SharedPreferences and readable as flows. */
class Settings(context: Context) {
    private val preferences = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    private val keepOn = MutableStateFlow(preferences.getBoolean(KEEP_SCREEN_ON, true))
    private val haptic = MutableStateFlow(preferences.getBoolean(HAPTICS, true))
    private val theme = MutableStateFlow(
        ThemeMode.entries.firstOrNull { it.name == preferences.getString(THEME, null) } ?: ThemeMode.SYSTEM,
    )
    private val palette = MutableStateFlow(ThemePalette.entries.firstOrNull { it.name == preferences.getString(PALETTE, null) } ?: ThemePalette.ROSE)
    private val amoledBlack = MutableStateFlow(preferences.getBoolean(AMOLED, false))
    private val dynamic = MutableStateFlow(preferences.getBoolean(DYNAMIC_COLOR, true))

    val keepScreenOn: StateFlow<Boolean> = keepOn.asStateFlow()
    val haptics: StateFlow<Boolean> = haptic.asStateFlow()
    val themeMode: StateFlow<ThemeMode> = theme.asStateFlow()
    val themePalette: StateFlow<ThemePalette> = palette.asStateFlow()
    val amoled: StateFlow<Boolean> = amoledBlack.asStateFlow()
    val dynamicColor: StateFlow<Boolean> = dynamic.asStateFlow()
    private val questionText = MutableStateFlow(QuestionTextSize.entries.firstOrNull { it.name == preferences.getString(QUESTION_TEXT, null) } ?: QuestionTextSize.COMFORTABLE)
    val questionTextSize: StateFlow<QuestionTextSize> = questionText.asStateFlow()
    private val roundStudy = MutableStateFlow(
        RoundStudySettings(
            includeStarredInRoundsTwoAndThree = preferences.getBoolean(ROUND_INCLUDE_STARRED, true),
            roundFourPlusMode = RoundFourPlusMode.entries.firstOrNull { it.name == preferences.getString(ROUND_MODE, null) } ?: RoundFourPlusMode.STARRED_FIRST,
            roundFourPlusLimitPercent = preferences.getInt(ROUND_LIMIT, 50).coerceIn(1, 100),
        ),
    )
    val roundStudySettings: StateFlow<RoundStudySettings> = roundStudy.asStateFlow()

    fun setKeepScreenOn(value: Boolean) {
        preferences.edit().putBoolean(KEEP_SCREEN_ON, value).apply()
        keepOn.value = value
    }

    fun setHaptics(value: Boolean) {
        preferences.edit().putBoolean(HAPTICS, value).apply()
        haptic.value = value
    }

    fun setThemeMode(value: ThemeMode) {
        preferences.edit().putString(THEME, value.name).apply()
        theme.value = value
    }

    fun setThemePalette(value: ThemePalette) { preferences.edit().putString(PALETTE, value.name).apply(); palette.value = value }

    fun setAmoled(v: Boolean) {
        preferences.edit().putBoolean(AMOLED, v).apply()
        amoledBlack.value = v
    }

    fun setDynamicColor(v: Boolean) {
        preferences.edit().putBoolean(DYNAMIC_COLOR, v).apply()
        dynamic.value = v
    }

    fun setIncludeStarredInRoundsTwoAndThree(value: Boolean) {
        preferences.edit().putBoolean(ROUND_INCLUDE_STARRED, value).apply()
        roundStudy.value = roundStudy.value.copy(includeStarredInRoundsTwoAndThree = value)
    }

    fun setRoundFourPlusMode(value: RoundFourPlusMode) {
        preferences.edit().putString(ROUND_MODE, value.name).apply()
        roundStudy.value = roundStudy.value.copy(roundFourPlusMode = value)
    }

    fun setRoundFourPlusLimitPercent(value: Int) {
        val safe = value.coerceIn(1, 100)
        preferences.edit().putInt(ROUND_LIMIT, safe).apply()
        roundStudy.value = roundStudy.value.copy(roundFourPlusLimitPercent = safe)
    }

    fun setQuestionTextSize(value: QuestionTextSize) {
        preferences.edit().putString(QUESTION_TEXT, value.name).apply()
        questionText.value = value
    }

    private companion object {
        const val KEEP_SCREEN_ON = "keep_screen_on"
        const val HAPTICS = "haptics"
        const val THEME = "theme"
        const val AMOLED = "amoled"
        const val PALETTE = "theme_palette"
        const val DYNAMIC_COLOR = "dynamic_color"
        const val QUESTION_TEXT = "question_text_size"
        const val ROUND_INCLUDE_STARRED = "round_include_starred_2_3"
        const val ROUND_MODE = "round_four_plus_mode"
        const val ROUND_LIMIT = "round_four_plus_limit_percent"
    }
}
