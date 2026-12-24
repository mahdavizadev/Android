package com.mcqbooks.study

import android.content.Context
import android.os.Build
import android.os.Process
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.system.exitProcess

/**
 * Persists the last fatal exception before Android terminates the process.
 * The report is intentionally stored outside Room so it is still available
 * when a database or Compose screen is the source of the crash.
 */
object CrashReportStore {
    private const val FILE_NAME = "mcqbooks_last_crash.txt"
    @Volatile private var installed = false

    fun install(context: Context) {
        if (installed) return
        synchronized(this) {
            if (installed) return
            val app = context.applicationContext
            val previous = Thread.getDefaultUncaughtExceptionHandler()
            Thread.setDefaultUncaughtExceptionHandler { thread, error ->
                runCatching {
                    val packageInfo = app.packageManager.getPackageInfo(app.packageName, 0)
                    val versionCode = if (Build.VERSION.SDK_INT >= 28) packageInfo.longVersionCode else packageInfo.versionCode.toLong()
                    val version = "${packageInfo.versionName ?: "unknown"} ($versionCode)"
                    val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z", Locale.US).format(Date())
                    val device = "${Build.MANUFACTURER} ${Build.MODEL}; Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"
                    val report = formatReport(timestamp, thread.name, version, device, error)
                    File(app.filesDir, FILE_NAME).writeText(report, Charsets.UTF_8)
                }
                if (previous != null) previous.uncaughtException(thread, error)
                else {
                    Process.killProcess(Process.myPid())
                    exitProcess(10)
                }
            }
            installed = true
        }
    }

    fun read(context: Context): String? =
        runCatching { File(context.applicationContext.filesDir, FILE_NAME).takeIf { it.isFile }?.readText(Charsets.UTF_8) }.getOrNull()

    fun clear(context: Context) {
        runCatching { File(context.applicationContext.filesDir, FILE_NAME).delete() }
    }

    internal fun formatReport(
        timestamp: String,
        threadName: String,
        appVersion: String,
        device: String,
        error: Throwable,
    ): String {
        val stack = StringWriter().also { writer -> error.printStackTrace(PrintWriter(writer)) }.toString()
        return buildString {
            appendLine("MCQ Books crash report")
            appendLine("Time: $timestamp")
            appendLine("App: com.mcqbooks.study $appVersion")
            appendLine("Device: $device")
            appendLine("Thread: $threadName")
            appendLine()
            append(stack)
        }
    }
}
