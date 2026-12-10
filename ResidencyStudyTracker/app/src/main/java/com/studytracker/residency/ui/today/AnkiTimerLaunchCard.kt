package com.studytracker.residency.ui.today

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.studytracker.residency.pace.AnkiPaceReader
import com.studytracker.residency.pace.PaceOverlayService
import com.studytracker.residency.pace.PaceSettings
import com.studytracker.residency.ui.components.AppCard
import com.studytracker.residency.ui.components.SectionHeader
import com.studytracker.residency.ui.theme.LocalAppColors

/** The timer is started and stopped from Today; configuration lives on the Anki tab. */
@Composable
fun AnkiTimerLaunchCard() {
    val context = LocalContext.current
    val running by PaceOverlayService.running.collectAsState()
    var message by remember { mutableStateOf<String?>(null) }

    fun startWhenReady() {
        message = when {
            AnkiPaceReader.selectedDeckCount(context) == 0 ->
                "Choose your Anki decks in the Anki tab before starting the timer."
            !Settings.canDrawOverlays(context) -> {
                context.startActivity(
                    Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                )
                "Allow Display over other apps, then return to Today and tap Start."
            }
            else -> {
                PaceOverlayService.start(context)
                null
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startWhenReady()
        else message = "AnkiDroid database permission was not granted."
    }

    AppCard(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionHeader("Anki timer")
        Text(
            "Start the floating timer with your saved settings: ${PaceSettings.config(context).targetCards} cards every ${PaceSettings.config(context).blockMinutes} minutes.",
            style = MaterialTheme.typography.bodySmall,
            color = LocalAppColors.current.muted
        )
        Button(
            onClick = {
                message = null
                if (running) {
                    PaceOverlayService.stop(context)
                } else if (AnkiPaceReader.hasPermission(context)) {
                    startWhenReady()
                } else {
                    permissionLauncher.launch(AnkiPaceReader.ANKI_PERMISSION)
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text(if (running) "Stop Anki timer" else "Start Anki timer") }
        message?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = LocalAppColors.current.muted)
        }
    }
}
