package com.mcqbooks.study.ui.study

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback

/** A light tick for taps and page changes. Does nothing when haptics are off. */
@Composable
fun rememberTick(enabled: Boolean): () -> Unit {
    val haptic = LocalHapticFeedback.current
    val on by rememberUpdatedState(enabled)
    return remember(haptic) {
        val action: () -> Unit = {
            if (on) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        action
    }
}

/** A firmer tick for stars, selection and removing. Does nothing when haptics are off. */
@Composable
fun rememberThump(enabled: Boolean): () -> Unit {
    val haptic = LocalHapticFeedback.current
    val on by rememberUpdatedState(enabled)
    return remember(haptic) {
        val action: () -> Unit = {
            if (on) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
        action
    }
}
