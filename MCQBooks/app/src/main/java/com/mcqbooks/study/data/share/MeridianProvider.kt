package com.mcqbooks.study.data.share

import android.content.ContentProvider
import android.content.ContentValues
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.os.Build
import com.mcqbooks.study.McqApp
import com.mcqbooks.study.data.exam.EXAM_CHAPTER
import java.security.MessageDigest

private const val MERIDIAN = "app.meridian.study"
private const val MERIDIAN_CERT = "6542507872ec3b09d84d941697a75a08de800bd7098c3ec2ec437a9a906727f6"

/**
 * Read-only question counts per book, for the Meridian study app only.
 * content://com.mcqbooks.study.meridian/books?since=<millis>
 *
 * total: questions that are not removed and did not come from an exam.
 * starred: all starred ones. unstudied: never seen. pool: starred or unstudied (rounds 2 and 3).
 * seen_since: questions last seen at or after `since`.
 */
class MeridianProvider : ContentProvider() {
    override fun onCreate() = true

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? {
        requireMeridian()
        if (uri.path != "/books") return null
        val app = context?.applicationContext as? McqApp ?: return null
        val since = uri.getQueryParameter("since")?.toLongOrNull() ?: Long.MAX_VALUE
        return app.database.openHelper.readableDatabase.query(
            """
            SELECT b.name AS name,
                   COALESCE(SUM(q.chapter != $EXAM_CHAPTER), 0) AS total,
                   COALESCE(SUM(q.starred), 0) AS starred,
                   COALESCE(SUM(q.chapter != $EXAM_CHAPTER AND q.seen = 0), 0) AS unstudied,
                   COALESCE(SUM(q.starred = 1 OR (q.chapter != $EXAM_CHAPTER AND q.seen = 0)), 0) AS pool,
                   COALESCE(SUM(q.lastSeenAt >= ?), 0) AS seen_since
            FROM books b LEFT JOIN questions q ON q.bookId = b.id AND q.removed = 0
            GROUP BY b.id
            ORDER BY b.name COLLATE NOCASE
            """,
            arrayOf<Any>(since),
        )
    }

    /** The package name alone can be faked by another app, so the certificate is checked too. */
    private fun requireMeridian() {
        val manager = context?.packageManager
        if (callingPackage != MERIDIAN || manager == null || !signedByMeridian(manager)) {
            throw SecurityException("Only Meridian can read this.")
        }
    }

    @Suppress("DEPRECATION")
    private fun signedByMeridian(manager: PackageManager): Boolean {
        val wanted = MERIDIAN_CERT.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        if (Build.VERSION.SDK_INT >= 28) {
            return manager.hasSigningCertificate(MERIDIAN, wanted, PackageManager.CERT_INPUT_SHA256)
        }
        val signatures = manager.getPackageInfo(MERIDIAN, PackageManager.GET_SIGNATURES).signatures
        return signatures?.size == 1 &&
            MessageDigest.getInstance("SHA-256").digest(signatures[0]!!.toByteArray()).contentEquals(wanted)
    }

    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0
}
