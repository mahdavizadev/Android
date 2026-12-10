package com.batchgrab.app

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import com.yausername.youtubedl_android.mapper.VideoInfo
import java.io.File
import java.util.Locale

class DownloaderEngine(private val context: Context) {
    fun initialize() {
        YoutubeDL.getInstance().init(context)
        FFmpeg.getInstance().init(context)
    }

    fun inspect(rawUrl: String): VideoInfo {
        val url = validateUrl(rawUrl)
        return YoutubeDL.getInstance().getInfo(
            YoutubeDLRequest(url).addOption("--no-playlist")
        )
    }

    fun download(
        rawUrl: String,
        maxHeight: Int?,
        title: String,
        onProgress: (Float, Long, String) -> Unit
    ): String {
        val url = validateUrl(rawUrl)
        val startedAt = System.currentTimeMillis()
        val outputTemplate = File(context.cacheDir, "batchgrab_%(id)s.%(ext)s").absolutePath
        val selector = if (maxHeight == null) {
            "bestvideo*+bestaudio/best"
        } else {
            "bestvideo[height<=$maxHeight]+bestaudio/best[height<=$maxHeight]/best"
        }
        val request = YoutubeDLRequest(url)
            .addOption("--no-playlist")
            .addOption("--no-part")
            .addOption("-f", selector)
            .addOption("-o", outputTemplate)

        val response = YoutubeDL.getInstance().execute(
            request,
            "batchgrab-download",
            callback = { percent, eta, line -> onProgress(percent, eta, line) }
        )
        if (response.exitCode != 0) {
            val details = response.err.ifBlank { response.out }
            throw IllegalStateException(
                details.ifBlank { "yt-dlp exited with code " + response.exitCode }
            )
        }

        val downloadedFile = context.cacheDir.listFiles()
            ?.filter {
                it.isFile &&
                    it.name.startsWith("batchgrab_") &&
                    !it.name.endsWith(".part") &&
                    it.lastModified() >= startedAt - 1_000L
            }
            ?.maxByOrNull { it.lastModified() }
            ?: throw IllegalStateException("yt-dlp finished, but the downloaded file could not be found.")

        return publishToDownloads(downloadedFile, title)
    }

    fun updateYtDlp(): String {
        return when (
            YoutubeDL.getInstance().updateYoutubeDL(context, YoutubeDL.UpdateChannel.STABLE)
        ) {
            YoutubeDL.UpdateStatus.DONE -> "yt-dlp was updated successfully."
            YoutubeDL.UpdateStatus.ALREADY_UP_TO_DATE -> "yt-dlp is already up to date."
            else -> "yt-dlp update finished."
        }
    }

    fun installedYtDlpVersion(): String? =
        YoutubeDL.getInstance().versionName(context)

    private fun validateUrl(raw: String): String {
        val value = raw.trim()
        val uri = runCatching { Uri.parse(value) }.getOrNull()
            ?: throw IllegalArgumentException("Enter a valid video URL.")
        if (uri.scheme !in listOf("http", "https") || uri.host.isNullOrBlank()) {
            throw IllegalArgumentException("Enter a complete http or https video URL.")
        }
        return value
    }

    private fun publishToDownloads(source: File, originalTitle: String): String {
        val extension = source.extension.lowercase(Locale.ROOT).ifBlank { "mp4" }
        val safeTitle = originalTitle
            .map { character ->
                if (character.isLetterOrDigit() || character in " ._-()") character else '_'
            }
            .joinToString("")
            .trim()
            .take(100)
            .ifBlank { "BatchGrab video" }
        val displayName = "$safeTitle.$extension"
        val mimeType = MimeTypeMap.getSingleton()
            .getMimeTypeFromExtension(extension) ?: "video/*"
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
            put(
                MediaStore.MediaColumns.RELATIVE_PATH,
                Environment.DIRECTORY_DOWNLOADS + "/BatchGrab"
            )
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }

        val resolver = context.contentResolver
        val destination = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: throw IllegalStateException("Android could not create the file in Download/BatchGrab.")

        try {
            resolver.openOutputStream(destination)?.use { output ->
                source.inputStream().use { input -> input.copyTo(output) }
            } ?: throw IllegalStateException("Android could not open the destination file.")
            val completed = ContentValues().apply {
                put(MediaStore.MediaColumns.IS_PENDING, 0)
            }
            resolver.update(destination, completed, null, null)
            source.delete()
            return displayName
        } catch (error: Exception) {
            resolver.delete(destination, null, null)
            throw error
        }
    }
}
