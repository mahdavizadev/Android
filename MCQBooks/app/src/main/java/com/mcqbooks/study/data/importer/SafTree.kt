package com.mcqbooks.study.data.importer

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document

/** A file or folder inside the folder the user picked. */
data class SafEntry(
    val documentId: String,
    val name: String,
    val isDirectory: Boolean,
    val size: Long,
    val lastModified: Long,
)

/**
 * Minimal reader for a Storage Access Framework tree. It lists a whole folder with one
 * query, which is far faster than DocumentFile for folders with thousands of images.
 */
class SafTree(private val resolver: ContentResolver, private val treeUri: Uri) {

    fun root(): SafEntry {
        val id = DocumentsContract.getTreeDocumentId(treeUri)
        val uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, id)
        var name = id.substringAfterLast('/').substringAfterLast(':')
        resolver.query(uri, arrayOf(Document.COLUMN_DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) name = it.getString(0) ?: name
        }
        return SafEntry(id, name, isDirectory = true, size = 0, lastModified = 0)
    }

    fun children(directory: SafEntry): List<SafEntry> {
        val uri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, directory.documentId)
        val columns = arrayOf(
            Document.COLUMN_DOCUMENT_ID,
            Document.COLUMN_DISPLAY_NAME,
            Document.COLUMN_MIME_TYPE,
            Document.COLUMN_SIZE,
            Document.COLUMN_LAST_MODIFIED,
        )
        val cursor = resolver.query(uri, columns, null, null, null)
            ?: error("cannot list folder ${directory.name}")
        return cursor.use {
            val result = ArrayList<SafEntry>(it.count)
            while (it.moveToNext()) {
                val name = it.getString(1) ?: continue
                result.add(
                    SafEntry(
                        documentId = it.getString(0),
                        name = name,
                        isDirectory = it.getString(2) == Document.MIME_TYPE_DIR,
                        size = if (it.isNull(3)) -1L else it.getLong(3),
                        lastModified = if (it.isNull(4)) 0L else it.getLong(4),
                    ),
                )
            }
            result
        }
    }

    fun open(file: SafEntry) =
        resolver.openInputStream(DocumentsContract.buildDocumentUriUsingTree(treeUri, file.documentId))
            ?: error("cannot open ${file.name}")
}
