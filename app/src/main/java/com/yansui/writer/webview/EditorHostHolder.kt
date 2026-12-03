package com.yansui.writer.webview

import android.content.Context
import com.yansui.writer.data.ReaderThemePreference
import kotlinx.coroutines.CoroutineScope

/**
 * Holds one editor WebView for the Activity, the way [ReaderHostHolder] holds the reader's.
 *
 * Creating the Chromium WebView and parsing the editor bundle is the expensive half of opening
 * the editor. Keeping the page alive turns the second and later opens into a document swap, and
 * lets the first open reuse a page warmed while the user was still on the home screen.
 */
class EditorHostHolder(
    private val context: Context,
    private val scope: CoroutineScope,
) {
    private var host: EditorWebViewHost? = null
    private var destroyed = false
    private var listener: (String) -> Unit = {}
    private var dirtyListener: () -> Unit = {}
    private var listenerToken: Any? = null

    fun warmUp(theme: ReaderThemePreference = ReaderThemePreference.Light) {
        if (destroyed || host != null) return
        host = create(theme)
    }

    fun acquire(
        theme: ReaderThemePreference,
        token: Any,
        onDirty: () -> Unit = {},
        onTextChanged: (String) -> Unit,
    ): EditorWebViewHost {
        listener = onTextChanged
        dirtyListener = onDirty
        listenerToken = token
        return host ?: create(theme).also { host = it }
    }

    /** The screen leaving does not destroy the page; it only stops listening to it. */
    fun release(released: EditorWebViewHost, token: Any) {
        if (host === released && listenerToken === token) {
            listener = {}
            dirtyListener = {}
            listenerToken = null
        }
    }

    fun destroy() {
        destroyed = true
        host?.destroy()
        host = null
        listener = {}
        dirtyListener = {}
        listenerToken = null
    }

    private fun create(theme: ReaderThemePreference): EditorWebViewHost =
        EditorWebViewHost(
            context,
            scope,
            theme,
            onDirty = { dirtyListener() }
        ) { text -> listener(text) }
}

