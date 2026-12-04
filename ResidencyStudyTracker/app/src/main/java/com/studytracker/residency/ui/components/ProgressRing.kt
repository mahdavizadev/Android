package com.studytracker.residency.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.studytracker.residency.domain.GroupId
import com.studytracker.residency.domain.ThemeMode
import com.studytracker.residency.ui.theme.AppText
import com.studytracker.residency.ui.theme.LocalAppColors
import com.studytracker.residency.ui.theme.appTween
import com.studytracker.residency.ui.theme.groupColor

/**
 * A circular progress ring (0f..1f), starting at 12 o'clock, animated over 250 ms.
 * [content] is drawn in the centre.
 */
@Composable
fun ProgressRing(
    progress: Float,
    modifier: Modifier = Modifier,
    diameter: Dp = 120.dp,
    strokeWidth: Dp = 10.dp,
    color: Color = Color.Unspecified,
    trackColor: Color = Color.Unspecified,
    contentDescription: String? = null,
    content: @Composable BoxScope.() -> Unit = {}
) {
    val colors = LocalAppColors.current
    val target = if (progress.isNaN()) 0f else progress.coerceIn(0f, 1f)
    val animated by animateFloatAsState(
        targetValue = target,
        animationSpec = appTween(),
        label = "progressRing"
    )
    val ringColor = if (color == Color.Unspecified) colors.text else color
    val ringTrack = if (trackColor == Color.Unspecified) colors.surfaceAlt else trackColor
    val description = contentDescription
    Box(
        modifier = modifier
            .size(diameter)
            .semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(target, 0f..1f)
                if (description != null) this.contentDescription = description
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = strokeWidth.toPx()
            val arcSize = Size(this.size.width - stroke, this.size.height - stroke)
            val topLeft = Offset(stroke / 2f, stroke / 2f)
            drawArc(
                color = ringTrack,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke)
            )
            if (animated > 0f) {
                drawArc(
                    color = ringColor,
                    startAngle = -90f,
                    sweepAngle = 360f * animated,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
            }
        }
        content()
    }
}

@Composable
private fun ProgressRingSample() {
    ProgressRing(
        progress = 0.62f,
        color = groupColor(GroupId.A),
        contentDescription = "62 percent done"
    ) {
        Text(
            "62%",
            style = AppText.statValue.copy(color = LocalAppColors.current.text)
        )
    }
}

@Preview(name = "ProgressRing light")
@Composable
private fun ProgressRingPreviewLight() = PreviewBox(ThemeMode.LIGHT) { ProgressRingSample() }

@Preview(name = "ProgressRing dark")
@Composable
private fun ProgressRingPreviewDark() = PreviewBox(ThemeMode.DARK) { ProgressRingSample() }
