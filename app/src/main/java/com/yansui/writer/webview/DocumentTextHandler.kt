package com.yansui.writer.webview

import android.webkit.WebResourceResponse
import androidx.webkit.WebViewAssetLoader
import java.io.ByteArrayInputStream
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Serves the open document's text to the WebView over its own origin.
 *
 * `evaluateJavascript` carries its argument through a Binder transaction, and that has a hard
 * size ceiling. A JavaScript bundle, a large Markdown file or a minified HTML page can cross it,
 * and the result is not a slow render but a `TransactionTooLargeException` that takes the app
 * down. Fetching the text from an asset-loader path avoids the transaction entirely: the page
 * pulls a stream from the same origin, which is also what its CSP already allows.
 *
 * One document is held at a time. A page that is still fetching the previous one gets a 404 and
 * drops the result, because the page-side request sequence is what decides which document wins.
 */
internal class DocumentTextHandler : WebViewAssetLoader.PathHandler {

    private val documents = ConcurrentHashMap<String, String>()

    /** Stores [text] and returns the token the page should fetch. */
    fun put(text: String): String {
        val token = UUID.randomUUID().toString().replace("-", "")
        documents[token] = text
        // A reader, an editor preview and an export can each be in flight at once. Keep the
        // newest few rather than clearing the map: clearing would 404 a fetch already underway.
        if (documents.size > MAX_DOCUMENTS) {
            val oldest = documents.keys.firstOrNull { it != token }
            if (oldest != null) documents.remove(oldest)
        }
        return token
    }

    fun forget(token: String) {
        documents.remove(token)
    }

    override fun handle(path: String): WebResourceResponse {
        val token = path.trim('/').substringBefore('/')
        val text = documents[token]
            ?: return WebResourceResponse(
                "text/plain",
                "utf-8",
                HTTP_NOT_FOUND,
                "Not Found",
                NO_STORE,
                ByteArrayInputStream(ByteArray(0))
            )
        return WebResourceResponse(
            "text/plain",
            "utf-8",
            HTTP_OK,
            "OK",
            NO_STORE,
            ByteArrayInputStream(text.toByteArray(Charsets.UTF_8))
        )
    }

    private companion object {
        const val HTTP_OK = 200
        const val HTTP_NOT_FOUND = 404
        const val MAX_DOCUMENTS = 4
        val NO_STORE = mapOf("Cache-Control" to "no-store")
    }
}

internal const val TEXT_PREFIX = "/__mdr_text/"
