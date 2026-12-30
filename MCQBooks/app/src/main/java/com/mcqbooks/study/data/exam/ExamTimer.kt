package com.mcqbooks.study.data.exam

/** Seconds left after the exam was open for [elapsedMillis]; null means no timer. */
fun secondsLeftAfter(start: Int?, elapsedMillis: Long): Int? =
    start?.let { (it - elapsedMillis / 1000).coerceAtLeast(0).toInt() }
