package com.yansui.writer.webview

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.ApplicationInfo
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.util.Log
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.annotation.RequiresApi
import androidx.webkit.WebViewAssetLoader
import com.yansui.writer.data.ReaderThemePreference
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import org.json.JSONTokener
import java.io.ByteArrayInputStream

/**
 * The editor's WebView, separate from the reader's on purpose.
 *
 * The reader's page is shared between the reader and the editor's preview, and it is driven by
 * whatever surface is on screen. The editor needs a page that stays put while the preview is
 * looked at, keeps its own undo history, and owns the document's selection. Sharing one page
 * would make a tab switch look like a document reload and lose the cursor.
 *
 * The page is served by [WebViewAssetLoader] from the same origin as the renderer, so document
 * images (`/__mdr/...`) and imported fonts (`/__mdr_fonts/...`) load without a second bridge.
 * The bridge is deliberately small: ready, text changed. Everything else is a command from
 * Kotlin, because the file, the save state and the toolbar are Kotlin's.
 */
class EditorWebViewHost(
    private val context: Context,
    private val scope: CoroutineScope,
    private val initialTheme: ReaderThemePreference = ReaderThemePreference.Light,
    /** Called when the page has changed but its text is too large to push across the bridge. */
    private val onDirty: () -> Unit = {},
    private val onTextChanged: (String) -> Unit,
) {

    private val paths = SafPathSpace(context)
    private val documentText = DocumentTextHandler()

    private val pageReady = CompletableDeferred<Unit>()
    private var ready = false
    private var destroyed = false

    @Volatile
    private var allowNetworkImages = false

    // Before the WebView, because the first request the page makes can arrive before the
    // constructor reaches a later property.
    private val assetLoader = WebViewAssetLoader.Builder()
        .addPathHandler(ASSETS_PREFIX, WebViewAssetLoader.AssetsPathHandler(context))
        .addPathHandler(TEXT_PREFIX, documentText)
        .addPathHandler(RESOURCE_PREFIX, DocumentResourceHandler(paths) { miss ->
            Log.i(TAG, "no document resource at $miss")
        })
        .addPathHandler(FONT_PREFIX, FontResourceHandler(context) { miss ->
            Log.w(TAG, "no font at $miss")
        })
        .addPathHandler(IMAGE_PREFIX, ContentImageResourceHandler(context) { miss ->
            Log.i(TAG, "no content image at $miss")
        })
        .build()

    internal val webView: WebView = createWebView()

    /** The path the editor's images resolve against. Null for a draft with no file behind it. */
    fun adoptDocument(
        uriString: String?,
        fileName: String,
        treeUriString: String? = null,
    ): String = paths.adoptDocument(
        documentUri = uriString?.let(Uri::parse),
        displayName = fileName,
        treeUri = treeUriString?.let(Uri::parse),
    )

    fun forget(virtualPath: String) {
        paths.forget(virtualPath)
    }

    fun showDocument(text: String, virtualPath: String, language: String = "plaintext") {
        scope.launch(Dispatchers.Main) {
            if (!awaitReady()) return@launch
            // A large source file does not fit through `evaluateJavascript`: the bridge is a
            // Binder transaction, and a JavaScript bundle can easily exceed its 1 MB ceiling.
            // The page fetches the text from the asset loader instead, which is a stream.
            val token = documentText.put(text)
            call(
                "setDocumentUrl",
                JSONObject()
                    .put("url", "$ORIGIN$TEXT_PREFIX$token")
                    .put("path", virtualPath)
                    .put("language", language)
            )
        }
    }

    fun applySettings(settings: EditorSettings) {
        allowNetworkImages = settings.allowNetworkImages
        scope.launch(Dispatchers.Main) {
            webView.setBackgroundColor(backgroundFor(settings.theme))
            if (!awaitReady()) return@launch
            call("setSettings", settings.toJson())
        }
    }

    /** The formatting toolbar's one door into the page. [action] is a [FormatAction] name. */
    fun applyFormat(action: String) {
        scope.launch(Dispatchers.Main) {
            if (!awaitReady()) return@launch
            webView.evaluateJavascript(
                "window.__yansuiEditor.applyFormat(${JSONObject.quote(action)})",
                null
            )
        }
    }

    fun focus() {
        scope.launch(Dispatchers.Main) {
            webView.requestFocus()
            if (!awaitReady()) return@launch
            webView.evaluateJavascript("window.__yansuiEditor.focus()", null)
        }
    }

    fun insertImage(alt: String, url: String) {
        scope.launch(Dispatchers.Main) {
            if (!awaitReady()) return@launch
            call(
                "insertImage",
                JSONObject().put("alt", alt).put("url", url)
            )
        }
    }

    /** Applies the Compose search bar's query to CodeMirror's search state. */
    fun setSearch(query: String, replace: String, caseSensitive: Boolean, regexp: Boolean) {
        scope.launch(Dispatchers.Main) {
            if (!awaitReady()) return@launch
            call(
                "setSearch",
                JSONObject()
                    .put("query", query)
                    .put("replace", replace)
                    .put("caseSensitive", caseSensitive)
                    .put("regexp", regexp)
            )
        }
    }

    fun searchNext() = callSearch("searchNext")

    fun searchPrevious() = callSearch("searchPrevious")

    fun replaceNext() = callSearch("replaceNext")

    fun replaceAll() = callSearch("replaceAll")

    fun clearSearch() = callSearch("clearSearch")

    private fun callSearch(method: String) {
        scope.launch(Dispatchers.Main) {
            if (!awaitReady()) return@launch
            call(method)
        }
    }

    fun undo() {
        scope.launch(Dispatchers.Main) {
            if (!awaitReady()) return@launch
            webView.evaluateJavascript("window.__yansuiEditor.undo()", null)
        }
    }

    fun redo() {
        scope.launch(Dispatchers.Main) {
            if (!awaitReady()) return@launch
            webView.evaluateJavascript("window.__yansuiEditor.redo()", null)
        }
    }

    /**
     * Reads the page's current text, for a save that must not trust the debounce.
     *
     * The callback always runs, with an empty string when the page is not usable — the caller
     * is a save path and a silent no-answer would leave the save button spinning.
     */
    fun requestText(onText: (String?) -> Unit) {
        scope.launch(Dispatchers.Main) {
            if (!awaitReady()) {
                onText(null)
                return@launch
            }
            webView.evaluateJavascript("window.__yansuiEditor.getTextLength()") { value ->
                val length = runCatching {
                    (JSONTokener(value).nextValue() as? Number)?.toInt()
                }.getOrNull()
                if (length == null || length < 0) {
                    onText(null)
                } else if (length <= LIVE_TEXT_LIMIT_CHARS) {
                    webView.evaluateJavascript("window.__yansuiEditor.getText()") { text ->
                        onText(
                            runCatching {
                                JSONTokener(text).nextValue() as? String
                            }.getOrNull()
                        )
                    }
                } else {
                    readTextInChunks(length, onText)
                }
            }
        }
    }

    /**
     * Reads a large document back in pieces small enough for the JS bridge.
     *
     * The page is the authority on its text; this is only how the bytes get out. Each chunk is
     * a separate `evaluateJavascript` result, so no single transaction approaches the Binder
     * limit that made large files crash on open.
     */
    private fun readTextInChunks(length: Int, onText: (String?) -> Unit) {
        val builder = StringBuilder(length)
        fun read(from: Int) {
            if (from >= length) {
                onText(builder.toString())
                return
            }
            val to = minOf(from + TEXT_CHUNK_CHARS, length)
            webView.evaluateJavascript(
                "window.__yansuiEditor.getTextChunk($from, $to)"
            ) { value ->
                val chunk = runCatching {
                    JSONTokener(value).nextValue() as? String
                }.getOrNull()
                if (chunk == null) {
                    onText(null)
                    return@evaluateJavascript
                }
                builder.append(chunk)
                read(to)
            }
        }
        read(0)
    }

    fun destroy() {
        if (destroyed) return
        destroyed = true
        webView.removeJavascriptInterface(BRIDGE_NAME)
        (webView.parent as? android.view.ViewGroup)?.removeView(webView)
        webView.stopLoading()
        webView.destroy()
    }

    private suspend fun awaitReady(): Boolean {
        if (ready) return true
        val result = withTimeoutOrNull(READY_TIMEOUT_MS) {
            pageReady.await()
            true
        }
        if (result == null) {
            Log.e(TAG, "the editor page never reported ready")
        }
        return result == true
    }

    private fun call(method: String, payload: JSONObject? = null) {
        if (destroyed) return
        val argument = payload?.let { JSONObject.quote(it.toString()) } ?: ""
        webView.evaluateJavascript("window.__yansuiEditor.$method($argument)", null)
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun createWebView(): WebView {
        if (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) {
            WebView.setWebContentsDebuggingEnabled(true)
        }
        return WebView(context).apply {
            settings.javaScriptEnabled = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            @Suppress("DEPRECATION")
            settings.allowFileAccessFromFileURLs = false
            @Suppress("DEPRECATION")
            settings.allowUniversalAccessFromFileURLs = false
            settings.domStorageEnabled = false
            settings.setGeolocationEnabled(false)
            settings.mediaPlaybackRequiresUserGesture = true
            settings.setSupportZoom(false)
            settings.builtInZoomControls = false
            settings.javaScriptCanOpenWindowsAutomatically = false
            settings.setSupportMultipleWindows(false)
            setBackgroundColor(backgroundFor(initialTheme))
            webViewClient = EditorPageClient()
            webChromeClient = EditorPageChromeClient()
            addJavascriptInterface(Bridge(), BRIDGE_NAME)
            loadUrl("$PAGE_URL?theme=${initialTheme.wireName()}")
        }
    }

    private fun ReaderThemePreference.wireName(): String = when (this) {
        ReaderThemePreference.Light -> "light"
        ReaderThemePreference.Dark -> "dark"
        ReaderThemePreference.Sepia -> "sepia"
        ReaderThemePreference.Amoled -> "amoled"
    }

    private fun backgroundFor(theme: ReaderThemePreference): Int = when (theme) {
        ReaderThemePreference.Dark,
        ReaderThemePreference.Amoled -> DARK_BACKGROUND
        ReaderThemePreference.Sepia -> SEPIA_BACKGROUND
        ReaderThemePreference.Light -> LIGHT_BACKGROUND
    }

    private fun isRemote(uri: Uri): Boolean =
        (uri.scheme == "http" || uri.scheme == "https") &&
            uri.host != ASSET_HOST

    private fun blockedRemoteResponse(): WebResourceResponse =
        WebResourceResponse(
            "text/plain",
            "utf-8",
            HTTP_NOT_FOUND,
            "Not Found",
            mapOf("Cache-Control" to "no-store"),
            ByteArrayInputStream(ByteArray(0)),
        )

    private inner class EditorPageClient : WebViewClient() {

        override fun shouldInterceptRequest(
            view: WebView,
            request: WebResourceRequest,
        ): WebResourceResponse? {
            if (!allowNetworkImages && isRemote(request.url)) {
                return blockedRemoteResponse()
            }
            return assetLoader.shouldInterceptRequest(request.url)
        }

        override fun shouldOverrideUrlLoading(
            view: WebView,
            request: WebResourceRequest,
        ): Boolean = true

        override fun onReceivedError(
            view: WebView,
            request: WebResourceRequest,
            error: WebResourceError,
        ) {
            if (request.isForMainFrame) {
                Log.e(TAG, "editor page failed to load: ${error.errorCode}")
            }
        }

        @RequiresApi(Build.VERSION_CODES.O)
        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
            Log.e(TAG, "the editor render process died (crashed=${detail.didCrash()})")
            destroy()
            return true
        }
    }

    private inner class EditorPageChromeClient : WebChromeClient() {
        override fun onConsoleMessage(message: ConsoleMessage): Boolean {
            val text = "${message.message()} (${message.sourceId()}:${message.lineNumber()})"
            when (message.messageLevel()) {
                ConsoleMessage.MessageLevel.ERROR -> Log.e(TAG, text)
                ConsoleMessage.MessageLevel.WARNING -> Log.w(TAG, text)
                else -> Log.i(TAG, text)
            }
            return true
        }
    }

    private inner class Bridge {

        @JavascriptInterface
        fun ready() = fromEditorPage {
            ready = true
            pageReady.complete(Unit)
        }

        /**
         * The page reports the whole document. The bridge marshals a String as-is; the page
         * debounces, so this is not called once per keystroke on a large file.
         */
        @JavascriptInterface
        fun onChange(text: String) = fromEditorPage {
            onTextChanged(text)
        }

        /** The document changed, but is too large to send in one bridge call. */
        @JavascriptInterface
        fun onDirty() {
            fromEditorPage { this@EditorWebViewHost.onDirty() }
        }

        private inline fun fromEditorPage(crossinline action: () -> Unit) {
            scope.launch(Dispatchers.Main) {
                if (webView.url?.startsWith(PAGE_URL) == true) {
                    action()
                }
            }
        }
    }

    private companion object {
        const val TAG = "YanSuiWriterEditor"

        const val ORIGIN = "https://appassets.androidplatform.net"
        const val PAGE_URL = "$ORIGIN${ASSETS_PREFIX}editor/index.html"
        const val BRIDGE_NAME = "__yansuiBridge"

        const val READY_TIMEOUT_MS = 10_000L
        const val HTTP_NOT_FOUND = 404

        /** Below this, the page may push its whole text on every debounced change. */
        const val LIVE_TEXT_LIMIT_CHARS = 512 * 1024

        /** Each `evaluateJavascript` result stays well under the Binder transaction limit. */
        const val TEXT_CHUNK_CHARS = 256 * 1024

        /** The asset-loader origin, which is `https` but never leaves the device. */
        const val ASSET_HOST = "appassets.androidplatform.net"

        val LIGHT_BACKGROUND = Color.WHITE
        val DARK_BACKGROUND = Color.rgb(31, 31, 31)
        val SEPIA_BACKGROUND = Color.rgb(244, 236, 216)
    }
}
