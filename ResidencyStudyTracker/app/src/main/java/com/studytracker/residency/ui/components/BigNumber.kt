package com.studytracker.residency.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.studytracker.residency.domain.ThemeMode
import com.studytracker.residency.ui.theme.AppText
import com.studytracker.residency.ui.theme.LocalAppColors
import com.studytracker.residency.ui.theme.appTween
import java.util.Locale
import kotlin.math.abs

/**
 * Formats a number for display with English digits.
 * [decimals] fixed decimals, optional thousands separator, optional leading "+" for positives.
 * Negative zero never shows as "-0".
 */
fun formatFigure(
    value: Double,
    decimals: Int = 0,
    grouping: Boolean = true,
    signed: Boolean = false
): String {
    val scale = Math.pow(10.0, decimals.toDouble())
    val rounded = Math.round(value * scale) / scale
    val v = if (rounded == 0.0) 0.0 else rounded
    val pattern = "%" + (if (grouping) "," else "") + "." + decimals + "f"
    val body = String.format(Locale.US, pattern, abs(v))
    return when {
        v < 0.0 -> "-$body"
        signed && v > 0.0 -> "+$body"
        else -> body
    }
}

/**
 * A large key figure (default 56sp bold, tabular numerals) with an optional muted caption.
 * When [text] changes it cross-fades over 250 ms.
 */
@Composable
fun BigNumber(
    text: String,
    modifier: Modifier = Modifier,
    caption: String? = null,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = 56.sp
) {
    val colors = LocalAppColors.current
    val figureColor = if (color == Color.Unspecified) colors.text else color
    Column(modifier) {
        AnimatedContent(
            targetState = text,
            transitionSpec = { fadeIn(appTween()) togetherWith fadeOut(appTween()) },
            label = "bigNumber"
        ) { value ->
            Text(
                text = value,
                style = AppText.figure(fontSize).copy(color = figureColor),
                maxLines = 1,
                softWrap = false
            )
        }
        if (caption != null) {
            Text(text = caption, style = AppText.caption.copy(color = colors.muted))
        }
    }
}

/**
 * Like [BigNumber] but counts smoothly (250 ms) from the previous value to [value].
 */
@Composable
fun AnimatedBigNumber(
    value: Double,
    modifier: Modifier = Modifier,
    decimals: Int = 0,
    caption: String? = null,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = 56.sp,
    signed: Boolean = false,
    grouping: Boolean = true,
    prefix: String = "",
    suffix: String = ""
) {
    val colors = LocalAppColors.current
    val figureColor = if (color == Color.Unspecified) colors.text else color
    val shown by animateFloatAsState(
        targetValue = value.toFloat(),
        animationSpec = appTween(),
        label = "animatedBigNumber"
    )
    Column(modifier) {
        Text(
            text = prefix + formatFigure(shown.toDouble(), decimals, grouping, signed) + suffix,
            style = AppText.figure(fontSize).copy(color = figureColor),
            maxLines = 1,
            softWrap = false
        )
        if (caption != null) {
            Text(text = caption, style = AppText.caption.copy(color = colors.muted))
        }
    }
}

@Composable
private fun BigNumberSample() {
    BigNumber(text = "205", caption = "pages today")
    AnimatedBigNumber(value = 8049.0, caption = "total pages")
}

@Preview(name = "BigNumber light")
@Composable
private fun BigNumberPreviewLight() = PreviewBox(ThemeMode.LIGHT) { BigNumberSample() }

@Preview(name = "BigNumber dark")
@Composable
private fun BigNumberPreviewDark() = PreviewBox(ThemeMode.DARK) { BigNumberSample() }
