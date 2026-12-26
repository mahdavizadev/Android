package com.mcqbooks.study.ui.fix

import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import com.mcqbooks.study.R
import com.mcqbooks.study.ui.study.BookImage
import com.mcqbooks.study.ui.theme.Dimens
import java.io.File

/** The app accent, used for the rectangle the user draws. */
internal val FixAccent = Color(0xFFE0405F)

internal fun bookFolder(context: Context, dirName: String): File =
    File(File(context.filesDir, "library"), dirName)

internal fun resolveFile(dir: File?, relative: String?): File? =
    if (dir == null || relative.isNullOrBlank()) null else File(dir, relative)

@Composable
internal fun FixIcon(
    res: Int,
    description: String?,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
) {
    Icon(painter = painterResource(res), contentDescription = description, modifier = modifier, tint = tint)
}

@Composable
internal fun FixIconButton(
    res: Int,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    IconButton(onClick = onClick, modifier = modifier, enabled = enabled) {
        FixIcon(res, description)
    }
}

@Composable
internal fun FixBackButton(onClick: () -> Unit) {
    FixIconButton(R.drawable.ic_fix_back, stringResource(R.string.fix_back), onClick)
}

@Composable
internal fun chapterTitle(chapter: Int): String =
    if (chapter == 0) stringResource(R.string.fix_chapter_zero) else stringResource(R.string.fix_chapter_title, chapter)

@Composable
internal fun fixLetters(): List<String> = listOf(
    stringResource(R.string.fix_letter_1),
    stringResource(R.string.fix_letter_2),
    stringResource(R.string.fix_letter_3),
    stringResource(R.string.fix_letter_4),
)

@Composable
internal fun screenWidthPx(): Int {
    val density = LocalDensity.current
    val widthDp = LocalConfiguration.current.screenWidthDp
    return with(density) { widthDp.dp.roundToPx() }
}

/** A number that rolls when it changes. */
@Composable
internal fun AnimatedCount(
    value: Int,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
) {
    AnimatedContent(
        targetState = value,
        modifier = modifier,
        transitionSpec = {
            if (targetState > initialState) {
                (slideInVertically { it } + fadeIn()) togetherWith (slideOutVertically { -it } + fadeOut())
            } else {
                (slideInVertically { -it } + fadeIn()) togetherWith (slideOutVertically { it } + fadeOut())
            }
        },
        label = "fixCount",
    ) { v ->
        Text(text = v.toString(), style = style, color = color)
    }
}

/** A small pill with optional icon. Clickable when [onClick] is given. */
@Composable
internal fun InfoChip(
    text: String,
    container: Color,
    content: Color,
    modifier: Modifier = Modifier,
    icon: Int? = null,
    onClick: (() -> Unit)? = null,
) {
    val inner: @Composable () -> Unit = {
        Row(
            modifier = Modifier
                .defaultMinSize(minHeight = if (onClick != null) 48.dp else 28.dp)
                .padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (icon != null) FixIcon(icon, null, Modifier.size(16.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge.copy(textDirection = TextDirection.Content),
                maxLines = 1,
            )
        }
    }
    if (onClick == null) {
        Surface(modifier = modifier, shape = CircleShape, color = container, contentColor = content) { inner() }
    } else {
        Surface(onClick = onClick, modifier = modifier, shape = CircleShape, color = container, contentColor = content) {
            inner()
        }
    }
}

/** One answer letter. At least 48dp tall and wide; the selected one also shows a check. */
@Composable
internal fun LetterChip(
    letter: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .semantics { this.selected = selected },
        shape = CircleShape,
        color = if (selected) scheme.primaryContainer else scheme.surfaceContainerHighest,
        contentColor = if (selected) scheme.onPrimaryContainer else scheme.onSurface,
    ) {
        Row(
            modifier = Modifier
                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (selected) {
                FixIcon(R.drawable.ic_fix_check, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
            }
            Text(
                text = letter,
                style = MaterialTheme.typography.titleMedium.copy(textDirection = TextDirection.Content),
            )
        }
    }
}

/** A book image on a white card, as the design asks: images are never tinted or inverted. */
@Composable
internal fun WhiteImage(
    file: File?,
    decodeWidth: Int,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    description: String = "",
) {
    val shape = RoundedCornerShape(Dimens.cornerSm)
    val base = modifier
        .fillMaxWidth()
        .clip(shape)
        .background(Color.White)
    Box(
        modifier = if (onClick != null) base.clickable(onClickLabel = description, onClick = onClick) else base,
    ) {
        BookImage(file = file, decodeWidth = decodeWidth)
    }
}
