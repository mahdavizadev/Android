package com.studytracker.residency.ui.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.studytracker.residency.data.AppContainer
import com.studytracker.residency.data.LogMode
import com.studytracker.residency.domain.Jalali
import com.studytracker.residency.domain.PaceMode
import com.studytracker.residency.domain.PlanSetup
import com.studytracker.residency.domain.ThemeMode
import com.studytracker.residency.ui.components.AppCard
import com.studytracker.residency.ui.settings.JalaliDatePickerDialog
import com.studytracker.residency.ui.theme.AppDimens
import com.studytracker.residency.ui.theme.AppText
import com.studytracker.residency.ui.theme.LocalAppColors
import kotlinx.coroutines.launch
import java.time.LocalDate

private enum class EntryPage { WELCOME, TOUR, SETUP, SKIPPED }

@Composable
fun OnboardingScreen(container: AppContainer, onComplete: () -> Unit) {
    var page by rememberSaveable { mutableStateOf(EntryPage.WELCOME) }
    var tourStep by rememberSaveable { mutableIntStateOf(0) }
    var startDate by remember { mutableStateOf(container.today()) }
    var examDate by remember { mutableStateOf(container.today().plusDays(180)) }
    var showStartPicker by remember { mutableStateOf(false) }
    var showExamPicker by remember { mutableStateOf(false) }
    var roundCount by rememberSaveable { mutableIntStateOf(4) }
    var rapidDays by rememberSaveable { mutableStateOf("7") }
    var customRoundDaysText by rememberSaveable { mutableStateOf("") }
    var hours by rememberSaveable { mutableStateOf("6") }
    var paceMode by rememberSaveable { mutableStateOf(PaceMode.UNIFIED) }
    var grouped by rememberSaveable { mutableStateOf(false) }
    var subjectsText by rememberSaveable { mutableStateOf("") }
    var mocksText by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val colors = LocalAppColors.current

    if (showStartPicker) {
        JalaliDatePickerDialog(
            initial = startDate,
            onDismiss = { showStartPicker = false },
            onConfirm = { startDate = it; showStartPicker = false }
        )
    }
    if (showExamPicker) {
        JalaliDatePickerDialog(
            initial = examDate,
            onDismiss = { showExamPicker = false },
            onConfirm = { examDate = it; showExamPicker = false }
        )
    }

    Column(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("ROUNDS", style = MaterialTheme.typography.labelLarge, color = colors.brand, fontWeight = FontWeight.Bold)
        when (page) {
            EntryPage.WELCOME -> {
                Spacer(Modifier.height(20.dp))
                Text("Your study plan, built around your exam.", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text(
                    "Set up your books, dates and reading rounds. Your information stays on this device.",
                    style = MaterialTheme.typography.bodyLarge, color = colors.muted
                )
                AppCard {
                    Text("A plan that adapts", style = MaterialTheme.typography.titleMedium)
                    Text("Every reading round covers your full book list. You can adjust the schedule later without losing your completed study logs.", color = colors.muted)
                }
                Button(onClick = { page = EntryPage.SETUP }, modifier = Modifier.fillMaxWidth()) { Text("Set up my plan") }
                OutlinedButton(onClick = { page = EntryPage.TOUR; tourStep = 0 }, modifier = Modifier.fillMaxWidth()) { Text("Take a quick tour") }
                TextButton(onClick = { page = EntryPage.SKIPPED }, modifier = Modifier.fillMaxWidth()) { Text("Skip for now") }
            }
            EntryPage.TOUR -> {
                Text("A quick tour", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                val tour = listOf(
                    "Today" to "See your daily page target, reading progress, mock-day reminders and what is coming tomorrow.",
                    "Rounds & progress" to "Track each pass through the same complete syllabus. Each round has its own schedule and progress.",
                    "Anki & study log" to "Read your local AnkiDroid counts and record the pages you complete. Your data stays on this device."
                )
                AppCard {
                    Text("0${tourStep + 1} / 03", style = AppText.caption, color = colors.brand)
                    Text(tour[tourStep].first, style = MaterialTheme.typography.headlineSmall)
                    Text(tour[tourStep].second, style = MaterialTheme.typography.bodyLarge, color = colors.muted)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = { if (tourStep == 0) page = EntryPage.WELCOME else tourStep-- }) { Text("Back") }
                    Button(onClick = {
                        if (tourStep < 2) tourStep++ else page = EntryPage.SKIPPED
                    }) { Text(if (tourStep < 2) "Next" else "Finish tour") }
                }
                TextButton(onClick = { page = EntryPage.SETUP }, modifier = Modifier.fillMaxWidth()) { Text("Set up my plan") }
            }
            EntryPage.SKIPPED -> {
                Text("You can explore before setting up.", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text("No personal plan has been created yet. Your study screens will become active as soon as you add your dates and books.", color = colors.muted)
                listOf(
                    "Today" to "Daily targets and what to study next.",
                    "Progress" to "Round-by-round progress and pace.",
                    "Subjects" to "Your book list and page totals.",
                    "Exams" to "Mock dates and exam results.",
                    "Anki" to "Local AnkiDroid deck counts."
                ).forEach { (title, description) ->
                    AppCard {
                        Text(title, style = MaterialTheme.typography.titleMedium)
                        Text(description, color = colors.muted)
                    }
                }
                Button(onClick = { page = EntryPage.SETUP }, modifier = Modifier.fillMaxWidth()) { Text("Set up whenever you're ready") }
            }
            EntryPage.SETUP -> {
                Text("Build your plan", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text("All books are included in every reading round. The round count changes only how many complete passes you schedule.", color = colors.muted)

                AppCard {
                    Text("Dates", style = MaterialTheme.typography.titleMedium)
                    OutlinedButton(onClick = { showStartPicker = true }, modifier = Modifier.fillMaxWidth()) {
                        Text("Study starts: ${Jalali.format(startDate)}")
                    }
                    OutlinedButton(onClick = { showExamPicker = true }, modifier = Modifier.fillMaxWidth()) {
                        Text("Exam date: ${Jalali.format(examDate)}")
                    }
                    OutlinedTextField(
                        value = rapidDays, onValueChange = { rapidDays = it.filter(Char::isDigit) },
                        label = { Text("Rapid-review days") }, supportingText = { Text("Separate period before the exam; default is 7 days.") },
                        singleLine = true, modifier = Modifier.fillMaxWidth()
                    )
                }

                AppCard {
                    Text("Reading rounds", style = MaterialTheme.typography.titleMedium)
                    Text("Suggested time ratio: 12 : 9 : 6 : 4.5 : 3 : 3", color = colors.muted)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        (1..6).forEach { n ->
                            FilterChip(selected = roundCount == n, onClick = { roundCount = n }, label = { Text("$n") })
                        }
                    }
                    Text(
                        "The schedule uses the last $roundCount weights in the ratio. You can edit individual round dates later.",
                        style = AppText.caption, color = colors.muted
                    )
                    OutlinedTextField(
                        value = customRoundDaysText,
                        onValueChange = { customRoundDaysText = it.filter { ch -> ch.isDigit() || ch == ',' || ch.isWhitespace() } },
                        label = { Text("Custom round durations (optional)") },
                        supportingText = { Text("Comma-separated days, one value per reading round. Leave blank to use the ratio; custom values must add up to all reading days.") },
                        placeholder = { Text("e.g. 65, 47, 31, 30") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                AppCard {
                    Text("Books and subjects", style = MaterialTheme.typography.titleMedium)
                    Text("One subject per line: Subject name | total pages | optional group (A/B/C).", style = AppText.caption, color = colors.muted)
                    OutlinedTextField(
                        value = subjectsText, onValueChange = { subjectsText = it },
                        modifier = Modifier.fillMaxWidth(), minLines = 5,
                        placeholder = { Text("Cardiology | 470 | A\nPulmonology | 242 | A\nSurgery | 850 | B") }
                    )
                    Text("Enter total pages so the app can calculate pace. Group is optional in unified mode.", style = AppText.caption, color = colors.muted)
                }

                AppCard {
                    Text("Pace calculation", style = MaterialTheme.typography.titleMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = paceMode == PaceMode.UNIFIED, onClick = { paceMode = PaceMode.UNIFIED }, label = { Text("Unified") })
                        FilterChip(selected = paceMode == PaceMode.GROUPS, onClick = { paceMode = PaceMode.GROUPS }, label = { Text("Grouped") })
                    }
                    Text(
                        if (paceMode == PaceMode.UNIFIED) "All books form one workload with one daily target."
                        else "Assign each subject to A, B or C in the subject list; each group gets its own pace.",
                        style = AppText.caption, color = colors.muted
                    )
                    OutlinedTextField(
                        value = hours, onValueChange = { hours = it.filter { ch -> ch.isDigit() || ch == '.' } },
                        label = { Text("Study hours per day") }, singleLine = true, modifier = Modifier.fillMaxWidth()
                    )
                }

                AppCard {
                    Text("Mock dates (optional)", style = MaterialTheme.typography.titleMedium)
                    Text("Enter Jalali dates as YYYY-MM-DD, separated by commas or new lines.", style = AppText.caption, color = colors.muted)
                    OutlinedTextField(
                        value = mocksText, onValueChange = { mocksText = it },
                        modifier = Modifier.fillMaxWidth(), minLines = 2,
                        placeholder = { Text("1405-09-22, 1405-10-02") }
                    )
                }

                if (error != null) {
                    Text(error!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                }
                Button(
                    onClick = {
                        error = null
                        val result = runCatching {
                            require(!examDate.isBefore(startDate.plusDays(2))) { "Choose an exam date far enough after the start date." }
                            val nRapid = rapidDays.toIntOrNull() ?: throw IllegalArgumentException("Enter rapid-review days.")
                            val nHours = hours.toDoubleOrNull() ?: throw IllegalArgumentException("Enter daily study hours.")
                            require(nHours in 0.5..24.0) { "Study hours must be between 0.5 and 24." }
                            val subjects = PlanSetup.parseSubjects(subjectsText, paceMode == PaceMode.GROUPS)
                            val mocks = PlanSetup.parseMockDates(mocksText)
                            val customDays = if (customRoundDaysText.isBlank()) null else {
                                customRoundDaysText.split(',').map { token ->
                                    token.trim().toIntOrNull()
                                        ?: throw IllegalArgumentException("Custom durations must be comma-separated whole numbers.")
                                }
                            }
                            PlanSetup.createConfig(
                                startDate, examDate, roundCount, nRapid, subjects, mocks,
                                paceMode, nHours, customRoundDays = customDays
                            )
                        }
                        result.onSuccess { config ->
                            saving = true
                            scope.launch {
                                try {
                                    container.repo.applyPlan(config, LogMode.REPLACE_ALL, emptyList())
                                    onComplete()
                                } catch (e: Exception) {
                                    error = e.message ?: "Could not save your plan."
                                } finally {
                                    saving = false
                                }
                            }
                        }.onFailure { error = it.message ?: "Check the plan details." }
                    },
                    enabled = !saving,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (saving) CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.width(18.dp).height(18.dp))
                    else Text("Create my study plan")
                }
                TextButton(onClick = { page = EntryPage.WELCOME }, modifier = Modifier.fillMaxWidth()) { Text("Back") }
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}
