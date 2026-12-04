package com.studytracker.residency.ui.subjects

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.studytracker.residency.data.AppContainer
import com.studytracker.residency.domain.DayLog
import com.studytracker.residency.domain.Jalali
import com.studytracker.residency.domain.PlanConfig
import com.studytracker.residency.domain.Round
import com.studytracker.residency.ui.appViewModel
import com.studytracker.residency.ui.common.LoadingState
import com.studytracker.residency.ui.components.AppCard
import com.studytracker.residency.ui.components.AppTopBar
import com.studytracker.residency.ui.components.ResponsiveContent
import com.studytracker.residency.ui.theme.AppDimens
import com.studytracker.residency.ui.theme.AppText
import com.studytracker.residency.ui.theme.LocalAppColors
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

private data class RoundReport(
    val round: Round,
    val totalDays: Int,
    val elapsedDays: Int,
    val pagesRead: Int,
    val averagePagesPerDay: Double,
    val isCurrent: Boolean,
    val isUpcoming: Boolean
)

private sealed interface RoundsUi {
    data object Loading : RoundsUi
    data class Ready(val reports: List<RoundReport>) : RoundsUi
}

private class RoundsViewModel(private val container: AppContainer) : ViewModel() {
    val ui = combine(container.repo.config, container.repo.log) { config, logs ->
        buildReports(config, logs, container.today())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RoundsUi.Loading)

    private fun buildReports(config: PlanConfig, logs: List<DayLog>, today: LocalDate): RoundsUi {
        val reports = config.rounds.sortedBy { it.start }.map { round ->
            val totalDays = (ChronoUnit.DAYS.between(round.start, round.end) + 1)
                .coerceAtLeast(0).toInt()
            val upcoming = today.isBefore(round.start)
            val current = !upcoming && !today.isAfter(round.end)
            val elapsedEnd = when {
                upcoming -> null
                today.isAfter(round.end) -> round.end
                else -> today
            }
            val elapsedDays = if (elapsedEnd == null || totalDays == 0) 0 else
                (ChronoUnit.DAYS.between(round.start, elapsedEnd) + 1).coerceIn(0, totalDays.toLong()).toInt()
            val pagesRead = if (elapsedEnd == null) 0 else logs.asSequence()
                .filter { !it.date.isBefore(round.start) && !it.date.isAfter(elapsedEnd) }
                .sumOf { day -> day.entries.sumOf { it.pages.coerceAtLeast(0) } }
            RoundReport(
                round = round,
                totalDays = totalDays,
                elapsedDays = elapsedDays,
                pagesRead = pagesRead,
                averagePagesPerDay = if (elapsedDays > 0) pagesRead.toDouble() / elapsedDays else 0.0,
                isCurrent = current,
                isUpcoming = upcoming
            )
        }
        return RoundsUi.Ready(reports)
    }
}

@Composable
fun SubjectsScreen(container: AppContainer, onOpenSettings: () -> Unit) {
    val vm = appViewModel(container) { RoundsViewModel(it) }
    val ui by vm.ui.collectAsStateWithLifecycle()
    val colors = LocalAppColors.current
    ResponsiveContent {
        AppTopBar(
            title = "Rounds",
            onOpenSettings = onOpenSettings,
            subtitle = "Duration · actual average reading speed"
        )
        when (val state = ui) {
            RoundsUi.Loading -> LoadingState(Modifier.weight(1f))
            is RoundsUi.Ready -> LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(AppDimens.Space)
            ) {
                if (state.reports.isEmpty()) {
                    item {
                        AppCard {
                            Text("No rounds configured yet.", style = AppText.caption, color = colors.muted)
                        }
                    }
                }
                items(state.reports, key = { it.round.id }) { report ->
                    AppCard {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    report.round.name,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                                )
                                Text(
                                    "${Jalali.format(report.round.start)} – ${Jalali.format(report.round.end)}",
                                    style = AppText.caption,
                                    color = colors.muted
                                )
                            }
                            Text(
                                when {
                                    report.isCurrent -> "IN PROGRESS"
                                    report.isUpcoming -> "UPCOMING"
                                    else -> "COMPLETED"
                                },
                                style = AppText.caption,
                                color = when {
                                    report.isCurrent -> colors.ok
                                    report.isUpcoming -> colors.muted
                                    else -> colors.text
                                }
                            )
                        }
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("DAYS", style = AppText.caption, color = colors.muted)
                                Text(
                                    if (report.isUpcoming) "${report.totalDays} total"
                                    else "${report.elapsedDays} / ${report.totalDays}",
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                                )
                            }
                            Column(Modifier.weight(1f)) {
                                Text("AVG. PAGES / DAY", style = AppText.caption, color = colors.muted)
                                Text(
                                    if (report.isUpcoming) "—" else "${report.averagePagesPerDay.roundToInt()}",
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                                )
                            }
                            Column(Modifier.weight(1f)) {
                                Text("PAGES READ", style = AppText.caption, color = colors.muted)
                                Text(
                                    report.pagesRead.toString(),
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
