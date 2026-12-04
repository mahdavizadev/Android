package com.studytracker.residency.ui.theme

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.tween
import androidx.compose.ui.unit.dp

/** Spacing grid, shapes and motion constants of the design language. */
object AppDimens {
    val CardRadius = 20.dp
    val CardPadding = 16.dp
    /** The 8dp grid unit. */
    val Space = 8.dp
    val ScreenPadding = 16.dp
    val MinTouch = 48.dp
    val MaxContentWidth = 640.dp
    const val AnimMillis = 250
}

/** The one animation spec of the app: 250 ms, ease. */
fun <T> appTween(): TweenSpec<T> =
    tween(durationMillis = AppDimens.AnimMillis, easing = FastOutSlowInEasing)
