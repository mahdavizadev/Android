package com.mcqbooks.study.engine

import java.io.File

/**
 * After "Cut again", copies into [newBook] the files the cutter did not make: exam stars,
 * recovered questions, hand-cut and typed questions. Existing files are never overwritten.
 */
internal fun carryOverUserFiles(oldBook: File, newBook: File) {
    fun copy(file: File) {
        val target = File(newBook, file.toRelativeString(oldBook))
        if (target.exists()) return
        target.parentFile?.mkdirs()
        file.copyTo(target)
    }
    listOf("exam_stars", "recovered").forEach { name ->
        File(oldBook, name).walkTopDown().filter { it.isFile }.forEach(::copy)
    }
    File(oldBook, "images").listFiles().orEmpty()
        .filter { it.isFile && (Regex("m\\d.*").matches(it.name) || it.name.startsWith("text_")) }
        .forEach(::copy)
}
