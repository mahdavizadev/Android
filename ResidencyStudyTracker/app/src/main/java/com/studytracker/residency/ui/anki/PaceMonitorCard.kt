package com.studytracker.residency.ui.anki

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import com.studytracker.residency.pace.PaceOverlayService
import com.studytracker.residency.pace.PaceSettings
import com.studytracker.residency.ui.components.AppCard
import com.studytracker.residency.ui.components.SectionHeader
import com.studytracker.residency.ui.theme.LocalAppColors

/** Settings and Start/Stop for the floating Anki pace monitor. Shown on the Anki tab. */
@Composable
fun PaceMonitorCard() {
    val context = LocalContext.current
    val prefs = remember { PaceSettings.prefs(context) }
    val running by PaceOverlayService.running.collectAsState()
    var target by remember { mutableStateOf(prefs.getInt(PaceSettings.KEY_TARGET, 100).toString()) }
    var minutes by remember { mutableStateOf(prefs.getInt(PaceSettings.KEY_MINUTES, 15).toString()) }
    var gentle by remember { mutableStateOf(PaceSettings.gentle(context)) }
    var scale by remember { mutableFloatStateOf(PaceSettings.scale(context)) }
    val readStatus by AnkiPaceReader.status.collectAsState()
    val readMs by AnkiPaceReader.readMs.collectAsState()
    val instant by AnswerSignals.connected.collectAsState()
    val instantSeen by AnswerSignals.seen.collectAsState()
    var message by remember { mutableStateOf<String?>(null) }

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
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedTextField(
                value = target, onValueChange = { target = it.filter(Char::isDigit).take(4) },
                label = { Text("New cards") }, singleLine = true, enabled = !running,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = minutes, onValueChange = { minutes = it.filter(Char::isDigit).take(3) },
                label = { Text("per minutes") }, singleLine = true, enabled = !running,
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
        if (running && readStatus.isNotBlank()) {
            val ms = if (readMs > 0) " · last read $readMs ms" else ""
            Text(readStatus + ms, style = MaterialTheme.typography.bodySmall, color = muted)
        }
        if (instant) {
            Text(
                "Instant answer detection is on ($instantSeen answers seen instantly so far).",
                style = MaterialTheme.typography.bodySmall, color = muted
            )
        } else {
            Text(
                "For an instant timer reset, turn on \"Rounds: instant Anki answers\" in Accessibility settings. " +
                    "It only sees taps on AnkiDroid's Again/Hard/Good/Easy buttons, never your cards. " +
                    "If Android greys it out, open Rounds in App info, tap the three dots, and choose \"Allow restricted settings\".",
                style = MaterialTheme.typography.bodySmall, color = muted
            )
            OutlinedButton(
                onClick = { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Open Accessibility settings") }
        }
        message?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = LocalAppColors.current.bad) }
        Button(
            onClick = {
                message = null
                if (running) {
                    PaceOverlayService.stop(context)
                } else if (t == null || m == null) {
                    message = "Enter the number of cards and the minutes."
                } else if (!AnkiPaceReader.hasPermission(context)) {
                    message = "Connect AnkiDroid first (button above)."
                } else if (AnkiPaceReader.selectedDeckCount(context) == 0) {
                    message = "Choose your decks first (Choose decks, above)."
                } else if (!Settings.canDrawOverlays(context)) {
                    message = "Allow \"Display over other apps\" for Rounds, then come back and press Start again."
                    context.startActivity(
                        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                    )
                } else {
                    prefs.edit().putInt(PaceSettings.KEY_TARGET, t).putInt(PaceSettings.KEY_MINUTES, m).apply()
                    PaceOverlayService.start(context)
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text(if (running) "Stop pace monitor" else "Start pace monitor") }
        if (running) {
            OutlinedButton(
                onClick = { PaceOverlayService.stop(context) }, modifier = Modifier.fillMaxWidth()
            ) { Text("Close floating timer") }
        }
    }
}
