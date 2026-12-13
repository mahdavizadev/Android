package com.studytracker.residency.ui.settings

import com.studytracker.residency.ui.components.Collapsible

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import com.studytracker.residency.domain.PlanConfig
import com.studytracker.residency.ui.theme.AppDimens
import com.studytracker.residency.ui.theme.AppText
import com.studytracker.residency.ui.theme.LocalAppColors
import java.time.LocalTime

private val DEFAULT_REMINDER: LocalTime = LocalTime.of(20, 0)

private fun hasNotificationPermission(context: Context): Boolean =
    Build.VERSION.SDK_INT < 33 ||
        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

@Composable
internal fun ReminderSection(c: PlanConfig, vm: SettingsViewModel) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    val reminder = c.settings.reminder
    var granted by remember { mutableStateOf(hasNotificationPermission(context)) }
    var pending by remember { mutableStateOf<LocalTime?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        granted = ok
        val t = pending
        pending = null
        if (t != null) {
            vm.setReminder(t)
            if (!ok) {
                vm.postMessage("Notifications are off. The reminder is saved, but nothing is shown until you allow them.")
            }
        }
    }

    fun enable() {
        val t = reminder ?: DEFAULT_REMINDER
        if (!granted && Build.VERSION.SDK_INT >= 33) {
            pending = t
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            vm.setReminder(t)
        }
    }

    SettingsCard("Reminder") {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = AppDimens.MinTouch)
                .toggleable(
                    value = reminder != null,
                    onValueChange = { on -> if (on) enable() else vm.setReminder(null) },
                    role = Role.Switch
                ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Daily reminder", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Switch(checked = reminder != null, onCheckedChange = null)
        }
        if (reminder != null) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(AppDimens.Space)) {
                IntField("Hour (0-23)", reminder.hour, vm::postMessage, Modifier.weight(1f)) { h ->
                    if (h in 0..23) vm.setReminder(LocalTime.of(h, reminder.minute))
                    else vm.postMessage("The hour must be between 0 and 23")
                }
                IntField("Minute (0-59)", reminder.minute, vm::postMessage, Modifier.weight(1f)) { m ->
                    if (m in 0..59) vm.setReminder(LocalTime.of(reminder.hour, m))
                    else vm.postMessage("The minute must be between 0 and 59")
                }
            }
            Text(
                "A notification with today's target is shown at $reminder every day.",
                style = AppText.caption, color = colors.muted
            )
            if (!granted) {
                Text(
                    "Notifications are not allowed for this app, so the reminder cannot be shown.",
                    style = MaterialTheme.typography.bodyMedium, color = colors.bad
                )
                Row(horizontalArrangement = Arrangement.spacedBy(AppDimens.Space)) {
                    if (Build.VERSION.SDK_INT >= 33) {
                        OutlinedButton(
                            onClick = { permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                            modifier = Modifier.heightIn(min = AppDimens.MinTouch)
                        ) { Text("Allow") }
                    }
                    OutlinedButton(
                        onClick = {
                            val i = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            context.startActivity(i)
                        },
                        modifier = Modifier.heightIn(min = AppDimens.MinTouch)
                    ) { Text("Notification settings") }
                }
            }
        }
    }
}

@Composable
internal fun BackupSection(vm: SettingsViewModel, suggestedFileName: String) {
    val colors = LocalAppColors.current
    var confirmReset by remember { mutableStateOf(false) }
    var confirmImport by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) vm.exportBackup(uri)
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importBackup(uri)
    }

    SettingsCard("Backup") {
        Text(
            "A backup is a JSON file with the plan, settings and your whole log. Nothing leaves the device unless you save it somewhere. Rounds also keeps the seven most recent daily snapshots in private app storage.",
            style = AppText.caption, color = colors.muted
        )
        OutlinedButton(
            onClick = { exportLauncher.launch(suggestedFileName) },
            modifier = Modifier.fillMaxWidth().heightIn(min = AppDimens.MinTouch)
        ) { Text("Export backup") }
        OutlinedButton(
            onClick = { confirmImport = true },
            modifier = Modifier.fillMaxWidth().heightIn(min = AppDimens.MinTouch)
        ) { Text("Import backup") }
        Collapsible("advanced reset") {
            OutlinedButton(
                onClick = { confirmReset = true },
                modifier = Modifier.fillMaxWidth().heightIn(min = AppDimens.MinTouch)
            ) { Text("Reset to default plan", color = colors.bad) }
        }
    }

    if (confirmImport) {
        AlertDialog(
            onDismissRequest = { confirmImport = false },
            title = { Text("Import a backup?") },
            text = { Text("Importing replaces the current plan, settings and log with the content of the file.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmImport = false
                        importLauncher.launch(arrayOf("*/*"))
                    },
                    modifier = Modifier.heightIn(min = AppDimens.MinTouch)
                ) { Text("Choose file") }
            },
            dismissButton = {
                TextButton(onClick = { confirmImport = false }, modifier = Modifier.heightIn(min = AppDimens.MinTouch)) {
                    Text("Cancel")
                }
            }
        )
    }
    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("Reset to the default plan?") },
            text = { Text("The plan and the whole log are replaced by the built-in default. This cannot be undone. Export a backup first if unsure.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmReset = false
                        vm.resetToDefault()
                    },
                    modifier = Modifier.heightIn(min = AppDimens.MinTouch)
                ) { Text("Reset", color = colors.bad) }
            },
            dismissButton = {
                TextButton(onClick = { confirmReset = false }, modifier = Modifier.heightIn(min = AppDimens.MinTouch)) {
                    Text("Cancel")
                }
            }
        )
    }
}
