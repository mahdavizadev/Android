package com.studytracker.residency.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.studytracker.residency.MainActivity
import com.studytracker.residency.R
import com.studytracker.residency.ui.components.formatFigure
import com.studytracker.residency.ui.today.TodayPlanSnapshot

class TodayPlanWidgetReceiver : AppWidgetProvider() {
    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        com.studytracker.residency.work.StudyPlanSurfaceUpdater.refresh(context)
    }

    companion object {
        fun render(context: Context, snapshot: TodayPlanSnapshot) {
            val manager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, TodayPlanWidgetReceiver::class.java)
            val ids = manager.getAppWidgetIds(component)
            if (ids.isEmpty()) return

            val views = RemoteViews(context.packageName, R.layout.widget_today_plan)
            val target = snapshot.target
            val title: String
            val summary: String
            val ranges: String
            when (target) {
                is com.studytracker.residency.domain.DayTarget.Reading -> {
                    title = "TODAY · GROUP ${target.group.name}"
                    summary = "${formatFigure(snapshot.pagesRead.toDouble(), 0)} / ${formatFigure(target.pages, 0)} pages  ·  ${snapshot.remainingPages} left  ·  ${snapshot.progressPercent}%"
                    ranges = when {
                        snapshot.books.isNotEmpty() -> snapshot.books.take(5).joinToString("\n") {
                            "${it.subject}  ·  ${it.fromPage}–${it.toPage}"
                        }
                        snapshot.missingBook != null -> "Page count needed: ${snapshot.missingBook}"
                        else -> "Today's reading target is complete."
                    }
                }
                is com.studytracker.residency.domain.DayTarget.MockDay -> {
                    title = "TODAY · MOCK EXAM"
                    summary = "Mock ${target.n} · no reading target"
                    ranges = "Review half sheet, then exam and analysis."
                }
                is com.studytracker.residency.domain.DayTarget.Buffer -> {
                    title = "TODAY · BUFFER"
                    summary = "Group ${target.group.name} finished · ${target.daysLeft} days available"
                    ranges = "Use this time for rapid review."
                }
                is com.studytracker.residency.domain.DayTarget.Overrun -> {
                    title = "TODAY · GROUP ${target.group.name}"
                    summary = "${target.pagesMissing} pages overdue"
                    ranges = "Continue with the unfinished books shown in Round."
                }
                com.studytracker.residency.domain.DayTarget.Outside -> {
                    title = "TODAY · ROUND"
                    summary = "No scheduled reading target"
                    ranges = "Open Round to review your schedule."
                }
            }

            views.setTextViewText(R.id.widget_title, title)
            views.setTextViewText(R.id.widget_summary, summary)
            views.setTextViewText(R.id.widget_ranges, ranges)
            val progress = (target as? com.studytracker.residency.domain.DayTarget.Reading)
                ?.let { snapshot.progressPercent } ?: 0
            views.setProgressBar(R.id.widget_progress, 100, progress, false)

            val open = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pending = PendingIntent.getActivity(
                context,
                4202,
                open,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            views.setOnClickPendingIntent(R.id.widget_root, pending)
            ids.forEach { manager.updateAppWidget(it, views) }
        }

        fun clear(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, TodayPlanWidgetReceiver::class.java)
            manager.getAppWidgetIds(component).forEach { id ->
                val views = RemoteViews(context.packageName, R.layout.widget_today_plan)
                views.setTextViewText(R.id.widget_title, "ROUND")
                views.setTextViewText(R.id.widget_summary, "Create or restore a study plan")
                views.setTextViewText(R.id.widget_ranges, "Your daily reading plan will appear here.")
                views.setProgressBar(R.id.widget_progress, 100, 0, false)
                manager.updateAppWidget(id, views)
            }
        }
    }
}
