package com.mcqbooks.study.data.importer

import android.content.Context
import com.chaquo.python.Python
import com.chaquo.python.android.AndroidPlatform

/** Serializes Chaquopy startup when the PDF extractor and Markdown importer are first used. */
internal object MarkdownPythonRuntime {
    @Synchronized
    fun ensureStarted(context: Context) {
        if (!Python.isStarted()) Python.start(AndroidPlatform(context.applicationContext))
    }
}
