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
import com.studytracker.residency.domain.DailyGoalEngine
import com.studytracker.residency.domain.DailyTask
import com.studytracker.residency.domain.PaceEngine
import com.studytracker.residency.ui.settings.DailyGoalPreferencesStore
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
import kotlin.math.roundToInt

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
            updateQuietNotification(app, snapshot, config, log)
        }
    }

    private fun updateQuietNotification(
        context: Context,
        snapshot: TodayPlanSnapshot,
        config: com.studytracker.residency.domain.PlanConfig,
        log: List<com.studytracker.residency.domain.DayLog>
    ) {
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return

        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        ensureQuietChannel(context, manager)

        val goalSettings = DailyGoalPreferencesStore.load(context)
        val ankiProgress = DailyGoalPreferencesStore.loadMappedAnkiProgress(context)
        val contentLines = mutableListOf<String>()
        when (val target = snapshot.target) {
            is DayTarget.Reading -> {
                if (DailyTask.MAIN_BOOK in goalSettings.enabled) {
                    val next = snapshot.books.firstOrNull()?.let {
                        "${it.subject} · pages ${it.fromPage}–${it.toPage}"
                    } ?: snapshot.missingBook?.let { "Page count needed: $it" }
                    contentLines += "Reading: ${target.pages.roundToInt()} pages · ${snapshot.pagesRead} done · ${snapshot.remainingPages} left"
                    if (next != null) contentLines += next
                    if (snapshot.books.size > 1) contentLines += "+ ${snapshot.books.size - 1} more reading assignments"
                }
            }
            is DayTarget.MockDay -> contentLines += "Mock exam ${target.n} · reading target paused"
            is DayTarget.Buffer -> contentLines += "Group ${target.group.name} finished · ${target.daysLeft} buffer days"
            is DayTarget.Overrun -> contentLines += "Group ${target.group.name} · ${target.pagesMissing} pages overdue"
            DayTarget.Outside -> contentLines += "No scheduled reading target today"
        }

        if (DailyTask.ANKI in goalSettings.enabled) {
            val todayDate = config.dateOf(snapshot.dayNumber)
            val loggedPagesBySubject = log.asSequence()
                .filter { it.date == todayDate }
                .flatMap { it.entries.asSequence() }
                .filter { it.pages > 0 }
                .mapNotNull { entry ->
                    PaceEngine.resolveSubject(config, entry.subject)?.name?.let { it to entry.pages }
                }
                .groupBy({ it.first }, { it.second })
                .mapValues { (_, pages) -> pages.sum() }
            val activeBookSubjects = DailyGoalEngine.activeBookSubjects(
                plannedSubjects = snapshot.books.map { it.subject },
                loggedPagesBySubject = loggedPagesBySubject
            )
            if (loggedPagesBySubject.isNotEmpty()) {
                contentLines += "Actually logged: " + loggedPagesBySubject.entries.joinToString(" · ") { "${it.key} ${it.value} pages" }
            }
            val linkedTargets = activeBookSubjects.mapNotNull { bookName ->
                val subject = config.subjects.firstOrNull { it.name.equals(bookName, ignoreCase = true) }
                val mapped = ankiProgress.firstOrNull { it.subject.equals(bookName, ignoreCase = true) }
                val totalPages = subject?.pages ?: 0
                val loggedPages = loggedPagesBySubject[bookName]
                val plannedPages = snapshot.books.firstOrNull { it.subject.equals(bookName, ignoreCase = true) }
                    ?.let { (it.toPage - it.fromPage + 1).coerceAtLeast(0) }
                val relevantPages = loggedPages ?: plannedPages ?: 0
                if (mapped != null && totalPages > 0 && relevantPages > 0) {
                    DailyGoalEngine.linkedAnkiTarget(
                        totalCards = mapped.totalCards,
                        totalPages = totalPages,
                        recommendedPages = relevantPages,
                        alreadyKept = mapped.keptCards,
                        alreadySuspended = mapped.suspendedCards
                    )
                } else null
            }
            if (linkedTargets.isNotEmpty()) {
                val expected = linkedTargets.sumOf { it.expected }
                val low = linkedTargets.sumOf { it.lowerBound }
                val high = linkedTargets.sumOf { it.upperBound }
                contentLines += "Anki for ${if (loggedPagesBySubject.isNotEmpty()) "logged book(s)" else "planned book(s)"}: ~${expected} cards (${low}–${high})"
            }

            val range = PaceEngine.roundDayRange(config)
            if (range != null && snapshot.dayNumber in range) {
                val studiedEarlier = log.asSequence()
                    .filter { config.dayOf(it.date) in range.first until snapshot.dayNumber }
                    .flatMap { it.entries.asSequence() }
                    .filter { it.pages > 0 }
                    .mapNotNull { PaceEngine.resolveSubject(config, it.subject)?.name?.lowercase() }
                    .toSet()
                val eligibleSubjects = goalSettings.compensationSubjects.filter { it.trim().lowercase() in studiedEarlier }
                val remainingDays = (maxOf(snapshot.dayNumber, range.first)..range.last)
                    .count { !PaceEngine.isMock(config, it) }
                val compensation = DailyGoalEngine.compensationTarget(
                    selectedSubjects = eligibleSubjects,
                    currentBooks = activeBookSubjects.toSet(),
                    progress = ankiProgress,
                    remainingDays = remainingDays
                )
                if (compensation.cards > 0 && compensation.subject != null) {
                    contentLines += "Anki compensation: ${compensation.cards} cards · ${compensation.subject}"
                }
            }
            if (contentLines.none { it.startsWith("Anki ") }) {
                contentLines += "Anki: no mapped target for today's tasks"
            }
        }

        val content = contentLines.joinToString("\n").ifBlank { "No active daily tasks configured." }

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
