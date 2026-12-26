package com.mcqbooks.study.engine

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import com.mcqbooks.study.McqApp
import com.mcqbooks.study.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Keeps the process alive (foreground, type dataSync) while the engine runs a job, and
 * shows progress with a Cancel action. The work itself runs in [ExtractionEngine]; this
 * service only watches its state. Without the notification permission the service still
 * works, the notification is just not shown.
 */
class EngineService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var watcher: Job? = null
    private var lastNotify = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val engine = (application as McqApp).engine
        ensureChannel()
        enterForeground(buildNotification(engine.state.value))
        if (intent?.action == ACTION_CANCEL) engine.cancel()

        watcher?.cancel()
        watcher = scope.launch {
            engine.state.collect { state ->
                if (state is EngineState.Running) {
                    val now = SystemClock.elapsedRealtime()
                    if (now - lastNotify >= 400L) {
                        lastNotify = now
                        notificationManager().notify(NOTIFICATION_ID, buildNotification(state))
                    }
                } else {
                    stopForeground(Service.STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
            }
        }
        return Service.START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun enterForeground(notification: Notification) {
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun notificationManager(): NotificationManager =
        getSystemService(NotificationManager::class.java)

    private fun ensureChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.engine_channel_name),
            NotificationManager.IMPORTANCE_LOW,
        )
        channel.description = getString(R.string.engine_channel_desc)
        notificationManager().createNotificationChannel(channel)
    }

    private fun buildNotification(state: EngineState): Notification {
        val running = state as? EngineState.Running
        val title = running?.bookName?.takeIf { it.isNotBlank() } ?: getString(R.string.engine_notif_title_idle)
        val determinate = running != null && running.pageCount > 0
        val text = if (running != null && determinate) {
            getString(R.string.engine_notif_progress, running.page, running.pageCount, running.questions)
        } else {
            getString(R.string.engine_notif_preparing)
        }

        val cancelIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, EngineService::class.java).setAction(ACTION_CANCEL),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val cancelAction = Notification.Action.Builder(
            Icon.createWithResource(this, R.drawable.ic_engine_cancel),
            getString(R.string.engine_notif_cancel),
            cancelIntent,
        ).build()

        val builder = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_engine_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_PROGRESS)
            .addAction(cancelAction)

        if (running != null && determinate) {
            builder.setProgress(running.pageCount, running.page.coerceIn(0, running.pageCount), false)
        } else {
            builder.setProgress(0, 0, true)
        }

        packageManager.getLaunchIntentForPackage(packageName)?.let { launch ->
            builder.setContentIntent(
                PendingIntent.getActivity(this, 0, launch, PendingIntent.FLAG_IMMUTABLE),
            )
        }
        if (Build.VERSION.SDK_INT >= 31) {
            builder.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
        }
        return builder.build()
    }

    companion object {
        private const val CHANNEL_ID = "engine_progress"
        private const val NOTIFICATION_ID = 4101
        private const val ACTION_CANCEL = "com.mcqbooks.study.engine.CANCEL"

        fun startIntent(context: Context): Intent = Intent(context, EngineService::class.java)
    }
}
