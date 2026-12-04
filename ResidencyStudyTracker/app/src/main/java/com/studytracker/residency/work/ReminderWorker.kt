package com.studytracker.residency.work

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.studytracker.residency.MainActivity
import com.studytracker.residency.R
import com.studytracker.residency.ResidencyApp
import com.studytracker.residency.domain.DayTarget
import com.studytracker.residency.domain.PaceEngine
import com.studytracker.residency.domain.PlanConfig
import com.studytracker.residency.ui.components.formatFigure
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate
import java.time.ZonedDateTime

class ReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val container = (applicationContext.applicationContext as ResidencyApp).container
        var reminderTime: java.time.LocalTime? = null
        try {
            val config = withTimeoutOrNull(10_000) { container.repo.config.first() }
            val log = withTimeoutOrNull(10_000) { container.repo.log.first() } ?: emptyList()
            reminderTime = config?.settings?.reminder
            if (config != null && reminderTime != null) {
                notifyToday(config, log, container.today())
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            // A failed notification must never stop the daily chain.
        }
        reminderTime?.let { ReminderScheduler.schedule(applicationContext, it, ZonedDateTime.now().plusMinutes(1)) }
        return Result.success()
    }

    private fun notifyToday(c: PlanConfig, log: List<com.studytracker.residency.domain.DayLog>, today: LocalDate) {
        val ctx = applicationContext
        if (Build.VERSION.SDK_INT >= 33 &&
            ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val manager = ctx.getSystemService(NotificationManager::class.java) ?: return
        ReminderScheduler.ensureChannel(ctx)

        val n = c.dayOf(today)
        val range = PaceEngine.roundDayRange(c)
        val target = if (range != null && n in range) PaceEngine.dayTarget(c, log, n) else DayTarget.Outside
        val text = when (target) {
            is DayTarget.Reading -> ctx.getString(
                R.string.notif_reading,
                target.group.name,
                formatFigure(target.pages, 0),
                formatFigure(target.perBlock, 1),
                c.settings.blockMinutes,
                target.pagesLeft
            )
            is DayTarget.MockDay -> ctx.getString(R.string.notif_mock, target.n)
            is DayTarget.Buffer -> ctx.getString(R.string.notif_buffer, target.group.name, target.daysLeft)
            is DayTarget.Overrun -> ctx.getString(R.string.notif_overrun, target.group.name, target.pagesMissing)
            DayTarget.Outside -> ctx.getString(R.string.notif_generic)
        }

        val open = Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val pending = PendingIntent.getActivity(
            ctx, 0, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notification = Notification.Builder(ctx, ReminderScheduler.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(ctx.getString(R.string.notif_title))
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setContentIntent(pending)
            .setAutoCancel(true)
            .build()
        try {
            manager.notify(NOTIFICATION_ID, notification)
        } catch (e: SecurityException) {
            // Permission revoked between the check and the call.
        }
    }

    private companion object {
        const val NOTIFICATION_ID = 4101
    }
}
