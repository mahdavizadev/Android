package com.mcqbooks.study

import com.mcqbooks.study.data.session.SessionOptions
import com.mcqbooks.study.data.session.keptChoice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class KeptChoiceTest {
    private val three = SessionOptions(chapters = setOf(3)).key()

    @Test fun anotherChaptersChoiceIsNotUsed() {
        assertNull(keptChoice(three, setOf(4)))
        assertNull(keptChoice(three, emptySet()))
        assertNull(keptChoice(null, setOf(3)))
    }

    @Test fun theSameChaptersChoiceIsKept() {
        assertEquals(three, keptChoice(three, setOf(3)))
        val book = SessionOptions().key()
        assertEquals(book, keptChoice(book, emptySet()))
    }
}
