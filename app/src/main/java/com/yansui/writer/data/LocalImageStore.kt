package com.yansui.writer.data

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import com.yansui.writer.data.FileAccessPreference
import com.yansui.writer.file.FileAccessManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileNotFoundException

/**
 * Copies a picked image into the document's folder so the Markdown can use a portable relative
 * link. The caller only passes a tree the user explicitly granted for that document; when there
 * is no such grant the editor falls back to the original `content://` URI.
 */
object LocalImageStore {

    suspend fun importIntoFolder(
        context: Context,
        folderTreeUri: Uri,
        sourceUri: Uri,
    ): String? = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val rootId = DocumentsContract.getTreeDocumentId(folderTreeUri)
            val root = DocumentsContract.buildDocumentUriUsingTree(folderTreeUri, rootId)
            val assets = findOrCreateAssets(resolver, folderTreeUri, rootId, root)
                ?: return@runCatching null
            val mime = resolver.getType(sourceUri) ?: "image/png"
            val extension = mime.substringAfterLast('/', "png").substringBefore('+')
            val name = "image-${System.currentTimeMillis()}.$extension"
            val target = DocumentsContract.createDocument(resolver, assets, mime, name)
                ?: return@runCatching null
            val input = resolver.openInputStream(sourceUri)
                ?: throw FileNotFoundException(sourceUri.toString())
            input.use { source ->
                resolver.openOutputStream(target)?.use { output ->
                    source.copyTo(output)
                } ?: return@runCatching null
            }
            "assets/$name"
        }.getOrNull()
    }

    suspend fun importIntoPath(
        context: Context,
        folderPath: String,
        sourcePath: String,
        preference: FileAccessPreference = FileAccessPreference.System,
    ): String? = withContext(Dispatchers.IO) {
        runCatching {
            val assetsPath = File(folderPath, ASSETS_DIRECTORY).absolutePath
            if (!FileAccessManager.mkdirs(context, assetsPath, preference)) {
                return@runCatching null
            }
            val source = File(sourcePath)
            val extension = source.extension.ifBlank { "png" }
            val name = "image-${System.currentTimeMillis()}.$extension"
            val target = File(assetsPath, name).absolutePath
            val bytes = FileAccessManager.read(context, sourcePath, preference)
                ?: return@runCatching null
            if (!FileAccessManager.write(context, target, bytes, preference)) {
                return@runCatching null
            }
            "$ASSETS_DIRECTORY/$name"
        }.getOrNull()
    }

    private fun findOrCreateAssets(
        resolver: android.content.ContentResolver,
        treeUri: Uri,
        rootId: String,
        root: Uri,
    ): Uri? {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, rootId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
        )
        resolver.query(children, projection, null, null, null)?.use { cursor ->
            while (cursor.moveToNext()) {
                val name = cursor.getString(0)
                val mime = cursor.getString(1)
                val id = cursor.getString(2)
                if (name == ASSETS_DIRECTORY && mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                    return DocumentsContract.buildDocumentUriUsingTree(treeUri, id)
                }
            }
        }
        return DocumentsContract.createDocument(
            resolver,
            root,
            DocumentsContract.Document.MIME_TYPE_DIR,
            ASSETS_DIRECTORY,
        )
    }

    private const val ASSETS_DIRECTORY = "assets"
}
