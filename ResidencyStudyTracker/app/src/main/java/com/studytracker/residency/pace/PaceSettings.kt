package com.studytracker.residency.pace

import android.content.Context
import android.content.SharedPreferences
import com.studytracker.residency.domain.PaceConfig

/** Settings of the floating pace monitor. Stored in plain SharedPreferences, like the Anki tab. */
object PaceSettings {
    const val PREFS = "anki_pace_preferences"
    const val KEY_TARGET = "target_cards"
    const val KEY_MINUTES = "block_minutes"
    const val KEY_BATCH_MODE = "batch_mode"
    const val KEY_GENTLE = "gentle_nudges"
    const val KEY_SCALE = "overlay_scale"
    const val KEY_X = "overlay_x"
    const val KEY_Y = "overlay_y"
    const val KEY_COLLAPSED = "overlay_collapsed"

    fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun config(context: Context): PaceConfig {
        val p = prefs(context)
        return PaceConfig(
            targetCards = p.getInt(KEY_TARGET, 100).coerceIn(1, 2000),
            blockMinutes = p.getInt(KEY_MINUTES, 15).coerceIn(1, 240)
        )
    }

    fun batchMode(context: Context): Boolean = prefs(context).getBoolean(KEY_BATCH_MODE, false)

    fun gentle(context: Context): Boolean = prefs(context).getBoolean(KEY_GENTLE, true)
    fun scale(context: Context): Float = prefs(context).getFloat(KEY_SCALE, 1f).coerceIn(0.6f, 2.2f)
}
