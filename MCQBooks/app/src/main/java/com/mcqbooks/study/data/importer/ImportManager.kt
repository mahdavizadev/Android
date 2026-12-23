package com.mcqbooks.study.data.importer

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.mcqbooks.study.R
import com.mcqbooks.study.data.db.AppDatabase
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

private const val PENDING_URI = "pending_uri"
private const val PENDING_KIND = "pending_kind"

sealed interface ImportState {
    data object Idle : ImportState
    /** An earlier import was cut off, for example because the app was closed. */
    data object Interrupted : ImportState
    /** [progress] is null while the folder is still being scanned. */
    data class Running(val progress: ImportProgress?) : ImportState
    data class Finished(val summary: ImportSummary) : ImportState
}

/**
 * Runs imports in an app-wide scope, so they survive screen rotation. The picked folder
 * is remembered until the import finishes, which makes it resumable after a restart.
 */
class ImportManager(private val context: Context, database: AppDatabase) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val preferences = context.getSharedPreferences("import", Context.MODE_PRIVATE)
    private val importer = BookImporter(context, database)
    private val textPackageImporter = TextPackageImporter(context, database)

    private val mutableState = MutableStateFlow<ImportState>(
        if (preferences.contains(PENDING_URI)) ImportState.Interrupted else ImportState.Idle,
    )
    val state: StateFlow<ImportState> = mutableState.asStateFlow()

    /** Must be called from the main thread. */
    fun start(treeUri: Uri) = startInternal(treeUri, "folder")

    fun startTextPackage(fileUri: Uri) = startInternal(fileUri, "text")

    private fun startInternal(uri: Uri, kind: String) {
        if (mutableState.value is ImportState.Running) return
        mutableState.value = ImportState.Running(null)
        runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        preferences.edit().putString(PENDING_URI, uri.toString()).putString(PENDING_KIND, kind).apply()
        scope.launch {
            val summary = try {
                val progress: (ImportProgress) -> Unit = { mutableState.value = ImportState.Running(it) }
                if (kind == "text") textPackageImporter.import(uri, progress) else importer.import(uri, progress)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val reason = e.message ?: e.javaClass.simpleName
                ImportSummary(0, listOf(context.getString(R.string.msg_import_failed, reason)))
            }
            forgetPending()
            mutableState.value = ImportState.Finished(summary)
        }
    }

    fun resume() {
        val stored = preferences.getString(PENDING_URI, null) ?: return
        val uri = Uri.parse(stored)
        if (preferences.getString(PENDING_KIND, "folder") == "text") startTextPackage(uri) else start(uri)
    }

    /** Closes the result or "interrupted" card. Must be called from the main thread. */
    fun dismiss() {
        if (mutableState.value is ImportState.Running) return
        forgetPending()
        mutableState.value = ImportState.Idle
    }

    private fun forgetPending() {
        preferences.getString(PENDING_URI, null)?.let { stored ->
            runCatching {
                context.contentResolver.releasePersistableUriPermission(
                    Uri.parse(stored),
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
        }
        preferences.edit().remove(PENDING_URI).remove(PENDING_KIND).apply()
    }
}
