package com.studytracker.residency.work

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.studytracker.residency.R
import java.time.Duration
import java.time.LocalTime
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

object ReminderScheduler {
    const val CHANNEL_ID = "daily_reminder"
    const val WORK_NAME = "daily_reminder"

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.notif_channel_name),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply { description = context.getString(R.string.notif_channel_desc) }
        manager.createNotificationChannel(channel)
    }

    /**
     * Enqueues one work request for the next occurrence of [time] that is after [from].
     * The worker enqueues the following day itself, so the time stays exact.
     */
    fun schedule(context: Context, time: LocalTime, from: ZonedDateTime = ZonedDateTime.now()) {
        ensureChannel(context)
        var next = from.toLocalDate().atTime(time).atZone(from.zone)
        if (!next.isAfter(from)) next = next.plusDays(1)
        val delay = Duration.between(ZonedDateTime.now(from.zone), next).toMillis().coerceAtLeast(0L)
        val request = OneTimeWorkRequestBuilder<ReminderWorker>()
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .addTag(WORK_NAME)
            .build()
        WorkManager.getInstance(context.applicationContext)
            .enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.REPLACE, request)
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context.applicationContext).cancelUniqueWork(WORK_NAME)
    }
}
