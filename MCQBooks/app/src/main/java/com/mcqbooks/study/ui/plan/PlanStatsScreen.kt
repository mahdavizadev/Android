package com.mcqbooks.study.ui.plan

import com.mcqbooks.study.ui.common.McqTopBar
import androidx.compose.ui.res.stringResource
import com.mcqbooks.study.R
import com.mcqbooks.study.ui.common.SectionCard
import com.mcqbooks.study.ui.common.SectionHeader
import com.mcqbooks.study.ui.common.McqTextButton
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.mcqbooks.study.McqApp
import com.mcqbooks.study.data.plan.PlanRepository
import com.mcqbooks.study.data.plan.PlanStats
import com.mcqbooks.study.ui.theme.Dimens
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val DATE = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.US)

@Composable
fun PlanStatsScreen(onBack: () -> Unit) {
    val app = LocalContext.current.applicationContext as McqApp
    var stats by remember { mutableStateOf<PlanStats?>(null) }
    var names by remember { mutableStateOf<Map<Long, String>>(emptyMap()) }
    LaunchedEffect(Unit) {
        names = app.database.bookDao().all().associate { it.id to it.name }
        stats = PlanRepository(app.database).stats()
    }

    Column(Modifier.fillMaxSize().navigationBarsPadding()) {
        McqTopBar(
            navigationIcon = { McqTextButton(onClick = onBack) { Text(stringResource(R.string.common_back)) } },
            title = { Text(stringResource(R.string.stats_title)) },
        )
        val s = stats ?: return@Column
        LazyColumn(
            contentPadding = PaddingValues(Dimens.md),
            verticalArrangement = Arrangement.spacedBy(Dimens.sm),
        ) {
            item {
                val finish = s.finishDay
                Text(
                    when {
                        s.remainingNew == 0 -> stringResource(R.string.stats_no_new)
                        finish == null -> stringResource(R.string.stats_left_no_date, s.remainingNew)
                        else -> stringResource(R.string.stats_left_finish, s.remainingNew, LocalDate.ofEpochDay(finish).format(DATE))
                    },
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            item {
                Text(
                    stringResource(R.string.stats_history_note),
                    style = MaterialTheme.typography.bodySmall,
                )
                if (s.oldStarred > 0) {
                    Text(
                        stringResource(R.string.stats_old_starred, s.oldStarred),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            item { SectionHeader(stringResource(R.string.stats_mistakes)) }
            if (s.mistakesByBook.isEmpty()) item { Text(stringResource(R.string.stats_no_mistakes)) }
            items(s.mistakesByBook) { (book, count) ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Dimens.sm)) {
                    Text(names[book].orEmpty(), Modifier.weight(1f))
                    Text("$count")
                }
            }
            item { SectionHeader(stringResource(R.string.stats_leeches)) }
            if (s.leeches.isEmpty()) item { Text(stringResource(R.string.stats_no_leeches)) }
            items(s.leeches) { q ->
                val chapter = if (q.chapter == 999) stringResource(R.string.stats_from_exams) else stringResource(R.string.plan_chapter_n, q.chapter)
                Text(stringResource(R.string.stats_leech_row, names[q.bookId].orEmpty(), chapter, q.number, q.wrong))
            }
        }
    }
}

