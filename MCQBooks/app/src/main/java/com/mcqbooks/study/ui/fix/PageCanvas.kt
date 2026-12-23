package com.mcqbooks.study.ui.fix

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.mcqbooks.study.data.repo.NormBox
import com.mcqbooks.study.data.repo.QuestionRow
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private const val MAX_ZOOM = 8f

/** Box colours drawn on the (white) page. Always paired with a text or a dash so colour is never alone. */
internal val BoxNormalColor = Color(0xFF1E9E5A)
internal val BoxFlaggedColor = Color(0xFFE59A00)
internal val BoxRemovedColor = Color(0xFFD6334D)

/** A box is big enough to be a question (not an accidental tap). */
internal fun NormBox.isUsable(): Boolean = (x1 - x0) >= 0.03f && (y1 - y0) >= 0.01f

/** Zoom, pan and the mapping between page fractions and screen pixels. */
@Stable
internal class PageViewState {
    var scale by mutableFloatStateOf(1f)
    var pan by mutableStateOf(Offset.Zero)
    var viewSize by mutableStateOf(Size.Zero)
    var aspect by mutableFloatStateOf(0.7f)

    /** The page size at zoom 1: the whole page fits inside the view. */
    fun fit(): Size {
        val vw = viewSize.width
        val vh = viewSize.height
        if (vw <= 0f || vh <= 0f) return Size.Zero
        return if (vw / vh < aspect) Size(vw, vw / aspect) else Size(vh * aspect, vh)
    }

    fun pageRect(): Rect {
        val f = fit()
        val dw = f.width * scale
        val dh = f.height * scale
        val left = (viewSize.width - dw) / 2f + pan.x
        val top = (viewSize.height - dh) / 2f + pan.y
        return Rect(left, top, left + dw, top + dh)
    }

    private fun clampPan(p: Offset, s: Float): Offset {
        val f = fit()
        val maxX = max(0f, (f.width * s - viewSize.width) / 2f)
        val maxY = max(0f, (f.height * s - viewSize.height) / 2f)
        return Offset(p.x.coerceIn(-maxX, maxX), p.y.coerceIn(-maxY, maxY))
    }

    fun panBy(delta: Offset) {
        pan = clampPan(pan + delta, scale)
    }

    fun zoomBy(zoom: Float, focus: Offset, panDelta: Offset) {
        val old = scale
        val new = (old * zoom).coerceIn(1f, MAX_ZOOM)
        val center = Offset(viewSize.width / 2f, viewSize.height / 2f)
        val rel = focus - center
        val next = rel - (rel - pan) * (new / old) + panDelta
        scale = new
        pan = clampPan(next, new)
    }

    fun toFraction(p: Offset): Offset {
        val r = pageRect()
        if (r.width <= 0f || r.height <= 0f) return Offset.Zero
        return Offset((p.x - r.left) / r.width, (p.y - r.top) / r.height)
    }

    fun toView(f: Offset): Offset {
        val r = pageRect()
        return Offset(r.left + f.x * r.width, r.top + f.y * r.height)
    }
}

private enum class Grab { PAN, NEW, MOVE, CORNER }

private fun boxOf(a: Offset, b: Offset): NormBox = NormBox(
    min(a.x, b.x).coerceIn(0f, 1f),
    min(a.y, b.y).coerceIn(0f, 1f),
    max(a.x, b.x).coerceIn(0f, 1f),
    max(a.y, b.y).coerceIn(0f, 1f),
)

private fun cornerPoints(b: NormBox): List<Offset> =
    listOf(Offset(b.x0, b.y0), Offset(b.x1, b.y0), Offset(b.x0, b.y1), Offset(b.x1, b.y1))

/** Index (0 top-left, 1 top-right, 2 bottom-left, 3 bottom-right) of the corner within [radius] pixels, or -1. */
private fun nearestCorner(state: PageViewState, b: NormBox, p: Offset, radius: Float): Int {
    var best = -1
    var bestDistance = radius
    cornerPoints(b).forEachIndexed { i, f ->
        val d = (state.toView(f) - p).getDistance()
        if (d <= bestDistance) {
            bestDistance = d
            best = i
        }
    }
    return best
}

/**
 * The page picture with the question boxes on top. Browsing: one finger pans, two fingers zoom.
 * Editing ([editable]): one finger drags a rectangle (or its corners, or moves it); two fingers still zoom and pan.
 */
@Composable
internal fun PageCanvas(
    state: PageViewState,
    bitmap: ImageBitmap?,
    rows: List<QuestionRow>,
    editBox: NormBox?,
    lockedBox: NormBox?,
    editable: Boolean,
    onEditBox: (NormBox) -> Unit,
    modifier: Modifier = Modifier,
) {
    val editBoxState = rememberUpdatedState(editBox)
    val editableState = rememberUpdatedState(editable)
    val onBoxState = rememberUpdatedState(onEditBox)
    SideEffect {
        if (bitmap != null && bitmap.height > 0) state.aspect = bitmap.width.toFloat() / bitmap.height.toFloat()
    }

    Box(
        modifier = modifier
            .clipToBounds()
            .onSizeChanged { state.viewSize = Size(it.width.toFloat(), it.height.toFloat()) }
            .pointerInput(state) {
                val handlePx = 36.dp.toPx()
                val slopPx = 8.dp.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var grab = Grab.PAN
                    var anchor = Offset.Zero
                    var grabOffset = Offset.Zero
                    var startBox: NormBox? = null
                    var startTouch = Offset.Zero
                    if (editableState.value) {
                        val box = editBoxState.value
                        val touch = state.toFraction(down.position)
                        val corner = if (box != null) nearestCorner(state, box, down.position, handlePx) else -1
                        if (box != null && corner >= 0) {
                            val points = cornerPoints(box)
                            grab = Grab.CORNER
                            anchor = points[3 - corner]
                            grabOffset = points[corner] - touch
                        } else if (box != null && touch.x in box.x0..box.x1 && touch.y in box.y0..box.y1) {
                            grab = Grab.MOVE
                            startBox = box
                            startTouch = touch
                        } else {
                            grab = Grab.NEW
                            anchor = touch
                        }
                    }
                    var pinching = false
                    var dragged = Offset.Zero
                    var started = false
                    do {
                        val event = awaitPointerEvent()
                        val pressedCount = event.changes.count { it.pressed }
                        if (pressedCount >= 2) {
                            pinching = true
                            val centroid = event.calculateCentroid()
                            if (centroid.isSpecified) {
                                state.zoomBy(event.calculateZoom(), centroid, event.calculatePan())
                            }
                            event.changes.forEach { it.consume() }
                        } else if (!pinching) {
                            val change = event.changes.firstOrNull { it.id == down.id }
                            if (change != null && change.pressed) {
                                val delta = change.positionChange()
                                when (grab) {
                                    Grab.PAN -> {
                                        if (delta != Offset.Zero) {
                                            state.panBy(delta)
                                            change.consume()
                                        }
                                    }
                                    Grab.NEW -> {
                                        dragged += delta
                                        if (!started && dragged.getDistance() >= slopPx) started = true
                                        if (started) {
                                            onBoxState.value(boxOf(anchor, state.toFraction(change.position)))
                                            change.consume()
                                        }
                                    }
                                    Grab.CORNER -> {
                                        if (delta != Offset.Zero) {
                                            val moving = state.toFraction(change.position) + grabOffset
                                            onBoxState.value(boxOf(anchor, moving))
                                            change.consume()
                                        }
                                    }
                                    Grab.MOVE -> {
                                        val sb = startBox
                                        if (sb != null && delta != Offset.Zero) {
                                            val d = state.toFraction(change.position) - startTouch
                                            val w = sb.x1 - sb.x0
                                            val h = sb.y1 - sb.y0
                                            val nx = (sb.x0 + d.x).coerceIn(0f, 1f - w)
                                            val ny = (sb.y0 + d.y).coerceIn(0f, 1f - h)
                                            onBoxState.value(NormBox(nx, ny, nx + w, ny + h))
                                            change.consume()
                                        }
                                    }
                                }
                            }
                        }
                    } while (event.changes.any { it.pressed })
                }
            },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val r = state.pageRect()
            if (r.width <= 0f || r.height <= 0f) return@Canvas
            if (bitmap != null) {
                drawImage(
                    image = bitmap,
                    dstOffset = IntOffset(r.left.roundToInt(), r.top.roundToInt()),
                    dstSize = IntSize(r.width.roundToInt(), r.height.roundToInt()),
                    filterQuality = FilterQuality.Medium,
                )
            } else {
                drawRect(Color.White, r.topLeft, r.size)
            }

            fun rectOf(b: NormBox): Rect = Rect(
                r.left + b.x0 * r.width,
                r.top + b.y0 * r.height,
                r.left + b.x1 * r.width,
                r.top + b.y1 * r.height,
            )

            val thin = 2.dp.toPx()
            rows.forEach { q ->
                val b = q.box ?: return@forEach
                val color = when {
                    q.removed -> BoxRemovedColor
                    q.flags.isNotEmpty() -> BoxFlaggedColor
                    else -> BoxNormalColor
                }
                val br = rectOf(b)
                drawRect(color.copy(alpha = if (q.removed) 0.07f else 0.14f), br.topLeft, br.size)
                drawRect(
                    color = color,
                    topLeft = br.topLeft,
                    size = br.size,
                    style = Stroke(
                        width = thin,
                        pathEffect = if (q.removed) PathEffect.dashPathEffect(floatArrayOf(14f, 10f)) else null,
                    ),
                )
            }

            if (lockedBox != null) {
                val lr = rectOf(lockedBox)
                drawRect(BoxNormalColor.copy(alpha = 0.10f), lr.topLeft, lr.size)
                drawRect(BoxNormalColor, lr.topLeft, lr.size, style = Stroke(width = thin * 1.5f))
            }

            if (editBox != null) {
                val er = rectOf(editBox)
                drawRect(FixAccent.copy(alpha = 0.16f), er.topLeft, er.size)
                drawRect(FixAccent, er.topLeft, er.size, style = Stroke(width = thin * 1.5f))
                if (editable) {
                    val handle = 9.dp.toPx()
                    listOf(
                        Offset(er.left, er.top),
                        Offset(er.right, er.top),
                        Offset(er.left, er.bottom),
                        Offset(er.right, er.bottom),
                    ).forEach { c ->
                        drawCircle(Color.White, handle, c)
                        drawCircle(FixAccent, handle, c, style = Stroke(width = thin * 1.5f))
                    }
                }
            }
        }

        rows.forEach { q ->
            val b = q.box ?: return@forEach
            val color = when {
                q.removed -> BoxRemovedColor
                q.flags.isNotEmpty() -> BoxFlaggedColor
                else -> BoxNormalColor
            }
            val label = when {
                q.removed -> "×"
                q.flags.isNotEmpty() -> "${q.number} !"
                else -> "${q.number}"
            }
            Text(
                text = label,
                color = Color.White,
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier
                    .offset {
                        val r = state.pageRect()
                        IntOffset(
                            (r.left + b.x0 * r.width).roundToInt(),
                            (r.top + b.y0 * r.height).roundToInt(),
                        )
                    }
                    .background(color, RoundedCornerShape(bottomEnd = 8.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
    }
}
