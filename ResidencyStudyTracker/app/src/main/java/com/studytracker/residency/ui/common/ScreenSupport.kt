package com.studytracker.residency.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.studytracker.residency.domain.GroupState
import com.studytracker.residency.domain.PaceEngine
import com.studytracker.residency.domain.PlanConfig
import com.studytracker.residency.domain.DayLog
import com.studytracker.residency.ui.components.GroupDot
import com.studytracker.residency.ui.components.StatusBanner
import com.studytracker.residency.ui.components.StatusKind
import com.studytracker.residency.ui.components.ProgressRing
import com.studytracker.residency.ui.components.formatFigure
import com.studytracker.residency.ui.theme.AppDimens
import com.studytracker.residency.ui.theme.AppText
import com.studytracker.residency.ui.theme.LocalAppColors
import com.studytracker.residency.domain.Jalali
import java.time.LocalDate
import java.time.temporal.ChronoUnit

data class HeaderInfo(val title: String, val subtitle: String)

data class BannerInfo(val summary: String, val details: List<String>, val kind: StatusKind)

object ScreenLogic {
    private fun days(n: Long) = "$n ${if (n == 1L) "day" else "days"}"

    fun stateDay(c: PlanConfig, today: LocalDate): Int {
        val n = c.dayOf(today)
        val r = PaceEngine.roundDayRange(c) ?: return n
        return n.coerceIn(r.first, r.last)
    }

    fun header(c: PlanConfig, today: LocalDate): HeaderInfo {
        val n = c.dayOf(today)
        val r = PaceEngine.roundDayRange(c)
        val parts = mutableListOf<String>()
        if (r != null) {
            when {
                n < r.first -> parts += "Starts in ${days((r.first - n).toLong())}"
                n > r.last -> parts += "Round finished"
                else -> {
                    parts += "Day $n of ${r.last}"
                    val left = r.last - n
                    parts += if (left == 0) "Last day of the round" else "${days(left.toLong())} to round end"
                }
            }
        }
        val toExam = ChronoUnit.DAYS.between(today, c.settings.exam)
        parts += when {
            toExam > 0 -> "${days(toExam)} to exam"
            toExam == 0L -> "Exam today"
            else -> "Exam date passed"
        }
        return HeaderInfo(Jalali.format(today), parts.joinToString(" \u00B7 "))
    }

    fun orderedGroupStates(c: PlanConfig, log: List<DayLog>, today: LocalDate): List<GroupState> {
        val day = stateDay(c, today)
        val includeToday = day == c.dayOf(today)
        return c.settings.groupOrder.map {
            PaceEngine.groupState(c, log, it, day, includeCurrentDay = includeToday)
        }
    }

    fun banner(c: PlanConfig, log: List<DayLog>, today: LocalDate): BannerInfo? {
        val msgs = mutableListOf<String>()
        var error = false
        orderedGroupStates(c, log, today).filter { it.overrunPages > 0 }.forEach {
            msgs += "Group ${it.group.name} overrun: ${it.overrunPages} pages missing"
            error = true
        }
        val integrity = PaceEngine.integrity(c)
        if (!integrity.ok) {
            error = true
            if (integrity.messages.isEmpty()) msgs += "The plan integrity check failed" else msgs += integrity.messages
        }
        if (c.settings.placeholderSegments) {
            msgs += "Placeholder segments, replace when the real order is known"
        }
        if (msgs.isEmpty()) return null
        val summary = if (msgs.size == 1) msgs[0] else "${msgs[0]} (+${msgs.size - 1} more)"
        return BannerInfo(summary, msgs, if (error) StatusKind.Error else StatusKind.Warning)
    }
}

@Composable
fun ScreenBanner(info: BannerInfo?, modifier: Modifier = Modifier) {
    if (info != null) {
        StatusBanner(summary = info.summary, modifier = modifier, details = info.details, kind = info.kind)
    }
}

@Composable
fun LoadingState(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(AppDimens.Space)) {
            CircularProgressIndicator(Modifier.semantics { contentDescription = "Loading" })
            Text("Loading plan...", style = AppText.caption, color = LocalAppColors.current.muted)
        }
    }
}

@Composable
fun GroupSummary(state: GroupState, modifier: Modifier = Modifier) {
    val colors = LocalAppColors.current
    val progress = if (state.total > 0) (state.done.toFloat() / state.total).coerceIn(0f, 1f) else 0f
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            GroupDot(state.group)
            Spacer(Modifier.width(AppDimens.Space))
            Text("Group ${state.group.name}", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.weight(1f))
            when {
                state.overrunPages > 0 -> Text(
                    "Overrun: ${state.overrunPages} pages",
                    style = AppText.caption.copy(fontWeight = FontWeight.Bold),
                    color = colors.bad
                )
                state.bufferDays > 0 -> Text(
                    "Buffer: ${state.bufferDays} days",
                    style = AppText.caption.copy(fontWeight = FontWeight.Bold),
                    color = colors.ok
                )
            }
        }
        Text(
            "${formatFigure(state.done.toDouble())} / ${formatFigure(state.total.toDouble())} pages",
            style = MaterialTheme.typography.bodyMedium
        )
        if (state.carryoverPages > 0) {
            Text(
                "${state.carryoverPages} pages carried over from earlier groups",
                style = AppText.caption.copy(fontWeight = FontWeight.Bold),
                color = colors.bad
            )
        }
        ThinProgressBar(
            progress = progress,
            color = colors.group(state.group),
            contentDescription = "Group ${state.group.name} progress: ${state.done} of ${state.total} pages"
        )
        Text(
            "${state.daysLeft} days left \u00B7 ${state.pagesLeft} pages left \u00B7 live pace ${formatFigure(state.livePace)}/day",
            style = AppText.caption,
            color = colors.muted,
            modifier = Modifier.padding(top = 2.dp)
        )
    }
}@Composable
fun GroupSummary(state: GroupState, modifier: Modifier = Modifier) {
    val colors = LocalAppColors.current
    val progress = if (state.total > 0) (state.done.toFloat() / state.total).coerceIn(0f, 1f) else 0f
    Row(
        modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GroupDot(state.group)
                Spacer(Modifier.width(AppDimens.Space))
                Text("Group ${state.group.name}", style = MaterialTheme.typography.titleSmall)
            }
            when {
                state.overrunPages > 0 -> Text(
                    "Overrun: ${state.overrunPages} pages",
                    style = AppText.caption.copy(fontWeight = FontWeight.Bold),
                    color = colors.bad
                )
                state.bufferDays > 0 -> Text(
                    "Buffer: ${state.bufferDays} days",
                    style = AppText.caption.copy(fontWeight = FontWeight.Bold),
                    color = colors.ok
                )
            }
            Text(
                "${formatFigure(state.done.toDouble())} / ${formatFigure(state.total.toDouble())} pages",
                style = MaterialTheme.typography.bodyMedium
            )
            if (state.carryoverPages > 0) {
                Text(
                    "${state.carryoverPages} pages carried over from earlier groups",
                    style = AppText.caption.copy(fontWeight = FontWeight.Bold),
                    color = colors.bad
                )
            }
            Text(
                "${state.daysLeft} days left · ${state.pagesLeft} pages left",
                style = AppText.caption,
                color = colors.muted
            )
            Text(
                "Live pace ${formatFigure(state.livePace)}/day",
                style = AppText.caption.copy(fontWeight = FontWeight.SemiBold),
                color = colors.muted
            )
        }
        ProgressRing(
            progress = progress,
            diameter = 68.dp,
            strokeWidth = 6.dp,
            color = colors.group(state.group),
            contentDescription = "Group ${state.group.name} progress: ${state.done} of ${state.total} pages"
        ) {
            Text(
                "${(progress * 100).toInt()}%",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = colors.text
            )
        }
    }
}
