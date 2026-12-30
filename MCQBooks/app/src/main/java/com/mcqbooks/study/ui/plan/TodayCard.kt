package com.mcqbooks.study.ui.plan

import com.mcqbooks.study.ui.common.McqButton
import com.mcqbooks.study.ui.common.McqTextButton
import com.mcqbooks.study.ui.common.SoftProgress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.clickable
import com.mcqbooks.study.McqApp
import com.mcqbooks.study.data.plan.decodeCalendar
import com.mcqbooks.study.data.plan.nextExam
import com.mcqbooks.study.data.plan.studyDay
import com.mcqbooks.study.data.plan.PlanRepository
import com.mcqbooks.study.data.plan.TodaySummary
import com.mcqbooks.study.ui.theme.Dimens
import kotlinx.coroutines.launch

private const val STEP = 10

/** Today's progress at the top of the Library. It is read again each time the Library is shown. */
@Composable
fun TodayCard(bookCount: Int, onContinue: () -> Unit, onSettings: () -> Unit, onStats: () -> Unit, onCalendar: () -> Unit) {
    val app = LocalContext.current.applicationContext as McqApp
    val repository = remember { PlanRepository(app.database) }
    val scope = rememberCoroutineScope()
    var summary by remember { mutableStateOf<TodaySummary?>(null) }
    var nextText by remember { mutableStateOf("Exam calendar") }
    LaunchedEffect(Unit) {
        val day = studyDay(System.currentTimeMillis())
        nextExam(decodeCalendar(app.database.planDao().get(CALENDAR_KEY)), day)?.let {
            val left = it.start - day
            nextText = "Next exam ${if (left == 0L) "today" else "in $left days"}: ${it.name}"
        }
    }
    var skipMenu by remember { mutableStateOf(false) }
    LaunchedEffect(bookCount) { summary = repository.summary() }
    fun act(block: suspend () -> Unit) {
        scope.launch {
            block()
            summary = repository.summary()
        }
    }
    val today = summary ?: return

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Column(Modifier.padding(Dimens.md), verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Today", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text("${today.done} done · ${today.total - today.done} left", style = MaterialTheme.typography.titleLarge)
            }
            if (today.total == 0) {
                Text("Nothing planned today. Tap More if you want questions.")
            } else {
                SoftProgress(today.done.toFloat() / today.total, Modifier.fillMaxWidth())
                Text(
                    "New ${today.new.first}/${today.new.second}  ·  Mistakes ${today.mistakes.first}/${today.mistakes.second}" +
                        "  ·  Review ${today.review.first}/${today.review.second}",
                    style = MaterialTheme.typography.bodyMedium,
                )
                McqButton(onClick = onContinue, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                    Text(
                        when (today.done) {
                            0 -> "Start"
                            today.total -> "Done for today. Look again"
                            else -> "Continue"
                        },
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                McqTextButton(onClick = { act { repository.change(more = -STEP) } }, enabled = today.total > today.done) { Text("Fewer") }
                McqTextButton(onClick = { act { repository.change(more = STEP) } }) { Text("More") }
                Box {
                    McqTextButton(onClick = { skipMenu = true }, enabled = today.books.isNotEmpty()) { Text("Skip book") }
                    DropdownMenu(expanded = skipMenu, onDismissRequest = { skipMenu = false }) {
                        today.books.forEach { (id, name) ->
                            DropdownMenuItem(
                                text = { Text("Skip today: $name") },
                                onClick = {
                                    skipMenu = false
                                    act { repository.change(skip = id) }
                                },
                            )
                        }
                    }
                }
                McqTextButton(onClick = { act { repository.rebuild() } }) { Text("Rebuild") }
            }
            Text(
                nextText,
                modifier = Modifier.fillMaxWidth().clickable(onClick = onCalendar).padding(vertical = Dimens.sm),
                style = MaterialTheme.typography.bodyMedium,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                McqTextButton(onClick = onSettings) { Text("Plan settings") }
                McqTextButton(onClick = onStats) { Text("Stats") }
            }
        }
    }
}
