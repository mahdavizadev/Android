package com.studytracker.residency.pace

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Carries "an answer button was just tapped in AnkiDroid" from the accessibility service to the monitor. */
object AnswerSignals {
    private val _events = MutableSharedFlow<Long>(extraBufferCapacity = 16)
    /** Emits SystemClock.elapsedRealtime() at the moment of the tap. */
    val events: SharedFlow<Long> = _events

    private val _connected = MutableStateFlow(false)
    val connected: StateFlow<Boolean> = _connected.asStateFlow()

    private val _seen = MutableStateFlow(0)
    /** How many answers were detected instantly since the app started (shown as proof it works). */
    val seen: StateFlow<Int> = _seen.asStateFlow()

    fun setConnected(value: Boolean) { _connected.value = value }

    fun emit(nowMs: Long) {
        _seen.value = _seen.value + 1
        _events.tryEmit(nowMs)
    }
}
