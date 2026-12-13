package com.studytracker.residency.ui.settings

import android.content.Context
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext

@Composable
internal fun TodayDisplaySection() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("today_display", Context.MODE_PRIVATE) }
    SettingsCard("Show on Today") {
        listOf(
            Triple("timer", "Anki timer button", true),
            Triple("book_cards", "Book cards in goal list", true),
            Triple("extras", "Tomorrow, yesterday and groups", false)
        ).forEach { (key, label, default) ->
            var on by remember { mutableStateOf(prefs.getBoolean(key, default)) }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(label, Modifier.weight(1f))
                Switch(checked = on, onCheckedChange = { on = it; prefs.edit().putBoolean(key, it).apply() })
            }
        }
    }
}
