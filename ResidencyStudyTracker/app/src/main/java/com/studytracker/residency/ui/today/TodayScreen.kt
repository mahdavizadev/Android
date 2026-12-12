package com.studytracker.residency.ui.today

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.studytracker.residency.R
import com.studytracker.residency.data.AppContainer
import com.studytracker.residency.domain.DayTarget
import com.studytracker.residency.domain.DailyTask
import com.studytracker.residency.domain.GroupId
import com.studytracker.residency.domain.GroupState
import com.studytracker.residency.domain.Institute
import com.studytracker.residency.domain.ThemeMode
import com.studytracker.residency.ui.appViewModel
import com.studytracker.residency.ui.anki.EasyCardSuspensionPreview
import com.studytracker.residency.ui.anki.previewEasyCardsForSuspension
import com.studytracker.residency.ui.anki.suspendPreviewedEasyCards
import com.studytracker.residency.ui.common.GroupSummary
import com.studytracker.residency.ui.common.LoadingState
import com.studytracker.residency.ui.common.ScreenBanner
import com.studytracker.residency.ui.components.AnimatedBigNumber
import com.studytracker.residency.ui.components.AppCard
import com.studytracker.residency.ui.components.AppTopBar
import com.studytracker.residency.ui.components.EmptyState
import com.studytracker.residency.ui.components.GroupBadge
import com.studytracker.residency.ui.components.PreviewBox
import com.studytracker.residency.ui.components.ProgressRing
import com.studytracker.residency.ui.components.ResponsiveContent
import com.studytracker.residency.ui.components.SectionHeader
import com.studytracker.residency.ui.components.StatChip
import com.studytracker.residency.ui.components.formatFigure
import com.studytracker.residency.ui.log.QuickLogSheet
import com.studytracker.residency.ui.theme.AppDimens
import com.studytracker.residency.ui.theme.AppText
import com.studytracker.residency.ui.theme.LocalAppColors
import com.studytracker.residency.ui.theme.groupTintColor
import java.time.LocalDate

private const val ANKI_READ_PERMISSION = "com.ichi2.anki.permission.READ_WRITE_DATABASE"

@Composable
fun TodayScreen(container: AppContainer, onOpenSettings: () -> Unit) {
    val context = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var refreshing by remember { mutableStateOf(false) }
    var refreshMessage by remember { mutableStateOf<String?>(null) }
    var pendingSuspensionPreview by remember { mutableStateOf<EasyCardSuspensionPreview?>(null) }
    var showSuspensionConfirm by remember { mutableStateOf(false) }
    val vm = appViewModel(container) { TodayViewModel(it) }
    val ui by vm.ui.collectAsStateWithLifecycle()

    // Capture on the first Today visit of a day and re-check completion whenever the app
    // returns from Anki. This only runs with existing read permission and never prompts on launch.
    val readyForDueCapture = ui as? TodayUi.Ready
    val dueGoalEnabled = readyForDueCapture != null &&
        DailyTask.ANKI_REVIEWS in readyForDueCapture.dailyGoalSettings.enabled
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, dueGoalEnabled, readyForDueCapture?.today) {
        if (dueGoalEnabled &&
            context.checkSelfPermission(ANKI_READ_PERMISSION) == android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    scope.launch {
                        withContext(Dispatchers.IO) { runCatching { refreshDailyAnkiReviewGoal(context) } }
                    }
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
        } else {
            onDispose { }
        }
    }

    // One shared workflow is used by both the Today button and pull-to-refresh.
    // First preview the count, then ask once before applying the existing suspension rule.
    val runAnkiRefresh: () -> Unit = {
        scope.launch {
            refreshing = true
            refreshMessage = null
            try {
                val trackingAvailable = withContext(Dispatchers.IO) {
                    refreshAnkiSnapshot(context, (ui as? TodayUi.Ready)?.activeAnkiBooks?.toSet().orEmpty())
                }
                val preview = withContext(Dispatchers.IO) { previewEasyCardsForSuspension(context) }
                if (preview.totalCards > 0) {
                    pendingSuspensionPreview = preview
                    showSuspensionConfirm = true
                    refreshMessage = if (trackingAvailable) {
                        "Anki trackers updated. Review the optional suspension preview below."
                    } else {
                        "Anki totals updated; daily review timestamps are unavailable in this AnkiDroid version."
                    }
                } else {
                    refreshMessage = if (trackingAvailable) {
                        "Anki refreshed. No cards matched the suspension rule."
                    } else {
                        "Anki totals refreshed, but this AnkiDroid version does not expose daily review timestamps."
                    }
                }
            } catch (e: Exception) {
                refreshMessage = e.message ?: "Could not read AnkiDroid or check the suspension rule."
            } finally {
                refreshing = false
            }
        }
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) runAnkiRefresh()
        else refreshMessage = "AnkiDroid database permission was not granted."
    }
    val refreshAnki: () -> Unit = {
        if (context.checkSelfPermission(ANKI_READ_PERMISSION) == android.content.pm.PackageManager.PERMISSION_GRANTED) {
            runAnkiRefresh()
        } else permissionLauncher.launch(ANKI_READ_PERMISSION)
    }
    var showSheet by rememberSaveable { mutableStateOf(false) }
    var selectedBook by remember { mutableStateOf<BookReadingRange?>(null) }

    TodayContent(
        ui = ui,
        onOpenSettings = onOpenSettings,
        onLogToday = { selectedBook = null; showSheet = true },
        onLogBook = { selectedBook = it; showSheet = true },
        onRefreshAnki = refreshAnki,
        isRefreshingAnki = refreshing,
        ankiRefreshMessage = refreshMessage
    )

    if (showSuspensionConfirm) {
        AlertDialog(
            onDismissRequest = { showSuspensionConfirm = false },
            title = { Text("Confirm easy-card suspension") },
            text = {
                val preview = pendingSuspensionPreview
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${preview?.totalCards ?: 0} cards are eligible. Every listed card has exactly 1 repetition, meaning it was new before its first study.")
                    Text("Study time by deck:", style = MaterialTheme.typography.labelMedium)
                    preview?.groups.orEmpty().forEach { group ->
                        val firstTime = java.time.Instant.ofEpochSecond(group.firstStudiedAtSeconds)
                            .atZone(java.time.ZoneId.systemDefault())
                            .format(java.time.format.DateTimeFormatter.ofPattern("dd MMM HH:mm"))
                        val lastTime = java.time.Instant.ofEpochSecond(group.lastStudiedAtSeconds)
                            .atZone(java.time.ZoneId.systemDefault())
                            .format(java.time.format.DateTimeFormatter.ofPattern("dd MMM HH:mm"))
                        val timeLabel = if (firstTime == lastTime) "studied at $firstTime" else "studied $firstTime–$lastTime"
                        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text(group.deckName, style = MaterialTheme.typography.bodyMedium)
                            Text("${group.cardCount} cards · $timeLabel", style = MaterialTheme.typography.bodySmall, color = LocalAppColors.current.muted)
                        }
                    }
                    val repeated = preview?.repeatedCardsByDeck.orEmpty()
                    if (repeated.isNotEmpty()) {
                        Text(
                            "Other cards with more than 1 repetition (shown for identification only; not suspension candidates):",
                            style = MaterialTheme.typography.labelMedium
                        )
                        LazyColumn(
                            modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            repeated.forEach { deck ->
                                item(key = "repeated-deck-${deck.deckName}") {
                                    Text(deck.deckName, style = MaterialTheme.typography.labelMedium)
                                }
                                items(deck.cards, key = { it.cardId }) { card ->
                                    Text(
                                        "• ${card.questionPreview} · ${card.repetitions} reps",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = LocalAppColors.current.muted
                                    )
                                }
                            }
                        }
                    }
                    Text(
                        "Cards without a valid study timestamp are excluded. Round will re-check the same study time, deck, and repetition count immediately before suspending; changed cards will be skipped.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showSuspensionConfirm = false
                        scope.launch {
                            refreshing = true
                            try {
                                val result = withContext(Dispatchers.IO) {
                                    val ids = pendingSuspensionPreview?.cardIds.orEmpty()
                                    val counts = suspendPreviewedEasyCards(context, ids)
                                    val trackingAvailable = refreshAnkiSnapshot(
                                        context,
                                        (ui as? TodayUi.Ready)?.activeAnkiBooks?.toSet().orEmpty(),
                                        ids
                                    )
                                    counts to trackingAvailable
                                }
                                pendingSuspensionPreview = null
                                refreshMessage = "Suspended ${result.first} card(s); ${result.second} skipped. " +
                                    if (result.second) "Anki and Round are refreshed." else
                                        "Anki totals refreshed; daily review timestamps are unavailable in this AnkiDroid version."
                            } catch (e: Exception) {
                                refreshMessage = e.message ?: "Suspension or Anki refresh failed."
                            } finally {
                                refreshing = false
                            }
                        }
                    }
                ) { Text("Suspend & refresh") }
            },
            dismissButton = {
                TextButton(onClick = { showSuspensionConfirm = false; pendingSuspensionPreview = null }) { Text("Cancel") }
            }
        )
    }

    if (showSheet) {
        val date = (ui as? TodayUi.Ready)?.today ?: container.today()
        val book = selectedBook
        QuickLogSheet(
            container = container,
            initialDate = date,
            initialSubject = book?.subject,
            initialPages = book?.let { (it.toPage - it.fromPage + 1).coerceAtLeast(0) },
            onDismiss = { showSheet = false; selectedBook = null }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TodayContent(
    ui: TodayUi,
    onOpenSettings: () -> Unit,
    onLogToday: () -> Unit,
    onLogBook: (BookReadingRange) -> Unit = {},
    onRefreshAnki: () -> Unit = {},
    isRefreshingAnki: Boolean = false,
    ankiRefreshMessage: String? = null
) {
    val colors = LocalAppColors.current
    var showMore by rememberSaveable { mutableStateOf(false) }
    ResponsiveContent {
        val ready = ui as? TodayUi.Ready
        AppTopBar(
            title = ready?.title ?: stringResource(R.string.tab_today),
            onOpenSettings = onOpenSettings,
            subtitle = ready?.subtitle
        )
        when (ui) {
            TodayUi.Loading -> LoadingState(Modifier.weight(1f))
            is TodayUi.Error -> Box(Modifier.weight(1f).fillMaxWidth()) {
                EmptyState(title = "Something went wrong", message = ui.message)
            }
            is TodayUi.Ready -> Box(Modifier.weight(1f).fillMaxWidth()) {
                PullToRefreshBox(isRefreshing = isRefreshingAnki, onRefresh = onRefreshAnki, modifier = Modifier.fillMaxSize()) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(AppDimens.Space * 1.5f)
                ) {
                    if (ui.banner != null) item(key = "banner") { ScreenBanner(ui.banner) }
                    item(key = "goal-summary") { DailyGoalsSummaryCard(ui) }
                    item(key = "hero") { Hero(ui, onLogBook) }
                    if (DailyTask.ANKI in ui.dailyGoalSettings.enabled) {
                        item(key = "anki-refresh") {
                            AnkiRefreshAction(onRefreshAnki, isRefreshingAnki, ankiRefreshMessage)
                        }
                    }
                    item(key = "anki-timer") { AnkiTimerLaunchCard() }
                    item(key = "more-toggle") {
                        TextButton(
                            onClick = { showMore = !showMore },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(if (showMore) "Less" else "More · detailed goals, recommendations & history")
                        }
                    }
                    if (showMore) {
                        item(key = "daily-goals-details") { DailyGoalsCard(ui) }
                        item(key = "recommendations") { Recommendations(ui) }
                        ui.yesterday?.let { y ->
                            item(key = "yesterday") {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Yesterday: ${y.pages} pages", style = MaterialTheme.typography.bodyMedium)
                                    val vs = y.vsTarget
                                    if (vs == null) {
                                        Text("mock day", style = AppText.caption, color = colors.muted)
                                    } else {
                                        Text(
                                            "${formatFigure(vs, 0, signed = true)} vs target",
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                            color = if (vs >= 0) colors.ok else colors.bad
                                        )
                                    }
                                }
                            }
                        }
                        item(key = "groups") {
                            AppCard(verticalArrangement = Arrangement.spacedBy(AppDimens.Space * 1.5f)) {
                                SectionHeader("Groups")
                                ui.groups.forEachIndexed { i, g ->
                                    if (i > 0) HorizontalDivider(color = colors.outline)
                                    GroupSummary(g)
                                }
                            }
                        }
                    }
                }
                }
                ExtendedFloatingActionButton(
                    onClick = onLogToday,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    elevation = FloatingActionButtonDefaults.elevation(0.dp, 0.dp, 0.dp, 0.dp),
                    icon = { Icon(painterResource(R.drawable.ic_log), contentDescription = null) },
                    text = { Text("Log today") }
                )
            }
        }
    }
}



@Composable
private fun DailyGoalsSummaryCard(ui: TodayUi.Ready) {
    val colors = LocalAppColors.current
    val enabled = ui.dailyGoalSettings.enabled
    if (enabled.isEmpty()) return
    val reading = ui.target as? DayTarget.Reading
    val readingDone = reading?.let { ui.todayPages >= it.pages } ?: false
    val compensation = ui.compensation
    val tomorrowCompensation = ui.tomorrowCompensation
    AppCard(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween) {
            SectionHeader("Daily goal status")
            Text(if (ui.target is DayTarget.MockDay) "MOCK DAY" else "LIVE",
                style = MaterialTheme.typography.labelSmall, color = colors.brand, fontWeight = FontWeight.Bold)
        }
        if (DailyTask.MAIN_BOOK in enabled) {
            val target = reading?.pages?.let { formatFigure(it, 0) } ?: "—"
            val remaining = reading?.let { (it.pages - ui.todayPages).coerceAtLeast(0.0) }
            GoalStatusLine("Reading", if (reading == null) "No reading target" else
                "${formatFigure(ui.todayPages.toDouble(), 0)} / $target pages · ${formatFigure(remaining ?: 0.0, 0)} left",
                if (readingDone) colors.ok else colors.brand)
        }
        if (DailyTask.RAPID_REVIEW in enabled) {
            GoalStatusLine("Rapid review", if (ui.rapidReviewDone) "Done" else "Pending",
                if (ui.rapidReviewDone) colors.ok else colors.muted)
        }
        if (DailyTask.TEST in enabled) {
            GoalStatusLine("Tests", if (ui.testDone) "Done" else "Pending",
                if (ui.testDone) colors.ok else colors.muted)
        }
        if (DailyTask.ANKI_REVIEWS in enabled) {
            val reviews = ui.ankiReviewAchievement
            val captured = reviews.captured && reviews.date == ui.today.toString()
            GoalStatusLine(
                "Anki reviews",
                if (captured) "${reviews.completed} / ${reviews.target} due today" else "Refresh Anki to capture today's due cards",
                if (captured && reviews.completed >= reviews.target) colors.ok else colors.brand
            )
        }
        if (DailyTask.ANKI in enabled) {
            ui.linkedAnki?.let { GoalStatusLine("Book cards", "Tomorrow · ${it.tomorrowLoad} cards", colors.brand) }
            if (compensation != null && compensation.totalCards > 0) {
                val today = ui.compensationCompleted.coerceAtLeast(0)
                GoalStatusLine("Compensation", "${today} / ${compensation.cards} today · ${tomorrowCompensation?.cards ?: 0} tomorrow",
                    if (compensation.cards > 0 && today >= compensation.cards) colors.ok else colors.brand)
            }
        }
    }
}

@Composable
private fun GoalStatusLine(title: String, value: String, tint: androidx.compose.ui.graphics.Color) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.bodySmall, color = LocalAppColors.current.muted)
        Text(value, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = tint)
    }
}

@Composable
private fun AnkiRefreshAction(
    onRefresh: () -> Unit,
    refreshing: Boolean,
    message: String?
) {
    val colors = LocalAppColors.current
    AppCard(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Anki sync check", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(
                    "Updates book-linked cards and your compensation pool together.",
                    style = AppText.caption,
                    color = colors.muted
                )
            }
            Button(onClick = onRefresh, enabled = !refreshing) {
                Text(if (refreshing) "Refreshing…" else "↻  Refresh")
            }
        }
        message?.let { Text(it, style = AppText.caption, color = colors.muted) }
    }
}

@Composable
private fun DailyGoalsCard(ui: TodayUi.Ready) {
    val colors = LocalAppColors.current
    val settings = ui.dailyGoalSettings
    val isMock = ui.target is DayTarget.MockDay
    if (settings.enabled.isEmpty() && !isMock) return

    AppCard(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            SectionHeader("Daily goals")
            Text("TODAY", style = MaterialTheme.typography.labelSmall, color = colors.brand,
                fontWeight = FontWeight.Bold)
        }
        if (isMock) {
            Text(
                "Today's mock is the main goal. Reading and Anki are optional extra work.",
                style = AppText.caption,
                color = colors.muted
            )
        }
        if (DailyTask.MAIN_BOOK in settings.enabled) {
            val reading = ui.target as? DayTarget.Reading
            val targetPages = reading?.pages ?: 0.0
            val completed = ui.todayPages.coerceAtLeast(0)
            val remaining = (targetPages - completed).coerceAtLeast(0.0)
            val progress = if (targetPages > 0) (completed / targetPages).toFloat().coerceIn(0f, 1f) else 0f
            GoalProgressBar(
                title = "Main book",
                subtitle = if (reading != null) "Reading target" else "Optional today",
                trailing = if (reading != null) "${formatFigure(targetPages, 0)} pages" else "No target",
                progress = progress,
                progressLabel = if (reading != null) "${formatFigure(completed.toDouble(), 0)} / ${formatFigure(targetPages, 0)} pages" else "—",
                detail = if (reading != null) {
                    if (remaining <= 0.0) "Daily target reached" else "${formatFigure(remaining, 0)} pages to go"
                } else if (isMock) "Optional on mock day" else "No reading target",
                tint = colors.brand
            )
        }
        if (DailyTask.RAPID_REVIEW in settings.enabled) {
            HorizontalDivider(color = colors.outline)
            val done = ui.rapidReviewDone
            GoalProgressBar(
                title = "Rapid Review",
                subtitle = "Daily completion",
                trailing = if (done) "Done" else "Not yet",
                progress = if (done) 1f else 0f,
                progressLabel = if (done) "Completed today" else "Pending",
                detail = if (done) "Marked complete" else "Mark it done in the daily log",
                tint = if (done) colors.ok else colors.brand
            )
        }
        if (DailyTask.TEST in settings.enabled) {
            HorizontalDivider(color = colors.outline)
            val done = ui.testDone
            GoalProgressBar(
                title = "Tests",
                subtitle = "Daily completion",
                trailing = if (done) "Done" else "Not yet",
                progress = if (done) 1f else 0f,
                progressLabel = if (done) "Completed today" else "Pending",
                detail = if (done) "Marked complete" else "Mark it done in the daily log",
                tint = if (done) colors.ok else colors.brand
            )
        }
        if (DailyTask.ANKI_REVIEWS in settings.enabled) {
            HorizontalDivider(color = colors.outline)
            val reviews = ui.ankiReviewAchievement
            val captured = reviews.captured && reviews.date == ui.today.toString()
            val target = reviews.target.coerceAtLeast(0)
            val completed = reviews.completed.coerceIn(0, target)
            GoalProgressBar(
                title = "Anki reviews due today",
                subtitle = "Anki due queue, including learning cards",
                trailing = if (captured) "$target cards" else "Not captured",
                progress = if (!captured) 0f else if (target == 0) 1f else completed.toFloat() / target,
                progressLabel = if (captured) "$completed / $target reviewed" else "Open Anki refresh to capture today's due cards",
                detail = when {
                    !captured -> "Waiting for AnkiDroid read access or a refresh"
                    target == 0 -> "Anki reported no cards due at the daily snapshot"
                    completed >= target -> "Daily due-review target reached"
                    else -> "${target - completed} cards remaining from the start-of-day due list"
                },
                tint = if (captured && completed >= target) colors.ok else colors.brand
            )
        }
        if (DailyTask.ANKI in settings.enabled) {
            HorizontalDivider(color = colors.outline)
            val linked = ui.linkedAnki
            if (ui.activeAnkiBooks.isNotEmpty()) {
                Text(
                    "ANKI · ${ui.activeAnkiBooks.joinToString(" · ")}",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = colors.muted
                )
            } else {
                Text("ANKI", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = colors.muted)
            }
            if (linked != null && linked.eligibleTotal > 0) {
                val ankiProgress = if (linked.expectedByPage > 0) {
                    (linked.studied.toFloat() / linked.expectedByPage.toFloat()).coerceIn(0f, 1f)
                } else 0f
                GoalProgressBar(
                    title = "Book-linked cards",
                    subtitle = "Expected by logged page",
                    trailing = "${linked.expectedByPage} / ${linked.eligibleTotal}",
                    progress = ankiProgress,
                    progressLabel = "${linked.studied} studied & kept",
                    detail = if (linked.debt > 0) "${linked.debt} cards due today" else "No card debt due",
                    tint = if (linked.debt > 0) colors.bad else colors.ok
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Tomorrow's load", style = AppText.caption, color = colors.muted)
                    Text("${linked.tomorrowLoad} cards", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                }
            } else {
                Text(
                    "Current-book estimate unavailable. Map its Anki subdeck(s) to the book in Anki → Map subdecks to books.",
                    style = AppText.caption,
                    color = colors.muted
                )
            }
            val compensation = ui.compensation
            if (compensation != null && compensation.totalCards > 0) {
                val loggedToday = ui.compensationCompleted.coerceAtLeast(0)
                if ((compensation.cards > 0 && compensation.subject != null) || loggedToday > 0) {
                    val dailyTarget = compensation.cards
                    val remainingToday = (dailyTarget - loggedToday).coerceAtLeast(0)
                    val allocationSummary = if (compensation.allocations.size > 1) {
                        compensation.allocations.filter { it.cards > 0 }
                            .joinToString(" · ") { "${it.subject} ${it.cards}" }
                            .ifBlank { compensation.subject.orEmpty() }
                    } else {
                        compensation.subject.orEmpty()
                    }
                    GoalProgressBar(
                        title = "Compensation cards",
                        subtitle = "Today's achievement" + allocationSummary.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty(),
                        trailing = if (dailyTarget > 0) "$dailyTarget target" else "Recorded",
                        progress = if (dailyTarget > 0) (loggedToday.toFloat() / dailyTarget).coerceIn(0f, 1f) else 1f,
                        progressLabel = if (dailyTarget > 0) "$loggedToday / $dailyTarget cards today" else "$loggedToday cards credited today",
                        detail = when {
                            dailyTarget <= 0 -> "No compensation workload remains"
                            remainingToday == 0 -> "Daily target reached"
                            else -> "$remainingToday left today"
                        },
                        tint = if (dailyTarget <= 0 || remainingToday == 0) colors.ok else colors.brand
                    )
                }
                val poolTotal = compensation.totalCards
                val poolCompleted = compensation.completedCards.coerceIn(0, poolTotal)
                val poolRemaining = (poolTotal - poolCompleted).coerceAtLeast(0)
                GoalProgressBar(
                    title = "Compensation pool",
                    subtitle = "All selected books · kept and suspended both count",
                    trailing = "$poolTotal cards",
                    progress = if (poolTotal > 0) (poolCompleted.toFloat() / poolTotal).coerceIn(0f, 1f) else 0f,
                    progressLabel = "$poolCompleted / $poolTotal completed",
                    detail = if (poolRemaining == 0) "All done" else "$poolRemaining new/active left",
                    tint = if (poolRemaining == 0) colors.ok else colors.brand
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Tomorrow's compensation", style = AppText.caption, color = colors.muted)
                    Text("${ui.tomorrowCompensation?.cards ?: 0} cards",
                        style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                }
                Text(
                    "Kept: ${compensation.keptCards} · Suspended: ${compensation.suspendedCards} · " +
                        "$poolRemaining remaining across ${compensation.remainingDays} study days.",
                    style = AppText.caption,
                    color = colors.muted
                )
            } else {
                Text("No mapped cards in the selected compensation books. Map their Anki subdecks in the Anki tab.", style = AppText.caption, color = colors.muted)
            }
        }
    }
}

@Composable
private fun GoalProgressBar(
    title: String,
    subtitle: String,
    trailing: String,
    progress: Float,
    progressLabel: String,
    detail: String,
    tint: androidx.compose.ui.graphics.Color
) {
    val colors = LocalAppColors.current
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        label = "daily-goal-progress"
    )
    Column(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(subtitle, style = AppText.caption, color = colors.muted)
            }
            Text(trailing, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        }
        Box(
            Modifier.fillMaxWidth().height(8.dp)
                .clip(RoundedCornerShape(50))
                .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))
        ) {
            Box(
                Modifier.fillMaxWidth(animatedProgress).height(8.dp)
                    .clip(RoundedCornerShape(50))
                    .background(tint)
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(progressLabel, style = AppText.caption, color = colors.muted)
            Text(detail, style = AppText.caption.copy(fontWeight = FontWeight.SemiBold), color = tint)
        }
    }
}

@Composable
private fun Recommendations(ui: TodayUi.Ready) {
    val colors = LocalAppColors.current
    AppCard(verticalArrangement = Arrangement.spacedBy(AppDimens.Space)) {
        SectionHeader("Recommended pages")
        RecommendationLine(
            label = "Today",
            target = ui.target,
            note = (ui.target as? DayTarget.Reading)?.let {
                val remaining = (it.pages - ui.todayPages).coerceAtLeast(0.0)
                "${formatFigure(remaining, 0)} pages still to reach today's target"
            }
        )
        HorizontalDivider(color = colors.outline)
        RecommendationLine(
            label = "Tomorrow",
            target = ui.tomorrowTarget,
            note = (ui.tomorrowTarget as? DayTarget.Reading)?.let { target ->
                if (target.carryoverPages > 0) {
                    "${target.carryoverPages} unfinished pages from earlier group(s) remain. Their estimated reading time is deducted from this group's available days, and this daily target is adjusted accordingly."
                } else {
                    "Recalculated using today's saved logs."
                }
            }
        )
        if (ui.tomorrowBooks.isNotEmpty() || ui.tomorrowMissingBook != null) {
            HorizontalDivider(color = colors.outline)
            SectionHeader("Tomorrow's book order")
            ui.tomorrowBooks.forEach { book ->
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    GroupBadge(book.group)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(book.subject, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                        Text("Pages ${book.fromPage}–${book.toPage}", style = AppText.caption, color = colors.muted)
                    }
                }
            }
            ui.tomorrowMissingBook?.let {
                Text("Page count needed for $it. Add it in Settings → Subjects.", style = AppText.caption, color = colors.bad)
            }
        }
    }
}

@Composable
private fun RecommendationLine(label: String, target: DayTarget, note: String?) {
    val colors = LocalAppColors.current
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.titleSmall)
        when (target) {
            is DayTarget.Reading -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    GroupBadge(target.group)
                    Text(
                        "${formatFigure(target.pages, 0)} pages",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        modifier = Modifier.padding(start = 8.dp)
                    )
                }
            }
            is DayTarget.MockDay -> Text("Mock exam · no reading target", style = MaterialTheme.typography.bodyMedium)
            is DayTarget.Buffer -> Text("0 pages · Group ${target.group.name} is complete", style = MaterialTheme.typography.bodyMedium)
            is DayTarget.Overrun -> Text("${target.pagesMissing} pages overdue in Group ${target.group.name}", style = MaterialTheme.typography.bodyMedium, color = colors.bad)
            DayTarget.Outside -> Text("No recommendation outside this round", style = MaterialTheme.typography.bodyMedium, color = colors.muted)
        }
        if (note != null) {
            Text(note, style = AppText.caption, color = colors.muted)
        }
    }
}

@Composable
private fun Hero(ui: TodayUi.Ready, onLogBook: (BookReadingRange) -> Unit) {
    val colors = LocalAppColors.current
    when (val t = ui.target) {
        is DayTarget.Reading -> AppCard(containerColor = groupTintColor(t.group)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                GroupBadge(t.group)
                Box(Modifier.weight(1f))
                Text("Day ${ui.dayNumber}", style = AppText.caption, color = colors.muted)
                val paceStatus = when {
                    ui.ahead >= 1.0 -> "+${formatFigure(ui.ahead, 0)} ahead"
                    ui.ahead <= -1.0 -> "${formatFigure(ui.ahead, 0)} behind"
                    else -> "On plan"
                }
                Text(paceStatus, style = AppText.caption.copy(fontWeight = FontWeight.Bold), color = when {
                    ui.ahead >= 1.0 -> colors.ok
                    ui.ahead <= -1.0 -> colors.bad
                    else -> colors.text
                })
                ProgressRing(
                    progress = if (t.pages > 0) (ui.todayPages.toDouble() / t.pages).toFloat().coerceIn(0f, 1f) else 0f,
                    diameter = 48.dp,
                    strokeWidth = 5.dp,
                    color = colors.brand,
                    modifier = Modifier.padding(start = 10.dp),
                    contentDescription = "Today's reading progress: ${ui.todayPages} of ${t.pages} pages"
                ) {
                    Text(
                        "${if (t.pages > 0) ((ui.todayPages.toDouble() / t.pages) * 100).toInt().coerceIn(0, 100) else 0}%",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = colors.text
                    )
                }
            }
            AnimatedBigNumber(
                value = t.pages,
                modifier = Modifier.fillMaxWidth(),
                caption = "pages to read today",
                fontSize = 52.sp
            )
            if (ui.todayBooks.isNotEmpty() || ui.todayMissingBook != null) {
                HorizontalDivider(modifier = Modifier.padding(top = 2.dp), color = colors.outline.copy(alpha = 0.75f))
                SectionHeader("Today's suggested reading · tap to log")
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ui.todayBooks.forEach { book ->
                        Row(
                            Modifier.fillMaxWidth().clickable { onLogBook(book) },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            GroupBadge(book.group)
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(book.subject, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                                Text("Suggested pages ${book.fromPage}–${book.toPage}", style = AppText.caption, color = colors.muted)
                            }
                            Text("Log", style = AppText.caption.copy(fontWeight = FontWeight.Bold), color = colors.brand)
                        }
                    }
                    if (ui.todayMissingBook != null) {
                        Text("Page count needed for ${ui.todayMissingBook}. Add it in Settings → Subjects.", style = AppText.caption, color = colors.bad)
                    }
                }
            }

        }
        is DayTarget.MockDay -> AppCard {
            Text("Mock exam day", style = MaterialTheme.typography.titleLarge)
            Text("Mock ${t.n}: no reading target today.", style = MaterialTheme.typography.bodyMedium)
            val e = ui.mockExam
            if (e != null) {
                val inst = if (e.institute == Institute.KAMRAN) "Kamran" else "Medmoshaver"
                Text(
                    "$inst \u00B7 ${e.questions} questions",
                    style = MaterialTheme.typography.titleSmall
                )
                Text(
                    e.subjects,
                    style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Content)
                )
            } else {
                Text("No exam is listed for this date.", style = AppText.caption, color = colors.muted)
            }
            Text("Half sheet review / half exam + analysis", style = AppText.caption, color = colors.muted)
        }
        is DayTarget.Buffer -> AppCard(containerColor = groupTintColor(t.group)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                GroupBadge(t.group)
                Box(Modifier.weight(1f))
                Text("Day ${ui.dayNumber}", style = AppText.caption, color = colors.muted)
            }
            AnimatedBigNumber(
                value = t.daysLeft.toDouble(),
                modifier = Modifier.fillMaxWidth(),
                caption = "Buffer: ${t.daysLeft} days",
                color = colors.ok,
                fontSize = 72.sp
            )
            Text(
                "Group ${t.group.name} is finished early. Use the time for review.",
                style = MaterialTheme.typography.bodyMedium
            )
        }
        is DayTarget.Overrun -> AppCard(containerColor = colors.bad.copy(alpha = 0.12f)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                GroupBadge(t.group)
                Box(Modifier.weight(1f))
                Text(
                    "OVERRUN",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = colors.bad
                )
            }
            AnimatedBigNumber(
                value = t.pagesMissing.toDouble(),
                modifier = Modifier.fillMaxWidth(),
                caption = "pages missing",
                color = colors.bad,
                fontSize = 72.sp
            )
            Text(
                "The remaining workload exceeds the group's available reading time. Review the schedule or use a catch-up plan.",
                style = MaterialTheme.typography.bodyMedium
            )
            val remainingDays = ui.groups.firstOrNull { it.group == t.group }?.daysLeft ?: 0
            if (remainingDays > 0) {
                Text(
                    "Catch-up pace: ${formatFigure(t.pagesMissing.toDouble() / remainingDays, 0)} pages/day across $remainingDays remaining reading days.",
                    style = AppText.caption.copy(fontWeight = FontWeight.Bold),
                    color = colors.bad
                )
            }
        }
        DayTarget.Outside -> AppCard {
            Text("No reading target today", style = MaterialTheme.typography.titleLarge)
            Text(
                ui.outsideNote ?: "Today is outside the pace round.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.muted
            )
        }
    }
}

private fun sampleReady(target: DayTarget): TodayUi.Ready = TodayUi.Ready(
    today = LocalDate.of(2026, 1, 5),
    dayNumber = 5,
    title = "Sample day",
    subtitle = "Example schedule · preview only",
    banner = com.studytracker.residency.ui.common.BannerInfo(
        "Example data",
        listOf("Example data used only for the screen preview"),
        com.studytracker.residency.ui.components.StatusKind.Info
    ),
    target = target,
    tomorrowTarget = target,
    outsideNote = null,
    groups = listOf(
        GroupState(GroupId.A, 300, 120, 180, 2, 60.0, 0, 0),
        GroupState(GroupId.B, 500, 0, 500, 5, 100.0, 0, 0),
        GroupState(GroupId.C, 200, 0, 200, 2, 100.0, 0, 0)
    ),
    mockExam = null,
    yesterday = Yesterday(60, 10.0, false),
    todayPages = 15,
    blockMinutes = 30
)

@Preview(showBackground = true, heightDp = 900)
@Composable
private fun TodayPreviewLight() {
    PreviewBox(ThemeMode.LIGHT) {
        Box(Modifier.height(860.dp)) {
            TodayContent(sampleReady(DayTarget.Reading(GroupId.A, 60.0, 5.0, 180, 2)), {}, {})
        }
    }
}

@Preview(showBackground = true, heightDp = 900)
@Composable
private fun TodayPreviewDark() {
    PreviewBox(ThemeMode.DARK) {
        Box(Modifier.height(860.dp)) {
            TodayContent(sampleReady(DayTarget.Overrun(GroupId.A, 40)), {}, {})
        }
    }
}
