package com.studytracker.residency.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.studytracker.residency.domain.GroupId
import com.studytracker.residency.domain.ThemeMode
import com.studytracker.residency.ui.theme.LocalAppColors
import com.studytracker.residency.ui.theme.appTween
import com.studytracker.residency.ui.theme.groupColor

/** A thin rounded progress bar (0f..1f) that animates changes over 250 ms. */
@Composable
fun ThinProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    trackColor: Color = Color.Unspecified,
    height: Dp = 6.dp,
    contentDescription: String? = null
) {
    val colors = LocalAppColors.current
    val target = if (progress.isNaN()) 0f else progress.coerceIn(0f, 1f)
    val animated by animateFloatAsState(
        targetValue = target,
        animationSpec = appTween(),
        label = "thinProgress"
    )
    val description = contentDescription
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(height / 2))
            .background(if (trackColor == Color.Unspecified) colors.surfaceAlt else trackColor)
            .semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(target, 0f..1f)
                if (description != null) this.contentDescription = description
            }
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(animated)
                .background(if (color == Color.Unspecified) colors.text else color)
        )
    }
}

@Composable
private fun ThinProgressBarSample() {
    ThinProgressBar(progress = 0.62f, color = groupColor(GroupId.A), contentDescription = "Group A 62%")
    ThinProgressBar(progress = 0.25f, color = groupColor(GroupId.B), contentDescription = "Group B 25%")
    ThinProgressBar(progress = 1f, color = LocalAppColors.current.ok, contentDescription = "Done")
}

@Preview(name = "ThinProgressBar light")
@Composable
private fun ThinProgressBarPreviewLight() = PreviewBox(ThemeMode.LIGHT) { ThinProgressBarSample() }

@Preview(name = "ThinProgressBar dark")
@Composable
private fun ThinProgressBarPreviewDark() = PreviewBox(ThemeMode.DARK) { ThinProgressBarSample() }
