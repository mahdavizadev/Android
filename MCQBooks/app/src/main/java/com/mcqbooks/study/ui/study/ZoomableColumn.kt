package com.mcqbooks.study.ui.study

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

private const val MAX_SCALE = 5f
private const val DOUBLE_TAP_SCALE = 2.5f

/**
 * A column as wide as the screen that scrolls vertically, with pinch and double-tap zoom.
 * Zooming makes the column wider, so normal scrolling (with fling) does the panning.
 * A single tap calls [onTap].
 */
@Composable
fun ZoomableColumn(
    scale: MutableFloatState,
    vertical: ScrollState,
    horizontal: ScrollState,
    modifier: Modifier = Modifier,
    onTap: () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    val scope = rememberCoroutineScope()
    val currentOnTap by rememberUpdatedState(onTap)
    // Left-to-right so that scroll position 0 is always the left edge in the math below.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        BoxWithConstraints(
            modifier = modifier
                .fillMaxSize()
                .pointerInput(scale, vertical, horizontal) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        var pinching = false
                        var x = 0f
                        var y = 0f
                        do {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            if (event.changes.count { it.pressed } >= 2) {
                                if (!pinching) {
                                    pinching = true
                                    x = horizontal.value.toFloat()
                                    y = vertical.value.toFloat()
                                }
                                val focus = event.calculateCentroid()
                                if (focus.isSpecified) {
                                    val old = scale.floatValue
                                    val new = (old * event.calculateZoom()).coerceIn(1f, MAX_SCALE)
                                    val pan = event.calculatePan()
                                    x = ((x + focus.x) * new / old - focus.x - pan.x).coerceAtLeast(0f)
                                    y = ((y + focus.y) * new / old - focus.y - pan.y).coerceAtLeast(0f)
                                    scale.floatValue = new
                                    horizontal.dispatchRawDelta(x - horizontal.value)
                                    vertical.dispatchRawDelta(y - vertical.value)
                                }
                            }
                            // Once a pinch starts, nothing else may react to this gesture.
                            if (pinching) event.changes.forEach { it.consume() }
                        } while (event.changes.any { it.pressed })
                    }
                }
                .pointerInput(scale, vertical, horizontal) {
                    detectTapGestures(
                        onTap = { currentOnTap() },
                        onDoubleTap = { tap ->
                            val old = scale.floatValue
                            val new = if (old > 1f) 1f else DOUBLE_TAP_SCALE
                            val x = (horizontal.value + tap.x) * new / old - tap.x
                            val y = (vertical.value + tap.y) * new / old - tap.y
                            scale.floatValue = new
                            scope.launch {
                                // Wait for the new size to be laid out before scrolling.
                                withFrameNanos { }
                                withFrameNanos { }
                                horizontal.scrollTo(x.roundToInt().coerceAtLeast(0))
                                vertical.scrollTo(y.roundToInt().coerceAtLeast(0))
                            }
                        },
                    )
                },
        ) {
            val viewportWidth = maxWidth
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(vertical)
                    .horizontalScroll(horizontal, enabled = scale.floatValue > 1f),
            ) {
                Column(
                    modifier = Modifier.width(viewportWidth * scale.floatValue),
                    content = content,
                )
            }
        }
    }
}
