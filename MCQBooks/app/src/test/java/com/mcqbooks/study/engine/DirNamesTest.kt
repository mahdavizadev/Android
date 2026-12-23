package com.mcqbooks.study.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DirNamesTest {
    @Test
    fun pathCharactersBecomeSpaces() {
        assertEquals("a b c d", DirNames.sanitize("a/b:c*d"))
        assertEquals("x y", DirNames.sanitize("x\\y"))
    }

    @Test
    fun spacesAreCollapsedAndTrimmed() {
        assertEquals("a b", DirNames.sanitize("  a   b  "))
        assertEquals("a b", DirNames.sanitize("a\tb"))
    }

    @Test
    fun persianTextIsKept() {
        assertEquals("کتاب تست ۱", DirNames.sanitize("کتاب تست ۱"))
        assertEquals("می\u200Cخواهم", DirNames.sanitize("می\u200Cخواهم"))
    }

    @Test
    fun directionMarksAreRemoved() {
        assertEquals("abc", DirNames.sanitize("\u200Fabc\u202B"))
    }

    @Test
    fun leadingAndTrailingDotsAreRemoved() {
        assertEquals("hidden", DirNames.sanitize("..hidden"))
        assertEquals("name", DirNames.sanitize("name..."))
        assertEquals("Book", DirNames.sanitize("..."))
    }

    @Test
    fun emptyInputUsesFallback() {
        assertEquals("Book", DirNames.sanitize(null))
        assertEquals("Book", DirNames.sanitize("   "))
        assertEquals("Kitab", DirNames.sanitize("///", "Kitab"))
    }

    @Test
    fun longNamesAreCut() {
        val name = DirNames.sanitize("x".repeat(200))
        assertEquals(DirNames.MAX_LENGTH, name.length)
    }

    @Test
    fun cuttingNeverSplitsASurrogatePair() {
        val name = DirNames.sanitize("😀".repeat(80))
        assertEquals(DirNames.MAX_LENGTH, name.codePointCount(0, name.length))
        assertTrue(Character.isHighSurrogate(name[name.length - 2]))
        assertTrue(Character.isLowSurrogate(name[name.length - 1]))
    }

    @Test
    fun pdfExtensionIsDropped() {
        assertEquals("My Book", DirNames.fromFileName("My Book.PDF"))
        assertEquals("My Book", DirNames.fromFileName("My Book.pdf"))
        assertEquals("notes.txt", DirNames.fromFileName("notes.txt"))
        assertEquals("Book", DirNames.fromFileName(".pdf"))
    }

    @Test
    fun uniqueAddsANumberWhenTaken() {
        assertEquals("A", DirNames.unique("A") { false })
        assertEquals("A (2)", DirNames.unique("A") { it == "A" })
        assertEquals("A (3)", DirNames.unique("A") { it == "A" || it == "A (2)" })
    }

    @Test
    fun imageExtensionFromNameOrMime() {
        assertEquals("jpg", DirNames.imageExtension("Page 1.JPEG", null))
        assertEquals("png", DirNames.imageExtension("a.png", "image/png"))
        assertEquals("webp", DirNames.imageExtension("noextension", "image/webp"))
        assertEquals("jpg", DirNames.imageExtension("scan", "image/jpeg"))
        assertNull(DirNames.imageExtension("notes.txt", "text/plain"))
        assertNull(DirNames.imageExtension(null, null))
    }

    @Test
    fun pageFileNamesArePadded() {
        assertEquals("0001.jpg", DirNames.pageFileName(0, "jpg"))
        assertEquals("0013.png", DirNames.pageFileName(12, "png"))
    }

    @Test
    fun naturalOrderPutsTwoBeforeTen() {
        val sorted = listOf("p10", "p2", "P1", "p02a").sortedWith { a, b -> DirNames.naturalCompare(a, b) }
        assertEquals("P1", sorted[0])
        assertEquals("p10", sorted[3])
        assertTrue(DirNames.naturalCompare("page9.jpg", "page10.jpg") < 0)
        assertEquals(0, DirNames.naturalCompare("same", "SAME"))
    }
}
