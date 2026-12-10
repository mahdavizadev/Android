package com.studytracker.residency.pace

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.ViewConfiguration
import android.widget.LinearLayout
import android.widget.TextView
import com.studytracker.residency.domain.CardTimerState
import com.studytracker.residency.domain.PaceState
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * The floating pill. Gestures: drag = move, pinch = resize, tap = collapse/expand,
 * long-press = pause/resume. Everything is drawn with plain views (no Compose in a service window).
 */
class PaceOverlayView(context: Context, scale: Float, collapsed: Boolean, private val batchMode: Boolean) : LinearLayout(context) {
    var onMoved: ((dx: Int, dy: Int) -> Unit)? = null
    var onMoveEnd: (() -> Unit)? = null
    var onScaleChanged: ((Float) -> Unit)? = null
    var onTap: (() -> Unit)? = null
    var onLongPress: (() -> Unit)? = null

    var scaleFactor: Float = scale
        private set
    var collapsed: Boolean = collapsed
        set(v) { field = v; applyLayout() }

    private val timer = TextView(context)
    private val line1 = TextView(context)
    private val bar = BarView(context)
    private val line2 = TextView(context)
    private val bg = GradientDrawable().apply { cornerRadius = 100f }
    private var last: PaceState? = null
    private var errorText: String? = null

    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val scaleDetector = ScaleGestureDetector(context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(d: ScaleGestureDetector): Boolean {
            scaleFactor = (scaleFactor * d.scaleFactor).coerceIn(0.6f, 2.2f)
            applyLayout()
            return true
        }
        override fun onScaleEnd(d: ScaleGestureDetector) { onScaleChanged?.invoke(scaleFactor) }
    })

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        background = bg
        timer.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        timer.gravity = Gravity.CENTER
        for (t in listOf(line1, line2)) { t.gravity = Gravity.CENTER; t.setTextColor(Color.WHITE) }
        timer.setTextColor(Color.WHITE)
        addView(timer)
        addView(line1)
        addView(bar)
        addView(line2)
        applyLayout()
    }

    private fun dp(v: Float): Int = (v * scaleFactor * resources.displayMetrics.density).roundToInt()

    private fun applyLayout() {
        val pad = dp(10f)
        setPadding(pad, dp(6f), pad, dp(8f))
        timer.textSize = 30f * scaleFactor
        line1.textSize = 14f * scaleFactor
        line2.textSize = 11f * scaleFactor
        val expanded = !collapsed
        line1.visibility = if (expanded) VISIBLE else GONE
        bar.visibility = if (expanded) VISIBLE else GONE
        line2.visibility = if (expanded) VISIBLE else GONE
        bar.layoutParams = LayoutParams(dp(150f), dp(6f)).apply { topMargin = dp(3f); bottomMargin = dp(3f) }
        timer.minWidth = dp(if (expanded) 60f else 46f)
        requestLayout()
    }

    /** Used when the size slider in the app changes the scale. */
    fun setScaleExternally(s: Float) { scaleFactor = s.coerceIn(0.6f, 2.2f); applyLayout() }

    fun showError(text: String?) { errorText = text; last?.let { render(it) } ?: renderError() }

    private fun renderError() {
        errorText ?: return
        bg.setColor(0xE6555555.toInt())
        timer.text = "…"
        line1.text = errorText
        line2.text = ""
        bar.update(0f, 0f, Color.GRAY)
    }

    fun render(s: PaceState) {
        last = s
        if (errorText != null && s.answers == 0 && s.completed == 0) { renderError(); return }
        val color = when {
            s.blockFinished -> 0xE61F7962.toInt()
            s.paused || s.autoPaused -> 0xE6555B66.toInt()
            else -> when (s.cardState) {
                CardTimerState.RELAXED -> 0xE61F7962.toInt()
                CardTimerState.TIGHT -> 0xE6B07A1E.toInt()
                CardTimerState.OVER -> 0xE6B05A3A.toInt()
                CardTimerState.MOVE_ON -> 0xE6A84040.toInt()
            }
        }
        bg.setColor(color)
        timer.text = if (batchMode) {
            when {
                s.blockFinished -> "✓"
                s.paused -> "❚❚"
                s.autoPaused -> "☕"
                else -> mmss((s.blockSeconds - s.elapsedSeconds).coerceAtLeast(0))
            }
        } else when {
            s.blockFinished -> "✓"
            s.paused -> "❚❚"
            s.autoPaused -> "☕"
            s.cardRemainingSeconds >= 0 -> kotlin.math.ceil(s.cardRemainingSeconds).toInt().toString()
            s.cardState == CardTimerState.MOVE_ON -> "→"
            else -> "+" + kotlin.math.ceil(-s.cardRemainingSeconds).toInt()
        }
        val sign = when {
            s.deltaCards >= 0.5 -> "+" + s.deltaCards.roundToInt()
            s.deltaCards <= -0.5 -> s.deltaCards.roundToInt().toString()
            else -> "±0"
        }
        line1.text = when {
            s.blockFinished -> "${s.completed}/${s.target} done"
            batchMode -> "${(s.target - s.completed).coerceAtLeast(0)} cards left · ${s.completed}/${s.target} done"
            else -> "${s.completed}/${s.target}  $sign"
        }
        val learn = if (s.pendingLearning > 0) " · learn ${s.pendingLearning}" else ""
        line2.text = when {
            s.blockFinished -> "Tap for the next block"
            s.paused -> "Paused · long-press to resume"
            s.autoPaused -> "Break · answers resume it"
            batchMode -> "Batch countdown · ${mmss(s.elapsedSeconds)} elapsed · new ${s.newLeft}$learn"
            else -> "${mmss(s.elapsedSeconds)}/${mmss(s.blockSeconds)} · new ${s.newLeft}$learn"
        }
        val expected = s.target * s.elapsedSeconds.toFloat() / s.blockSeconds
        bar.update(s.completed.toFloat() / s.target, expected / s.target, Color.WHITE)
    }

    private fun mmss(sec: Int) = "%d:%02d".format(sec / 60, sec % 60)

    // ---- touch handling -------------------------------------------------------------------
    private var downX = 0f
    private var downY = 0f
    private var lastX = 0f
    private var lastY = 0f
    private var dragging = false
    private var longFired = false
    private val longRunnable = Runnable {
        if (!dragging && !scaleDetector.isInProgress) { longFired = true; onLongPress?.invoke() }
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        scaleDetector.onTouchEvent(e)
        if (scaleDetector.isInProgress) { removeCallbacks(longRunnable); dragging = true; return true }
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = e.rawX; downY = e.rawY; lastX = e.rawX; lastY = e.rawY
                dragging = false; longFired = false
                postDelayed(longRunnable, ViewConfiguration.getLongPressTimeout().toLong())
            }
            MotionEvent.ACTION_MOVE -> {
                if (e.pointerCount > 1) return true
                if (!dragging && (abs(e.rawX - downX) > touchSlop || abs(e.rawY - downY) > touchSlop)) {
                    dragging = true; removeCallbacks(longRunnable)
                }
                if (dragging) {
                    onMoved?.invoke((e.rawX - lastX).roundToInt(), (e.rawY - lastY).roundToInt())
                    lastX = e.rawX; lastY = e.rawY
                }
            }
            MotionEvent.ACTION_UP -> {
                removeCallbacks(longRunnable)
                if (dragging) onMoveEnd?.invoke() else if (!longFired) onTap?.invoke()
            }
            MotionEvent.ACTION_CANCEL -> removeCallbacks(longRunnable)
        }
        return true
    }

    /** Thin progress bar with a marker where an even pace would be right now. */
    private class BarView(context: Context) : View(context) {
        private val track = android.graphics.Paint().apply { color = 0x55FFFFFF }
        private val fill = android.graphics.Paint()
        private val mark = android.graphics.Paint().apply { color = 0xFF000000.toInt(); alpha = 160 }
        private var done = 0f
        private var expected = 0f

        fun update(done: Float, expected: Float, color: Int) {
            this.done = done.coerceIn(0f, 1f); this.expected = expected.coerceIn(0f, 1f)
            fill.color = color
            invalidate()
        }

        override fun onDraw(c: android.graphics.Canvas) {
            val w = width.toFloat(); val h = height.toFloat(); val r = h / 2
            c.drawRoundRect(0f, 0f, w, h, r, r, track)
            if (done > 0f) c.drawRoundRect(0f, 0f, w * done, h, r, r, fill)
            val x = w * expected
            c.drawRect(x - 1.5f, 0f, x + 1.5f, h, mark)
        }
    }
}
