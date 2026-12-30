package com.mcqbooks.study.ui.plan

import com.mcqbooks.study.ui.common.McqTextButton
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.ui.text.font.FontWeight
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

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = Dimens.sm), verticalAlignment = Alignment.CenterVertically) {
            McqTextButton(onClick = onBack) { Text("Back") }
            Text("Plan stats", style = MaterialTheme.typography.titleLarge)
        }
        val s = stats ?: return@Column
        LazyColumn(
            contentPadding = PaddingValues(Dimens.md),
            verticalArrangement = Arrangement.spacedBy(Dimens.sm),
        ) {
            item {
                val finish = s.finishDay
                Text(
                    when {
                        s.remainingNew == 0 -> "No new questions are left in your plan."
                        finish == null -> "${s.remainingNew} new questions left. No finish date with these settings."
                        else -> "${s.remainingNew} new questions left. You may finish on " +
                            "${LocalDate.ofEpochDay(finish).format(DATE)}."
                    },
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            item {
                Text(
                    "Right and wrong answers are saved from version 1.12.0. Older mistakes are not known.",
                    style = MaterialTheme.typography.bodySmall,
                )
                if (s.oldStarred > 0) {
                    Text(
                        "${s.oldStarred} old starred questions wait for a first review. " +
                            "They come a few each day, not all at once.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            item { Heading("Mistakes per book") }
            if (s.mistakesByBook.isEmpty()) item { Text("No mistakes yet.") }
            items(s.mistakesByBook) { (book, count) ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Dimens.sm)) {
                    Text(names[book].orEmpty(), Modifier.weight(1f))
                    Text("$count")
                }
            }
            item { Heading("Leech list (wrong 5 times or more)") }
            if (s.leeches.isEmpty()) item { Text("No leeches.") }
            items(s.leeches) { q ->
                val chapter = if (q.chapter == 999) "From exams" else "Chapter ${q.chapter}"
                Text("${names[q.bookId].orEmpty()}  ·  $chapter, question ${q.number}  ·  wrong ${q.wrong} times")
            }
        }
    }
}

@Composable
private fun Heading(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
}
