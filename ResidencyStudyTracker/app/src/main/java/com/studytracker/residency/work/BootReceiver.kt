package com.studytracker.residency.work

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.studytracker.residency.ResidencyApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_BOOT_COMPLETED) return
        val pending = goAsync()
        val app = context.applicationContext
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                val container = (app as ResidencyApp).container
                val time = withTimeoutOrNull(10_000) { container.repo.config.first() }?.settings?.reminder
                if (time != null) ReminderScheduler.schedule(app, time)
            } catch (e: Exception) {
                // Nothing to do: the reminder is rescheduled the next time the app opens its settings.
            } finally {
                pending.finish()
            }
        }
    }
}
