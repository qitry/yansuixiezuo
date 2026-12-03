package com.yansui.writer.data

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import com.yansui.writer.file.DocumentSource
import com.yansui.writer.file.DocumentType
import com.yansui.writer.file.DocumentTypeResolver
import com.yansui.writer.file.EncryptedDocumentStore
import com.yansui.writer.file.FileAccessManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.ArrayDeque

data class WorkspaceFile(
    val uri: String,
    val displayName: String,
    val relativePath: String,
    val lastModified: Long,
    val size: Long,
)

data class WorkspaceSnapshot(
    val treeUri: String,
    val name: String,
    val files: List<WorkspaceFile>,
    /** True when the safety cap stopped the scan; the UI can say the list is partial. */
    val truncated: Boolean = false,
)

/**
 * Recursively reads the text files under a workspace tree.
 *
 * The walk is iterative rather than recursive so a deep folder hierarchy cannot overflow the
 * stack, and it is bounded by [MAX_FILES] so a workspace containing a build tree cannot stall the
 * home screen. `DocumentsContract` is used directly rather than `DocumentFile` to avoid pulling a
 * second file abstraction into the app for one query.
 */
class WorkspaceRepository(context: Context) {

    private val appContext: Context = context.applicationContext
    private val resolver: ContentResolver = appContext.contentResolver

    @Suppress("CyclomaticComplexMethod", "LoopWithTooManyJumpStatements")
    suspend fun scan(
        treeUriString: String,
        preference: FileAccessPreference = FileAccessPreference.System,
    ): WorkspaceSnapshot? = withContext(Dispatchers.IO) {
        val treeUri = runCatching { Uri.parse(treeUriString) }.getOrNull() ?: return@withContext null
        if (treeUri.scheme == "file") {
            return@withContext scanPath(treeUri.path ?: return@withContext null, preference)
        }
        val rootId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
            ?: return@withContext null
        val rootName = queryRootName(treeUri, rootId) ?: "工作区"
        val files = mutableListOf<WorkspaceFile>()
        val queue = ArrayDeque<Node>()
        val visited = HashSet<String>()
        var truncated = false

        queue.add(Node(rootId, ""))
        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            if (!visited.add(node.documentId)) continue
            val childrenUri = runCatching {
                DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, node.documentId)
            }.getOrNull() ?: continue
            val projection = arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
                DocumentsContract.Document.COLUMN_LAST_MODIFIED,
                DocumentsContract.Document.COLUMN_SIZE,
            )
            runCatching {
                resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                    while (cursor.moveToNext()) {
                        if (files.size >= MAX_FILES) {
                            truncated = true
                            return@use
                        }
                        val documentId = cursor.getString(COLUMN_DOCUMENT_ID) ?: continue
                        val displayName = cursor.getString(COLUMN_DISPLAY_NAME) ?: continue
                        val mimeType = cursor.getString(COLUMN_MIME_TYPE)
                        val lastModified = if (cursor.isNull(COLUMN_LAST_MODIFIED)) {
                            0L
                        } else {
                            cursor.getLong(COLUMN_LAST_MODIFIED)
                        }
                        val size = if (cursor.isNull(COLUMN_SIZE)) 0L else cursor.getLong(COLUMN_SIZE)
                        val relativePath = if (node.relativePath.isEmpty()) {
                            displayName
                        } else {
                            "${node.relativePath}/$displayName"
                        }
                        if (mimeType == DocumentsContract.Document.MIME_TYPE_DIR) {
                            queue.add(Node(documentId, relativePath))
                        } else if (isTextFile(displayName, mimeType)) {
                            files.add(
                                WorkspaceFile(
                                    uri = DocumentsContract
                                        .buildDocumentUriUsingTree(treeUri, documentId)
                                        .toString(),
                                    displayName = displayName,
                                    relativePath = relativePath,
                                    lastModified = lastModified,
                                    size = size,
                                )
                            )
                        }
                    }
                }
            }
        }

        WorkspaceSnapshot(
            treeUri = treeUri.toString(),
            name = rootName,
            files = files.sortedBy { it.relativePath.lowercase() },
            truncated = truncated,
        )
    }

    @Suppress("CyclomaticComplexMethod", "LoopWithTooManyJumpStatements")
    suspend fun readBytes(
        uriString: String,
        preference: FileAccessPreference,
    ): ByteArray? = withContext(Dispatchers.IO) {
        val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return@withContext null
        DocumentSource.read(appContext, resolver, uri, preference)
    }

    suspend fun writeBytes(
        uriString: String,
        bytes: ByteArray,
        preference: FileAccessPreference,
    ): Boolean = withContext(Dispatchers.IO) {
        val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return@withContext false
        DocumentSource.write(appContext, resolver, uri, bytes, preference)
    }

    suspend fun isEncrypted(
        uriString: String,
        preference: FileAccessPreference,
    ): Boolean = readBytes(uriString, preference)
        ?.let(EncryptedDocumentStore::isEncrypted) == true

    /** Returns the new URI when the provider renames the document. */
    suspend fun rename(
        uriString: String,
        newName: String,
        preference: FileAccessPreference,
    ): String? = withContext(Dispatchers.IO) {
        val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return@withContext null
        if (uri.scheme == "file") {
            val old = File(uri.path.orEmpty())
            val new = File(old.parentFile, newName)
            if (FileAccessManager.rename(appContext, old.absolutePath, new.absolutePath, preference)) {
                return@withContext Uri.fromFile(new).toString()
            }
            return@withContext null
        }
        runCatching {
            DocumentsContract.renameDocument(resolver, uri, newName)?.toString()
        }.getOrNull()
    }

    suspend fun delete(
        uriString: String,
        preference: FileAccessPreference,
    ): Boolean = withContext(Dispatchers.IO) {
        val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return@withContext false
        if (uri.scheme == "file") {
            return@withContext FileAccessManager.delete(
                appContext,
                uri.path.orEmpty(),
                preference
            )
        }
        runCatching { DocumentsContract.deleteDocument(resolver, uri) }.getOrDefault(false)
    }

    @Suppress("CyclomaticComplexMethod", "LoopWithTooManyJumpStatements")
    private suspend fun scanPath(
        rootPath: String,
        preference: FileAccessPreference,
    ): WorkspaceSnapshot? {
        val root = File(rootPath)
        if (!root.isDirectory) return null
        val files = mutableListOf<WorkspaceFile>()
        val queue = ArrayDeque<Pair<String, String>>()
        val visited = HashSet<String>()
        var truncated = false
        queue.add(rootPath to "")

        while (queue.isNotEmpty()) {
            val (path, relative) = queue.removeFirst()
            if (!visited.add(path)) continue
            val entries = FileAccessManager.list(appContext, path, preference) ?: continue
            for (entry in entries) {
                if (files.size >= MAX_FILES) {
                    truncated = true
                    break
                }
                val childRelative = if (relative.isEmpty()) {
                    entry.name
                } else {
                    "$relative/${entry.name}"
                }
                if (entry.isDirectory) {
                    queue.add(entry.path to childRelative)
                } else if (isTextFile(entry.name, null)) {
                    files.add(
                        WorkspaceFile(
                            uri = Uri.fromFile(File(entry.path)).toString(),
                            displayName = entry.name,
                            relativePath = childRelative,
                            lastModified = entry.lastModified,
                            size = entry.size,
                        )
                    )
                }
            }
            if (truncated) break
        }

        return WorkspaceSnapshot(
            treeUri = Uri.fromFile(root).toString(),
            name = root.name.ifBlank { rootPath },
            files = files.sortedBy { it.relativePath.lowercase() },
            truncated = truncated,
        )
    }

    private fun queryRootName(treeUri: Uri, rootId: String): String? = runCatching {
        val documentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootId)
        resolver.query(
            documentUri,
            arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
            null,
            null,
            null,
        )?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }.getOrNull()

    private fun isTextFile(name: String, mimeType: String?): Boolean {
        val type = DocumentTypeResolver.recognize(name, mimeType) ?: return false
        return type != DocumentType.Binary
    }

    private data class Node(val documentId: String, val relativePath: String)

    private companion object {
        /**
         * A safety valve, not a depth limit: the walk follows every folder level, but a workspace
         * that happens to contain a generated build tree should not make the home screen build a
         * list of tens of thousands of rows.
         */
        const val MAX_FILES = 2000

        const val COLUMN_DOCUMENT_ID = 0
        const val COLUMN_DISPLAY_NAME = 1
        const val COLUMN_MIME_TYPE = 2
        const val COLUMN_LAST_MODIFIED = 3
        const val COLUMN_SIZE = 4
    }
}
