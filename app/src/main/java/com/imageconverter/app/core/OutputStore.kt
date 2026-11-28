package com.imageconverter.app.core

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import java.io.IOException
import java.io.OutputStream

class OutputFile(
    val uri: Uri,
    val stream: OutputStream,
    private val onFinish: () -> Unit,
    private val onAbort: () -> Unit,
) {
    fun finish() = onFinish()
    fun abort() = onAbort()
}

/** Creates destination files either in a user-chosen SAF folder or in Pictures/ImageConverter via MediaStore. */
class OutputStore(private val context: Context) {
    private val resolver get() = context.contentResolver

    fun create(baseName: String, format: OutFormat, treeUri: Uri?): OutputFile {
        val fileName = "$baseName.${format.ext}"
        return if (treeUri != null) createInTree(fileName, format, treeUri) else createInMediaStore(fileName, format)
    }

    private fun createInTree(fileName: String, format: OutFormat, tree: Uri): OutputFile {
        val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val uri = DocumentsContract.createDocument(resolver, parent, format.mime, fileName)
            ?: throw IOException("Cannot create $fileName")
        val stream = resolver.openOutputStream(uri) ?: throw IOException("Cannot open $uri")
        return OutputFile(
            uri, stream,
            onFinish = {},
            onAbort = { runCatching { DocumentsContract.deleteDocument(resolver, uri) } },
        )
    }

    private fun createInMediaStore(fileName: String, format: OutFormat): OutputFile {
        val isDoc = format.isDocument
        val collection = if (isDoc) {
            MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        } else {
            MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        }
        val root = if (isDoc) Environment.DIRECTORY_DOWNLOADS else Environment.DIRECTORY_PICTURES
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
            put(MediaStore.MediaColumns.MIME_TYPE, format.mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, "$root/ImageConverter")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(collection, values) ?: throw IOException("Cannot create $fileName")
        val stream = try {
            resolver.openOutputStream(uri) ?: throw IOException("Cannot open $uri")
        } catch (t: Throwable) {
            runCatching { resolver.delete(uri, null, null) }
            throw t
        }
        return OutputFile(
            uri, stream,
            onFinish = {
                val done = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
                resolver.update(uri, done, null, null)
            },
            onAbort = { runCatching { resolver.delete(uri, null, null) } },
        )
    }
}
