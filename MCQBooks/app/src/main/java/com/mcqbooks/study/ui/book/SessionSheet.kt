package com.mcqbooks.study.ui.book

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mcqbooks.study.R
import com.mcqbooks.study.data.db.QuestionEntity
import com.mcqbooks.study.data.session.Parity
import com.mcqbooks.study.data.session.SessionOptions
import com.mcqbooks.study.data.session.StarHistoryFilter
import com.mcqbooks.study.data.session.StarHistorySort
import com.mcqbooks.study.data.session.filterAndSortByStarHistory
import com.mcqbooks.study.data.session.chaptersToText
import com.mcqbooks.study.data.session.matchingQuestions
import com.mcqbooks.study.ui.common.SwitchRow
import com.mcqbooks.study.ui.common.rememberAnimatedInt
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
    var optionsKey by rememberSaveable(chaptersToText(chapters)) { mutableStateOf<String?>(null) }
    LaunchedEffect(chapters) {
        if (optionsKey == null) optionsKey = viewModel.lastOptions(bookId, chapters).key()
    }
    val key = optionsKey ?: return
    val options = SessionOptions.fromKey(key)

    var saved by remember { mutableStateOf<SavedSession?>(null) }
    var roundCoverage by remember { mutableStateOf<RoundCoverageState?>(null) }
    var starEvents by remember { mutableStateOf(emptyList<com.mcqbooks.study.data.db.StarEventEntity>()) }
    var showMore by rememberSaveable { mutableStateOf(false) }
    val count = remember(questions, key, roundCoverage, starEvents) {
        val coverage = roundCoverage
        if (coverage == null) 0 else filterAndSortByStarHistory(
            matchingQuestions(questions, options), starEvents, options.starHistoryFilter,
            options.starHistoryRound, options.starHistorySort,
        ).count { it.questionId in coverage.selectedIds && it.questionId !in coverage.visitedIds }
    }
    val shownCount = rememberAnimatedInt(count)
    LaunchedEffect(key) {
        saved = null
        roundCoverage = null
        starEvents = viewModel.starEvents(bookId)
        saved = viewModel.savedSession(bookId, options)
        roundCoverage = viewModel.roundCoverage(bookId, options.roundNumber)
    }

    fun change(new: SessionOptions) {
        optionsKey = new.key()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 760.dp),
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(start = Dimens.lg, end = Dimens.lg, top = Dimens.xs),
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

            // The hero of the sheet: how many questions this session will contain.
            Text(
                text = shownCount.toString(),
                style = MaterialTheme.typography.displayMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = stringResource(R.string.ui_matching_label),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            roundCoverage?.let { coverage ->
                Text("Round ${coverage.roundNumber} · ${coverage.visited}/${coverage.selected} studied", style = MaterialTheme.typography.titleSmall)
                if (coverage.chapters.any { it.selected > 0 }) {
                    OutlinedButton(
                        onClick = { showMore = !showMore },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 40.dp),
                    ) {
                        Text(if (showMore) "Show less" else "Show more")
                    }
                    if (showMore) {
                        coverage.chapters.forEach { chapter ->
                            if (chapter.selected > 0) {
                                Text(
                                    "Chapter ${chapter.chapter}: ${chapter.visited}/${chapter.selected} · ${chapter.total} total",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            Text(
                stringResource(R.string.questions_label),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(top = Dimens.sm),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(Dimens.sm)) {
                listOf(1, 2, 3, 4).forEach { n ->
                    val label = when (n) {
                        1 -> "All"
                        else -> "1:$n"
                    }
                    FilterChip(
                        selected = options.stride == n,
                        onClick = {
                            change(options.copy(
                                stride = n,
                                residue = 0,
                                parity = if (n == 1) Parity.ALL else Parity.EVEN,
                            ))
                        },
                        label = { Text(label) },
                    )
                }
            }

            if (options.stride > 1) {
                Text("Which group", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(Dimens.sm)) {
                    (0 until options.stride).forEach { r ->
                        val label = when {
                            options.stride == 2 && r == 1 -> "Odd"
                            options.stride == 2 && r == 0 -> "Even"
                            else -> "${r + 1}/${options.stride}"
                        }
                        FilterChip(
                            selected = options.residue == r,
                            onClick = {
                                change(options.copy(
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
                change(options.copy(starredOnly = it))
            }
            Text("Historical star filter", style = MaterialTheme.typography.titleSmall)
            val starFilters = listOf(
                StarHistoryFilter.ALL to "All",
                StarHistoryFilter.CURRENTLY_STARRED to "Current",
                StarHistoryFilter.EVER_STARRED to "Ever",
                StarHistoryFilter.NEVER_STARRED to "Never",
                StarHistoryFilter.ALL_STARS_REMOVED to "Removed",
                StarHistoryFilter.REPEATEDLY_STARRED to "Repeated",
                StarHistoryFilter.STARRED_IN_ROUND to "In round",
                StarHistoryFilter.STARRED_THROUGH_NOT_AFTER to "Up to round only",
            )
            starFilters.chunked(2).forEach { group ->
                Row(horizontalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                    group.forEach { (filter, label) ->
                        FilterChip(
                            selected = options.starHistoryFilter == filter,
                            onClick = { change(options.copy(starHistoryFilter = filter)) },
                            label = { Text(label) },
                        )
                    }
                }
            }
            if (options.starHistoryFilter == StarHistoryFilter.STARRED_IN_ROUND ||
                options.starHistoryFilter == StarHistoryFilter.STARRED_THROUGH_NOT_AFTER) {
                Row(horizontalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                    (1..maxOf(6, options.roundNumber)).forEach { round ->
                        FilterChip(
                            selected = options.starHistoryRound == round,
                            onClick = { change(options.copy(starHistoryRound = round)) },
                            label = { Text("R$round") },
                        )
                    }
                }
            }
            Text("Sort by star history", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                listOf(
                    StarHistorySort.BOOK_ORDER to "Book order",
                    StarHistorySort.STAR_COUNT_ASC to "Fewest stars",
                    StarHistorySort.STAR_COUNT_DESC to "Most stars",
                ).forEach { (sort, label) ->
                    FilterChip(selected = options.starHistorySort == sort,
                        onClick = { change(options.copy(starHistorySort = sort)) }, label = { Text(label) })
                }
            }
            SwitchRow(stringResource(R.string.unseen_only), options.unseenOnly) {
                change(options.copy(unseenOnly = it))
            }

            Text(stringResource(R.string.order_label), style = MaterialTheme.typography.titleSmall)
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

            }
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = Dimens.lg, end = Dimens.lg, top = Dimens.sm, bottom = Dimens.lg),
                    verticalArrangement = Arrangement.spacedBy(Dimens.xs),
                ) {
                    val resume = saved
                    val buttonModifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                    val buttonShape = RoundedCornerShape(Dimens.cornerSm)
                    if (resume == null) {
                        Button(
                            onClick = { viewModel.start(bookId, options, onStudy) },
                            enabled = count > 0,
                            shape = buttonShape,
                            modifier = buttonModifier,
                        ) { Text(stringResource(R.string.start), style = MaterialTheme.typography.titleMedium) }
                    } else {
                        // Resuming keeps the saved list and order, even if filters now match differently.
                        Button(
                            onClick = { onStudy(key) },
                            shape = buttonShape,
                            modifier = buttonModifier,
                        ) {
                            Text(
                                stringResource(R.string.resume_at, resume.position, resume.size),
                                style = MaterialTheme.typography.titleMedium,
                            )
                        }
                        OutlinedButton(
                            onClick = { viewModel.start(bookId, options, onStudy) },
                            enabled = count > 0,
                            shape = buttonShape,
                            modifier = buttonModifier,
                        ) { Text(stringResource(R.string.start_over)) }
                    }
                }
            }
        }
    }
}
