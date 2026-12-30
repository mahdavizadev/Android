package com.mcqbooks.study.ui.study

private fun Char.isRightToLeft(): Boolean {
    val side = Character.getDirectionality(this)
    return side == Character.DIRECTIONALITY_RIGHT_TO_LEFT || side == Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC
}

fun hasRightToLeftLetters(text: String): Boolean = text.any { it.isLetter() && it.isRightToLeft() }

/**
 * One side for the whole question. Persian medical text often starts with an English word, so
 * this counts letters instead of looking at the first one.
 */
fun isRightToLeftQuestion(parts: List<String>): Boolean {
    val letters = parts.sumOf { part -> part.count { it.isLetter() } }
    val rightToLeft = parts.sumOf { part -> part.count { it.isLetter() && it.isRightToLeft() } }
    return letters == 0 || rightToLeft * 10 >= letters * 3
}

/**
 * True when [index] is the last question of the session, or the last one of its chapter in a
 * session that goes chapter by chapter. A mixed (shuffled) session only ends at its end.
 */
fun chapterEndsAt(chapters: List<Int>, index: Int): Boolean {
    if (index >= chapters.lastIndex) return true
    if (chapters[index] == chapters[index + 1]) return false
    val blocks = 1 + chapters.zipWithNext().count { (a, b) -> a != b }
    return blocks == chapters.distinct().size
}
