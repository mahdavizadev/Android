package com.studytracker.residency.pace

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent

/**
 * Listens ONLY for taps inside AnkiDroid and reacts ONLY to its four answer buttons (Again/Hard/Good/Easy),
 * recognised by their view id. It never reads card text, never touches the screen and sends nothing anywhere.
 * Android delivers the tap within a few milliseconds, so the card timer can reset right away,
 * without waiting for a database read.
 */
class AnkiAnswerWatcher : AccessibilityService() {
    private val easeId = Regex("ease\\d")

    override fun onServiceConnected() {
        super.onServiceConnected()
        AnswerSignals.setConnected(true)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || event.eventType != AccessibilityEvent.TYPE_VIEW_CLICKED) return
        val id = event.source?.viewIdResourceName ?: return
        if (easeId.containsMatchIn(id.substringAfter("/"))) {
            AnswerSignals.emit(SystemClock.elapsedRealtime())
        }
    }

    override fun onInterrupt() {}

    override fun onUnbind(intent: Intent?): Boolean {
        AnswerSignals.setConnected(false)
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        AnswerSignals.setConnected(false)
        super.onDestroy()
    }
}
