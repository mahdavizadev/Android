package com.studytracker.residency.ui.anki

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.studytracker.residency.pace.AnkiPaceReader
import com.studytracker.residency.pace.AnswerSignals
import com.studytracker.residency.pace.AnswerSignals
import com.studytracker.residency.pace.PaceOverlayService
import com.studytracker.residency.pace.PaceSettings
import com.studytracker.residency.ui.components.AppCard
import com.studytracker.residency.ui.components.SectionHeader
import com.studytracker.residency.ui.components.AppTopBar
import com.studytracker.residency.ui.theme.LocalAppColors

/** Dedicated settings screen for the floating Anki pace monitor. */
@Composable
fun PaceMonitorSettingsScreen(onBack: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        AppTopBar(title = "Timer settings", onOpenSettings = null, onBack = onBack)
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) { item { PaceMonitorCard() } }
    }
}

/** Timer configuration only; starting and stopping the timer is done from Today. */
@Composable
private fun PaceMonitorCard() {
    val context = LocalContext.current
    val prefs = remember { PaceSettings.prefs(context) }
    val running by PaceOverlayService.running.collectAsState()
    var target by remember { mutableStateOf(prefs.getInt(PaceSettings.KEY_TARGET, 100).toString()) }
    var minutes by remember { mutableStateOf(prefs.getInt(PaceSettings.KEY_MINUTES, 15).toString()) }
    var batchMode by remember { mutableStateOf(PaceSettings.batchMode(context)) }
    var gentle by remember { mutableStateOf(PaceSettings.gentle(context)) }
    var scale by remember { mutableFloatStateOf(PaceSettings.scale(context)) }
    val readStatus by AnkiPaceReader.status.collectAsState()
    val instant by AnswerSignals.connected.collectAsState()
    val instantSeen by AnswerSignals.seen.collectAsState()
    val instant by AnswerSignals.connected.collectAsState()
    val instantSeen by AnswerSignals.seen.collectAsState()

    val t = target.toIntOrNull()?.coerceIn(1, 2000)
    val m = minutes.toIntOrNull()?.coerceIn(1, 240)
    val budget = if (t != null && m != null) m * 60.0 / t else null
    val muted = LocalAppColors.current.muted

    AppCard(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionHeader("Floating pace monitor")
        Text(
            "A small timer that floats over AnkiDroid. It counts a new card as finished when you press " +
                "Easy, or when it has left today's learning queue.",
            style = MaterialTheme.typography.bodySmall, color = muted
        )
        Text("Timer style", style = MaterialTheme.typography.titleSmall)
        Row(verticalAlignment = Alignment.CenterVertically) {
            RadioButton(selected = !batchMode, onClick = {
                batchMode = false
                prefs.edit().putBoolean(PaceSettings.KEY_BATCH_MODE, false).apply()
            }, enabled = !running)
            Text("Per card")
            RadioButton(selected = batchMode, onClick = {
                batchMode = true
                prefs.edit().putBoolean(PaceSettings.KEY_BATCH_MODE, true).apply()
            }, enabled = !running)
            Text("Batch")
        }
        Text(
            if (batchMode) "Batch mode shows a countdown for the whole interval and cards remaining."
            else "Per-card mode shows a separate pace countdown for each card.",
            style = MaterialTheme.typography.bodySmall, color = muted
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedTextField(
                value = target, onValueChange = { target = it.filter(Char::isDigit).take(4) },
                label = { Text("New cards") }, singleLine = true, enabled = !running,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = minutes, onValueChange = { minutes = it.filter(Char::isDigit).take(3) },
                label = { Text(if (batchMode) "Every (minutes)" else "per minutes") }, singleLine = true, enabled = !running,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f)
            )
        }
        Text(
            if (budget != null) "That is %.1f seconds per card.".format(java.util.Locale.ROOT, budget)
            else "Enter both numbers.",
            style = MaterialTheme.typography.bodySmall, color = muted
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Gentle buzz when stuck", Modifier.weight(1f))
            Switch(checked = gentle, onCheckedChange = {
                gentle = it
                prefs.edit().putBoolean(PaceSettings.KEY_GENTLE, it).apply()
            })
        }
        Text(
            if (gentle) "One short buzz, at most once per card, only when a card runs long."
            else "Quiet: colours only, no vibration.",
            style = MaterialTheme.typography.bodySmall, color = muted
        )
        Text("Size", style = MaterialTheme.typography.bodyMedium)
        Slider(
            value = scale, valueRange = 0.6f..2.2f,
            onValueChange = { scale = it },
            onValueChangeFinished = { prefs.edit().putFloat(PaceSettings.KEY_SCALE, scale).apply() }
        )
        Text(
            "You can also pinch the floating timer to resize it, drag it to move it, tap to collapse it, " +
                "and long-press to pause.",
            style = MaterialTheme.typography.bodySmall, color = muted
        )
        if (running && readStatus.isNotBlank()) Text("Timer is running · $readStatus", style = MaterialTheme.typography.bodySmall, color = muted)
        if (instant) {
            Text("Instant answer detection is on ($instantSeen answers seen instantly so far).", style = MaterialTheme.typography.bodySmall, color = muted)
        } else {
            Text(
                "Optional: enable instant answer detection. It is limited to answer-button taps inside AnkiDroid and does not read card text.",
                style = MaterialTheme.typography.bodySmall, color = muted
            )
            OutlinedButton(
                onClick = { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Open Accessibility settings") }
        }
        if (instant) {
            Text("Instant answer detection is on ($instantSeen answers seen instantly so far).", style = MaterialTheme.typography.bodySmall, color = muted)
        } else {
            Text(
                "Optional: enable instant answer detection. It is limited to answer-button taps inside AnkiDroid and does not read card text.",
                style = MaterialTheme.typography.bodySmall, color = muted
            )
            OutlinedButton(
                onClick = { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Open Accessibility settings") }
        }
        Button(
            onClick = {
                if (t != null && m != null) {
                    prefs.edit().putInt(PaceSettings.KEY_TARGET, t)
                        .putInt(PaceSettings.KEY_MINUTES, m)
                        .putBoolean(PaceSettings.KEY_BATCH_MODE, batchMode)
                        .putBoolean(PaceSettings.KEY_GENTLE, gentle)
                        .putFloat(PaceSettings.KEY_SCALE, scale)
                        .apply()
                }
            },
            enabled = !running && t != null && m != null,
            modifier = Modifier.fillMaxWidth()
        ) { Text("Save timer settings") }
    }
}
