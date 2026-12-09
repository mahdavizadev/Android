package com.studytracker.residency.work

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.studytracker.residency.MainActivity
import com.studytracker.residency.R
import com.studytracker.residency.ResidencyApp
import com.studytracker.residency.domain.DayTarget
import com.studytracker.residency.ui.components.formatFigure
import com.studytracker.residency.ui.today.TodayPlanCalculator
import com.studytracker.residency.ui.today.TodayPlanSnapshot
import com.studytracker.residency.widget.TodayPlanWidgetReceiver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.TimeUnit

/**
 * Keeps the widget and quiet status notification as projections of the same Room-backed plan.
 * Repository writes call refresh(); a low-frequency worker also covers date changes and reboot.
 */
object StudyPlanSurfaceUpdater {
    const val CHANNEL_ID = "today_plan_status"
    const val NOTIFICATION_ID = 4201
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun refresh(context: Context) {
        val app = context.applicationContext
        scope.launch { runCatching { refreshNow(app) } }
    }

    suspend fun refreshNow(context: Context) {
        val app = context.applicationContext
        val container = (app as? ResidencyApp)?.container ?: return
        if (!container.hasPlan()) {
            withContext(Dispatchers.Main) {
                TodayPlanWidgetReceiver.clear(app)
                app.getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION_ID)
            }
            return
        }

        val config = withTimeoutOrNull(10_000) { container.repo.config.first() } ?: return
        val log = withTimeoutOrNull(10_000) { container.repo.log.first() } ?: emptyList()
        val snapshot = TodayPlanCalculator.snapshot(config, log, container.today())

        withContext(Dispatchers.Main) {
            TodayPlanWidgetReceiver.render(app, snapshot)
            updateQuietNotification(app, snapshot)
        }
    }

    private fun updateQuietNotification(context: Context, snapshot: TodayPlanSnapshot) {
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return

        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        ensureQuietChannel(context, manager)

        val content = when (val target = snapshot.target) {
            is DayTarget.Reading -> {
                val next = snapshot.books.firstOrNull()?.let {
                    "Next: ${it.subject} · pages ${it.fromPage}–${it.toPage}"
                } ?: snapshot.missingBook?.let { "Page count needed: $it" }
                buildString {
                    append("${formatFigure(snapshot.pagesRead.toDouble(), 0)} / ${formatFigure(target.pages, 0)} pages")
                    append(" · ${snapshot.progressPercent}% · ${snapshot.remainingPages} left")
                    if (next != null) append("\n").append(next)
                    if (snapshot.books.size > 1) append("\n+ ${snapshot.books.size - 1} more reading assignments")
                }
            }
            is DayTarget.MockDay -> "Mock ${target.n} · no reading target today."
            is DayTarget.Buffer -> "Group ${target.group.name} finished · ${target.daysLeft} buffer days."
            is DayTarget.Overrun -> "Group ${target.group.name} · ${target.pagesMissing} pages overdue."
            DayTarget.Outside -> "No scheduled reading target today."
        }

        val open = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pending = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID,
            open,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notification = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Round · Today's plan")
            .setContentText(content.lineSequence().firstOrNull().orEmpty())
            .setStyle(Notification.BigTextStyle().bigText(content))
            .setContentIntent(pending)
            .setCategory(Notification.CATEGORY_STATUS)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setOngoing(true)
            .build()
        runCatching { manager.notify(NOTIFICATION_ID, notification) }
    }

    private fun ensureQuietChannel(context: Context, manager: NotificationManager) {
        if (Build.VERSION.SDK_INT < 26) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.today_widget_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = context.getString(R.string.today_widget_channel_desc)
            setSound(null, null)
            enableVibration(false)
            enableLights(false)
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }
}

object StudyPlanSurfaceScheduler {
    private const val WORK_NAME = "rounds_today_surfaces_refresh"

    fun ensureScheduled(context: Context) {
        val request = PeriodicWorkRequestBuilder<StudyPlanSurfaceRefreshWorker>(15, TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(context.applicationContext)
            .enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
    }
}
