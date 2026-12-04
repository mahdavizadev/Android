package com.studytracker.residency.ui.subjects

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.weight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.studytracker.residency.R
import com.studytracker.residency.data.AppContainer
import com.studytracker.residency.domain.GroupId
import com.studytracker.residency.domain.PaceEngine
import com.studytracker.residency.domain.PlanConfig
import com.studytracker.residency.ui.appViewModel
import com.studytracker.residency.ui.components.AppCard
import com.studytracker.residency.ui.components.AppTopBar
import com.studytracker.residency.ui.components.LoadingState
import com.studytracker.residency.ui.components.ResponsiveContent
import com.studytracker.residency.ui.components.SectionHeader
import com.studytracker.residency.ui.components.AppCheckbox
import com.studytracker.residency.ui.theme.AppDimens
import com.studytracker.residency.ui.theme.AppText
import com.studytracker.residency.ui.theme.LocalAppColors
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private data class SubjectDebtRow(
    val name: String,
    val group: GroupId,
    val read: Int,
    val total: Int?,
    val ankiDone: Boolean
)

private sealed interface SubjectsUi {
    data object Loading : SubjectsUi
    data class Ready(val rows: List<SubjectDebtRow>) : SubjectsUi
}

private class SubjectsViewModel(private val container: AppContainer) : ViewModel() {
    private val repo = container.repo
    val ui = combine(repo.config, repo.log) { config, logs ->
        val read = HashMap<String, Int>()
        logs.flatMap { it.entries }.forEach { entry ->
            val subject = PaceEngine.resolveSubject(config, entry.subject) ?: return@forEach
            read[subject.name] = (read[subject.name] ?: 0) + entry.pages.coerceAtLeast(0)
        }
        SubjectsUi.Ready(config.subjects.map { subject ->
            SubjectDebtRow(
                name = subject.name,
                group = subject.group,
                read = read[subject.name] ?: 0,
                total = subject.pages,
                ankiDone = config.ankiDoneSubjects.any { it.equals(subject.name, true) }
            )
        }.sortedWith(compareBy<SubjectDebtRow> { it.group.ordinal }.thenBy { it.name }))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SubjectsUi.Loading)

    fun setAnkiDone(name: String, done: Boolean) {
        viewModelScope.launch {
            val current = repo.config.stateIn(viewModelScope, SharingStarted.Eagerly, null).value ?: return@launch
            val updated = current.ankiDoneSubjects.filterNot { it.equals(name, true) }.toMutableSet()
            if (done) updated.add(name)
            repo.updateConfig(current.copy(ankiDoneSubjects = updated))
        }
    }
}

@Composable
fun SubjectsScreen(container: AppContainer, onOpenSettings: () -> Unit) {
    val vm = appViewModel(container) { SubjectsViewModel(it) }
    val ui by vm.ui.collectAsStateWithLifecycle()
    val colors = LocalAppColors.current
    ResponsiveContent {
        AppTopBar(
            title = "Subjects",
            onOpenSettings = onOpenSettings,
            subtitle = "Round 1 · page and Anki debt"
        )
        when (val state = ui) {
            SubjectsUi.Loading -> LoadingState(Modifier.weight(1f))
            is SubjectsUi.Ready -> LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(AppDimens.Space)
            ) {
                item {
                    AppCard {
                        SectionHeader("Round 1 Anki")
                        Text(
                            "Tick a subject when its Anki review for Round 1 is fully satisfied. This is tracked separately from textbook pages.",
                            style = AppText.caption,
                            color = colors.muted
                        )
                    }
                }
                GroupId.values().forEach { group ->
                    val rows = state.rows.filter { it.group == group }
                    if (rows.isNotEmpty()) {
                        item(key = "group-$group") {
                            Text("Group $group", style = MaterialTheme.typography.titleMedium, color = colors.group(group))
                        }
                        items(rows, key = { it.name }) { row ->
                            AppCard {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(AppDimens.Space / 2)) {
                                        Text(row.name, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
                                        val debt = row.total?.let { total ->
                                            "${(total - row.read).coerceAtLeast(0)} pages left · ${row.read}/$total read"
                                        } ?: "${row.read} pages logged · total not set"
                                        Text(debt, style = AppText.caption, color = colors.muted)
                                    }
                                    AppCheckbox(
                                        checked = row.ankiDone,
                                        onCheckedChange = { vm.setAnkiDone(row.name, it) },
                                        contentDescription = "Round 1 Anki complete for ${row.name}"
                                    )
                                }
                                Text(
                                    if (row.ankiDone) "Round 1 Anki satisfied" else "Round 1 Anki outstanding",
                                    style = AppText.caption,
                                    color = if (row.ankiDone) colors.ok else colors.muted
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
