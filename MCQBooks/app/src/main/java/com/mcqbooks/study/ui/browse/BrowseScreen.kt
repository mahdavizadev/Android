package com.mcqbooks.study.ui.browse

import com.mcqbooks.study.ui.common.McqTopBar
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.size.Dimension
import coil3.size.Size
import com.mcqbooks.study.McqApp
import com.mcqbooks.study.R
import com.mcqbooks.study.data.db.QuestionEntity
import com.mcqbooks.study.ui.book.BookViewModel
import com.mcqbooks.study.ui.common.BackButton
import com.mcqbooks.study.ui.study.rememberThump
import com.mcqbooks.study.ui.study.rememberTick
import com.mcqbooks.study.ui.theme.Dimens
import java.io.File
import kotlinx.coroutines.launch

/**
 * Thumbnails of one chapter. Tap a thumbnail to study from there; tap its star to (un)star.
 * Long-press selects; with a selection, tapping selects more and the bin removes them (with Undo).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowseScreen(
    viewModel: BookViewModel,
    bookId: Long,
    chapter: Int,
    onStudy: (String) -> Unit,
    onBack: () -> Unit,
) {
    LaunchedEffect(bookId) { viewModel.open(bookId) }
    val loaded by viewModel.data.collectAsStateWithLifecycle()
    val hapticsOn by viewModel.haptics.collectAsStateWithLifecycle()
    val tick = rememberTick(hapticsOn)
    val thump = rememberThump(hapticsOn)
    val context = LocalContext.current
    val app = context.applicationContext as McqApp
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    val data = loaded?.takeIf { it.bookId == bookId }
    // Removed questions are not shown here (they can be restored from the chapter manager).
    val questions = remember(data) {
        data?.questions.orEmpty().filter { it.chapter == chapter && !it.removed }
    }
    var selected by remember { mutableStateOf(emptySet<String>()) }
    val selecting = selected.isNotEmpty()

    // Forget selected questions that disappeared (removed elsewhere).
    LaunchedEffect(questions) {
        val ids = questions.map { it.questionId }.toSet()
        if (selected.any { it !in ids }) selected = selected.filter { it in ids }.toSet()
    }
    BackHandler(enabled = selecting) { selected = emptySet() }

    // A little wider than a cell, so thumbnails stay sharp without large bitmaps.
    val decodeWidth = with(LocalDensity.current) { 170.dp.roundToPx() }

    fun removeSelected() {
        val ids = selected.toList()
        if (ids.isEmpty()) return
        selected = emptySet()
        thump()
        scope.launch {
            ids.forEach { app.library.setRemoved(bookId, it, true) }
            snackbar.currentSnackbarData?.dismiss()
            val result = snackbar.showSnackbar(
                message = context.getString(R.string.study_removed_count, ids.size),
                actionLabel = context.getString(R.string.study_undo),
                duration = SnackbarDuration.Long,
            )
            if (result == SnackbarResult.ActionPerformed) {
                ids.forEach { app.library.setRemoved(bookId, it, false) }
            }
        }
    }

    Scaffold(
        topBar = {
            if (selecting) {
                McqTopBar(
                    navigationIcon = {
                        IconButton(onClick = { selected = emptySet() }) {
                            Icon(
                                painter = painterResource(R.drawable.ic_study_close),
                                contentDescription = stringResource(R.string.study_clear_selection),
                            )
                        }
                    },
                    title = {
                        Text(
                            text = stringResource(R.string.study_selected_count, selected.size),
                            style = MaterialTheme.typography.titleMedium,
                        )
                    },
                    actions = {
                        IconButton(onClick = { removeSelected() }) {
                            Icon(
                                painter = painterResource(R.drawable.ic_study_delete),
                                contentDescription = stringResource(R.string.study_remove_selected),
                            )
                        }
                    },
                )
            } else {
                McqTopBar(
                    navigationIcon = { BackButton(onBack) },
                    title = {
                        Column {
                            Text(
                                text = stringResource(R.string.chapter, chapter),
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                text = data?.name.orEmpty(),
                                style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Content),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    },
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { innerPadding ->
        if (data == null) return@Scaffold
        if (questions.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(Dimens.lg),
                contentAlignment = Alignment.Center,
            ) { Text(stringResource(R.string.empty_chapter), textAlign = TextAlign.Center) }
            return@Scaffold
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 150.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(Dimens.md),
            horizontalArrangement = Arrangement.spacedBy(Dimens.sm + 4.dp),
            verticalArrangement = Arrangement.spacedBy(Dimens.sm + 4.dp),
        ) {
            item(key = "hero", span = { GridItemSpan(maxLineSpan) }) {
                Hero(
                    count = questions.size,
                    starred = questions.count { it.starred },
                    seen = questions.count { it.seen },
                )
            }
            items(questions, key = { it.questionId }) { question ->
                val isSelected = question.questionId in selected
                QuestionCell(
                    question = question,
                    bookDir = data.bookDir,
                    decodeWidth = decodeWidth,
                    selecting = selecting,
                    selected = isSelected,
                    onClick = {
                        if (selecting) {
                            tick()
                            selected = if (isSelected) selected - question.questionId else selected + question.questionId
                        } else {
                            viewModel.openAt(bookId, chapter, question.questionId, onStudy)
                        }
                    },
                    onLongClick = {
                        thump()
                        selected = selected + question.questionId
                    },
                    onToggleStar = {
                        thump()
                        viewModel.setStarred(bookId, question.questionId, !question.starred)
                    },
                    modifier = Modifier.animateItem(),
                )
            }
        }
    }
}

/** The one big element of the screen: how many questions this chapter holds. */
@Composable
private fun Hero(count: Int, starred: Int, seen: Int) {
    Surface(
        shape = RoundedCornerShape(Dimens.corner),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(horizontal = Dimens.lg, vertical = Dimens.md)) {
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(Dimens.sm)) {
                AnimatedContent(
                    targetState = count,
                    transitionSpec = { fadeIn(spring()) togetherWith fadeOut(spring()) },
                    label = "count",
                ) { value ->
                    Text(
                        text = value.toString(),
                        style = MaterialTheme.typography.displayMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Text(
                    text = stringResource(R.string.study_browse_count_label),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = Dimens.sm),
                )
            }
            Text(
                text = stringResource(R.string.study_browse_summary, starred, seen),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun QuestionCell(
    question: QuestionEntity,
    bookDir: File,
    decodeWidth: Int,
    selecting: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onToggleStar: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(Dimens.cornerSm)
    val starred = question.starred
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(176.dp)
            .clip(shape)
            // Book images always sit on white, also in dark mode.
            .background(Color.White)
            .border(
                width = if (selected) 3.dp else 1.dp,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                shape = shape,
            )
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
                onLongClickLabel = stringResource(R.string.study_select_hint),
            ),
    ) {
        Thumbnail(file = question.imagePath?.let { File(bookDir, it) }, decodeWidth = decodeWidth)

        // Numbered badge; a check mark says "seen" in words as well as shape.
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f),
            shape = CircleShape,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(Dimens.sm),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = Dimens.sm + 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = if (question.number > 0) question.number.toString() else "·",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                if (question.seen) {
                    Icon(
                        painter = painterResource(R.drawable.ic_study_check),
                        contentDescription = stringResource(R.string.study_seen),
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        if (selecting) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(Dimens.sm)
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(
                        if (selected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f)
                        },
                    )
                    .border(
                        width = 2.dp,
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                        shape = CircleShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) {
                    Icon(
                        painter = painterResource(R.drawable.ic_study_check),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onPrimary,
                    )
                }
            }
        } else {
            val label = stringResource(if (starred) R.string.unstar else R.string.star)
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(48.dp)
                    .semantics { contentDescription = label }
                    .clickable(onClick = onToggleStar),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f),
                    shape = CircleShape,
                    modifier = Modifier.size(34.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            painter = painterResource(
                                if (starred) R.drawable.ic_study_star_filled else R.drawable.ic_study_star_outline,
                            ),
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                            tint = if (starred) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
    }
}

/** The top of the question image, decoded small. A missing file shows a placeholder. */
@Composable
private fun Thumbnail(file: File?, decodeWidth: Int) {
    val context = LocalContext.current
    var failed by remember(file) { mutableStateOf(false) }

    if (file == null || !file.isFile || failed) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = stringResource(R.string.missing_image),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center,
            )
        }
        return
    }

    val request = remember(file, decodeWidth) {
        ImageRequest.Builder(context)
            .data(file)
            .size(Size(Dimension(decodeWidth), Dimension.Undefined))
            .memoryCacheKey("${file.path}:${file.lastModified()}:t$decodeWidth")
            .build()
    }
    AsyncImage(
        model = request,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        alignment = Alignment.TopCenter,
        onError = { failed = true },
        modifier = Modifier.fillMaxSize(),
    )
}
