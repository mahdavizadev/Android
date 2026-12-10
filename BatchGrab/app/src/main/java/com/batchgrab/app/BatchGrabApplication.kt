package com.batchgrab.app

import android.app.Application
import android.os.Build
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter

class BatchGrabApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        installCrashHandler()
    }

    private fun installCrashHandler() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                val report = buildString {
                    appendLine("BatchGrab crash report")
                    appendLine("App version: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
                    appendLine("Build commit: ${BuildConfig.BUILD_COMMIT}")
                    appendLine("Android: ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
                    appendLine("Thread: ${thread.name}")
                    appendLine()
                    val writer = StringWriter()
                    throwable.printStackTrace(PrintWriter(writer))
                    append(writer.toString())
                }
                File(filesDir, CRASH_REPORT_FILE).writeText(report)
            } catch (_: Exception) {
                // Preserve the original crash even if the report cannot be written.
            }
            previous?.uncaughtException(thread, throwable)
        }
    }

    companion object {
        const val CRASH_REPORT_FILE = "last_crash.txt"
    }
}
