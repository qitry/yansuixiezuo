package com.yansui.writer.data

import android.content.Context
import android.net.Uri

/**
 * A folder the user has explicitly opened for a document.
 *
 * A document picked with `ACTION_OPEN_DOCUMENT` grants access to that one file only, so its
 * sibling images are not readable. A tree grant is the only SAF way to reach them. This remembers
 * which tree belongs to which document URI, so the reader and editor can adopt the tree on the
 * next open without asking again.
 *
 * The value is a tree URI; the grant itself is persisted separately by the caller with
 * `takePersistableUriPermission`.
 */
object DocumentFolderGrants {

    private const val PREFERENCES = "document_folder_grants"
    private const val KEY_PREFIX = "tree:"

    fun get(context: Context, documentUri: String?): Uri? {
        val key = documentUri?.takeIf { it.isNotBlank() } ?: return null
        val value = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
            .getString(KEY_PREFIX + key, null)
            ?: return null
        return Uri.parse(value)
    }

    fun put(context: Context, documentUri: String?, treeUri: Uri) {
        val key = documentUri?.takeIf { it.isNotBlank() } ?: return
        context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PREFIX + key, treeUri.toString())
            .apply()
    }

    fun remove(context: Context, documentUri: String?) {
        val key = documentUri?.takeIf { it.isNotBlank() } ?: return
        context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_PREFIX + key)
            .apply()
    }

    /** Every document URI -> tree URI pair, for the permissions screen. */
    fun all(context: Context): Map<String, String> =
        context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
            .all
            .mapNotNull { (key, value) ->
                if (key.startsWith(KEY_PREFIX) && value is String) {
                    key.removePrefix(KEY_PREFIX) to value
                } else {
                    null
                }
            }
            .toMap()
}
