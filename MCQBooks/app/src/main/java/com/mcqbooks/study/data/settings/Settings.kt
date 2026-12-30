package com.mcqbooks.study.data.settings

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode { SYSTEM, LIGHT, DARK }
enum class ThemePalette { ROSE, OCEAN, FOREST, LAVENDER, AMBER, SLATE, CRIMSON, MINT, MIDNIGHT }

enum class AppFont { VAZIRMATN, ESTEDAD, PHONE }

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
    private val dynamic = MutableStateFlow(preferences.getBoolean(DYNAMIC_COLOR, false))

    val keepScreenOn: StateFlow<Boolean> = keepOn.asStateFlow()
    val haptics: StateFlow<Boolean> = haptic.asStateFlow()
    val themeMode: StateFlow<ThemeMode> = theme.asStateFlow()
    val themePalette: StateFlow<ThemePalette> = palette.asStateFlow()
    val amoled: StateFlow<Boolean> = amoledBlack.asStateFlow()
    val dynamicColor: StateFlow<Boolean> = dynamic.asStateFlow()
    private val questionText = MutableStateFlow(QuestionTextSize.entries.firstOrNull { it.name == preferences.getString(QUESTION_TEXT, null) } ?: QuestionTextSize.COMFORTABLE)
    val questionTextSize: StateFlow<QuestionTextSize> = questionText.asStateFlow()

    private val font = MutableStateFlow(AppFont.entries.firstOrNull { it.name == preferences.getString("app_font", null) } ?: AppFont.VAZIRMATN)
    val appFont: StateFlow<AppFont> = font.asStateFlow()
    fun setAppFont(value: AppFont) {
        preferences.edit().putString("app_font", value.name).apply()
        font.value = value
    }
    fun setKeepScreenOn(value: Boolean) {
        preferences.edit().putBoolean(KEEP_SCREEN_ON, value).apply()
        keepOn.value = value
    }

    private val next = MutableStateFlow(preferences.getBoolean("auto_next", true))
    /** Go to the next question after a right answer. */
    val autoNext: StateFlow<Boolean> = next.asStateFlow()

    fun setAutoNext(value: Boolean) {
        preferences.edit().putBoolean("auto_next", value).apply()
        next.value = value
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
    }
}
