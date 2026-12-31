package com.mcqbooks.study.ui.book

import com.mcqbooks.study.ui.common.McqButton
import com.mcqbooks.study.ui.common.McqOutlinedButton
import com.mcqbooks.study.ui.common.McqTextButton
import com.mcqbooks.study.ui.common.McqBottomSheet
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mcqbooks.study.R
import com.mcqbooks.study.data.db.QuestionEntity
import com.mcqbooks.study.data.db.StarEventEntity
import com.mcqbooks.study.data.session.Parity
import com.mcqbooks.study.data.session.SessionOptions
import com.mcqbooks.study.data.session.StarHistoryFilter
import com.mcqbooks.study.data.session.StarHistorySort
import com.mcqbooks.study.data.session.StudyPick
import com.mcqbooks.study.data.session.allQuestions
import com.mcqbooks.study.data.session.isAll
import com.mcqbooks.study.data.session.keptChoice
import com.mcqbooks.study.data.session.chaptersToText
import com.mcqbooks.study.data.session.coverageOf
import com.mcqbooks.study.data.session.sessionIds
import com.mcqbooks.study.ui.common.SwitchRow
import com.mcqbooks.study.ui.theme.Dimens

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SessionSheet(
    viewModel: BookViewModel,
    bookId: Long,
    questions: List<QuestionEntity>,
    chapters: Set<Int>,
    onDismiss: () -> Unit,
    onStudy: (String) -> Unit,
) {
    val data by viewModel.data.collectAsStateWithLifecycle()
    val current = data?.takeIf { it.bookId == bookId }
    val roundNumber = current?.roundNumber ?: 1
    val doneIds = current?.doneIds.orEmpty()

    var savedKey by rememberSaveable(chaptersToText(chapters)) { mutableStateOf<String?>(null) }
    // Android can give back the choice saved by another chapter's sheet: never use that one.
    val optionsKey = keptChoice(savedKey, chapters)
    var showMore by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(chapters) {
        if (keptChoice(savedKey, chapters) != null) return@LaunchedEffect
        val events = viewModel.starEvents(bookId)
        fun usable(choice: SessionOptions) =
            sessionIds(questions, events, doneIds, choice.copy(roundNumber = roundNumber), seed = 0L).isNotEmpty()

        val base = SessionOptions(chapters = chapters, roundNumber = roundNumber)
        // The last choice, unless it has nothing to show here.
        val chosen = viewModel.lastOptions(bookId, chapters)?.takeIf(::usable)
            ?: listOf(base.copy(pick = StudyPick.STARRED), base.copy(pick = StudyPick.NOT_SEEN))
                .firstOrNull(::usable)
            ?: base.allQuestions()
        showMore = chosen.pick == StudyPick.RANDOM || (chosen.pick == StudyPick.FILTERS && !chosen.isAll)
        savedKey = chosen.key()
    }
    val key = optionsKey ?: return
    val options = SessionOptions.fromKey(key).copy(roundNumber = roundNumber)

    var resume by remember { mutableStateOf<ResumableSession?>(null) }
    var starEvents by remember { mutableStateOf(emptyList<StarEventEntity>()) }
    var showChapters by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(options.key(), doneIds) {
        starEvents = viewModel.starEvents(bookId)
        resume = viewModel.resumableSession(bookId, options)
    }

    // Counts come from the same function that builds the session, so they always agree.
    fun countOf(choice: SessionOptions) = sessionIds(questions, starEvents, doneIds, choice, seed = 0L).size
    val starredCount = remember(questions, doneIds, key) { countOf(options.copy(pick = StudyPick.STARRED)) }
    val notSeenCount = remember(questions, doneIds, key) { countOf(options.copy(pick = StudyPick.NOT_SEEN)) }
    val randomCount = remember(questions, doneIds, key) { countOf(options.copy(pick = StudyPick.RANDOM)) }
    // What "Use these filters" would start. Never the same thing as "All".
    val filtersChoice = options.copy(pick = StudyPick.FILTERS).let { if (it.isAll) it.copy(skipDone = true) else it }
    val filterCount = remember(questions, doneIds, key, starEvents) { countOf(filtersChoice) }
    val allCount = remember(questions, doneIds, key, starEvents) { countOf(options.allQuestions()) }
    val count = when (options.pick) {
        StudyPick.STARRED -> starredCount
        StudyPick.NOT_SEEN -> notSeenCount
        StudyPick.RANDOM -> randomCount
        StudyPick.FILTERS -> if (options.isAll) allCount else filterCount
    }
    val coverage = remember(questions, doneIds) { coverageOf(questions, chapters, doneIds) }

    fun change(new: SessionOptions) {
        savedKey = new.key()
    }
    /** Touching any filter means the next session comes from the filters. */
    fun filter(new: SessionOptions) = change(new.copy(pick = StudyPick.FILTERS))

    /** Opens the questions and forgets this choice, so the next sheet chooses again. */
    fun study(sessionKey: String) {
        savedKey = null
        onStudy(sessionKey)
    }

    McqBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(modifier = Modifier.fillMaxWidth().heightIn(max = 760.dp)) {
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(start = Dimens.lg, end = Dimens.lg, top = Dimens.xs, bottom = Dimens.sm),
                verticalArrangement = Arrangement.spacedBy(Dimens.sm),
            ) {
                Text(
                    text = when {
                        chapters.isEmpty() -> stringResource(R.string.whole_book)
                        chapters.size == 1 && chapters.first() == 0 -> stringResource(R.string.ui_chapter_zero)
                        chapters.size == 1 -> stringResource(R.string.chapter, chapters.first())
                        else -> stringResource(R.string.chapters_list, chapters.sorted().joinToString(", "))
                    },
                    style = MaterialTheme.typography.titleLarge,
                )
                Text(
                    stringResource(R.string.v_round_never_seen_of_starred, (roundNumber).toString(), (coverage.neverSeen).toString(), (coverage.total).toString(), (coverage.starredDone).toString(), (coverage.starred).toString()),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                resume?.let { saved ->
                    // Resuming keeps the saved list and order, even if the choices now match differently.
                    McqOutlinedButton(
                        onClick = { study(saved.key) },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(stringResource(R.string.v_resume, (pickName(saved.options)).toString(), (saved.position).toString(), (saved.size).toString())) }
                }

                Text(stringResource(R.string.t_show_first), style = MaterialTheme.typography.titleSmall)
                ChoiceRow(
                    title = stringResource(R.string.v_all),
                    note = "Every question here",
                    count = allCount,
                    selected = options.isAll,
                ) { change(options.allQuestions()) }
                ChoiceRow(
                    title = stringResource(R.string.v_starred),
                    note = when {
                        coverage.starred == 0 -> "No starred questions"
                        coverage.starredDone >= coverage.starred -> "All done this round. Study all again."
                        else -> "Not answered this round"
                    },
                    count = starredCount,
                    selected = options.pick == StudyPick.STARRED,
                ) { change(options.copy(pick = StudyPick.STARRED)) }
                ChoiceRow(
                    title = stringResource(R.string.v_not_seen),
                    note = "Never answered",
                    count = notSeenCount,
                    selected = options.pick == StudyPick.NOT_SEEN,
                ) { change(options.copy(pick = StudyPick.NOT_SEEN)) }
                Row(horizontalArrangement = Arrangement.spacedBy(Dimens.sm)) {
                    FilterChip(
                        selected = !options.shuffled,
                        onClick = { change(options.copy(shuffled = false)) },
                        label = { Text(stringResource(R.string.in_order)) },
                    )
                    FilterChip(
                        selected = options.shuffled,
                        onClick = { change(options.copy(shuffled = true)) },
                        label = { Text(stringResource(R.string.shuffled)) },
                    )
                }
                McqTextButton(onClick = { showMore = !showMore }) {
                    Text(if (showMore) stringResource(R.string.v_hide_options) else stringResource(R.string.v_more_options))
                }

                if (showMore) {
                    ChoiceRow(
                        title = stringResource(R.string.v_random_1, (options.divisor).toString()),
                        note = "Non-starred, least answered first, per chapter",
                        count = randomCount,
                        selected = options.pick == StudyPick.RANDOM,
                    ) { change(options.copy(pick = StudyPick.RANDOM)) }
                    Row(horizontalArrangement = Arrangement.spacedBy(Dimens.sm)) {
                        (2..4).forEach { n ->
                            FilterChip(
                                selected = options.pick == StudyPick.RANDOM && options.divisor == n,
                                onClick = { change(options.copy(pick = StudyPick.RANDOM, divisor = n)) },
                                label = { Text("1:$n") },
                            )
                        }
                    }
                    val byCount = coverage.nonStarredByCount
                    Text(
                        stringResource(R.string.v_non_starred_answered_0_1, (byCount[0]).toString(), (byCount[1]).toString(), (byCount[2]).toString(), (byCount[3]).toString()),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    ChoiceRow(
                        title = stringResource(R.string.v_use_these_filters),
                        note = if (options.skipDone) "Leaves out what is done this round" else "Includes what is done this round",
                        count = filterCount,
                        selected = options.pick == StudyPick.FILTERS && !options.isAll,
                    ) { change(filtersChoice) }
                    SwitchRow("Leave out done this round", options.skipDone) { filter(options.copy(skipDone = it)) }

                    Text(stringResource(R.string.t_fixed_groups), style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(Dimens.sm)) {
                        (1..4).forEach { n ->
                            FilterChip(
                                selected = options.stride == n,
                                onClick = {
                                    filter(options.copy(stride = n, residue = 0, parity = if (n == 1) Parity.ALL else Parity.EVEN))
                                },
                                label = { Text(if (n == 1) stringResource(R.string.v_all) else "1:$n") },
                            )
                        }
                    }
                    if (options.stride > 1) {
                        Text(stringResource(R.string.t_which_group), style = MaterialTheme.typography.titleSmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(Dimens.sm)) {
                            (0 until options.stride).forEach { r ->
                                val label = when {
                                    options.stride == 2 && r == 1 -> stringResource(R.string.v_odd)
                                    options.stride == 2 && r == 0 -> stringResource(R.string.v_even)
                                    else -> "${r + 1}/${options.stride}"
                                }
                                FilterChip(
                                    selected = options.residue == r,
                                    onClick = {
                                        filter(options.copy(
                                            residue = r,
                                            parity = when {
                                                options.stride != 2 -> Parity.ALL
                                                r == 1 -> Parity.ODD
                                                else -> Parity.EVEN
                                            },
                                        ))
                                    },
                                    label = { Text(label) },
                                )
                            }
                        }
                    }

                    SwitchRow(stringResource(R.string.starred_only), options.starredOnly) {
                        filter(options.copy(starredOnly = it))
                    }
                    SwitchRow(stringResource(R.string.unseen_only), options.unseenOnly) {
                        filter(options.copy(unseenOnly = it))
                    }
                    Text(stringResource(R.string.t_historical_star_filter), style = MaterialTheme.typography.titleSmall)
                    listOf(
                        StarHistoryFilter.ALL to "All",
                        StarHistoryFilter.CURRENTLY_STARRED to "Current",
                        StarHistoryFilter.EVER_STARRED to "Ever",
                        StarHistoryFilter.NEVER_STARRED to "Never",
                        StarHistoryFilter.ALL_STARS_REMOVED to "Removed",
                        StarHistoryFilter.REPEATEDLY_STARRED to "Repeated",
                        StarHistoryFilter.STARRED_IN_ROUND to "In round",
                        StarHistoryFilter.STARRED_THROUGH_NOT_AFTER to "Up to round only",
                    ).chunked(3).forEach { group ->
                        Row(horizontalArrangement = Arrangement.spacedBy(Dimens.sm)) {
                            group.forEach { (choice, label) ->
                                FilterChip(
                                    selected = options.starHistoryFilter == choice,
                                    onClick = { filter(options.copy(starHistoryFilter = choice)) },
                                    label = { Text(label) },
                                )
                            }
                        }
                    }
                    if (options.starHistoryFilter == StarHistoryFilter.STARRED_IN_ROUND ||
                        options.starHistoryFilter == StarHistoryFilter.STARRED_THROUGH_NOT_AFTER
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                            (1..maxOf(6, roundNumber)).forEach { round ->
                                FilterChip(
                                    selected = options.starHistoryRound == round,
                                    onClick = { filter(options.copy(starHistoryRound = round)) },
                                    label = { Text("R$round") },
                                )
                            }
                        }
                    }
                    Text(stringResource(R.string.t_sort_by_star_history), style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                        listOf(
                            StarHistorySort.BOOK_ORDER to "Book order",
                            StarHistorySort.STAR_COUNT_ASC to "Fewest stars",
                            StarHistorySort.STAR_COUNT_DESC to "Most stars",
                        ).forEach { (sort, label) ->
                            FilterChip(
                                selected = options.starHistorySort == sort,
                                onClick = { filter(options.copy(starHistorySort = sort)) },
                                label = { Text(label) },
                            )
                        }
                    }
                    McqTextButton(onClick = { showChapters = !showChapters }) {
                        Text(if (showChapters) stringResource(R.string.v_hide_chapters) else stringResource(R.string.v_by_chapter))
                    }
                    if (showChapters) {
                        questions.filter { chapters.isEmpty() || it.chapter in chapters }.groupBy { it.chapter }.toSortedMap()
                            .forEach { (chapter, rows) ->
                                val done = rows.count { it.questionId in doneIds }
                                Text(
                                    stringResource(R.string.v_chapter_done_this_round, (chapter).toString(), (done).toString(), (rows.size).toString()),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                    }
                }
            }
            Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = Dimens.lg, end = Dimens.lg, top = Dimens.sm, bottom = Dimens.lg),
                    verticalArrangement = Arrangement.spacedBy(Dimens.xs),
                ) {
                    val buttonModifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
                    McqButton(
                        onClick = { viewModel.start(bookId, options, ::study) },
                        enabled = count > 0,
                        modifier = buttonModifier,
                    ) { Text(stringResource(R.string.v_start, (count).toString()), style = MaterialTheme.typography.titleMedium) }
                }
            }
        }
    }
}

private fun pickName(options: SessionOptions): String = when (options.pick) {
    StudyPick.STARRED -> "Starred"
    StudyPick.NOT_SEEN -> "Not seen"
    StudyPick.RANDOM -> "Random 1:${options.divisor}"
    StudyPick.FILTERS -> if (options.isAll) "All" else "last session"
}

@Composable
private fun ChoiceRow(title: String, note: String, count: Int, selected: Boolean, onSelect: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(Dimens.cornerSm),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        border = if (selected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
        modifier = Modifier.fillMaxWidth().selectable(selected = selected, role = Role.RadioButton, onClick = onSelect),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = Dimens.md, vertical = Dimens.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(note, style = MaterialTheme.typography.bodySmall)
            }
            Text(count.toString(), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        }
    }
}
