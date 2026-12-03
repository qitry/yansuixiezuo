package com.yansui.writer.ui.reader

import android.annotation.SuppressLint
import android.os.Build
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import java.io.ByteArrayInputStream
import java.util.Locale

/**
 * A deliberately small HTML preview.
 *
 * It is not a browser. JavaScript is off, the file system is unreachable and every network
 * request is refused: an HTML file opened from a file manager is untrusted input, and previewing
 * it must not let it run code, read local files or phone home. Inline CSS, inline SVG and
 * `data:` images still render, which is what makes the preview useful for the documents this
 * app is likely to open.
 *
 * The page is loaded through `loadDataWithBaseURL` rather than a `file://` URL so the document
 * never gets file-system privileges in the first place.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun HtmlPreview(
    source: String,
    backgroundColor: ComposeColor,
    contentColor: ComposeColor,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val webView = remember(context) {
        WebView(context).apply {
            settings.javaScriptEnabled = false
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            @Suppress("DEPRECATION")
            settings.allowFileAccessFromFileURLs = false
            @Suppress("DEPRECATION")
            settings.allowUniversalAccessFromFileURLs = false
            settings.domStorageEnabled = false
            settings.setGeolocationEnabled(false)
            settings.mediaPlaybackRequiresUserGesture = true
            settings.builtInZoomControls = false
            settings.displayZoomControls = false
            settings.setSupportZoom(false)
            settings.loadsImagesAutomatically = true
            // No network, including remote stylesheets and tracking pixels. The document's
            // own inline assets still load.
            settings.blockNetworkLoads = true
            setBackgroundColor(backgroundColor.toArgb())
            webViewClient = PreviewClient()
        }
    }

    DisposableEffect(webView) {
        onDispose {
            webView.stopLoading()
            webView.destroy()
        }
    }

    LaunchedEffect(source, backgroundColor, contentColor) {
        webView.setBackgroundColor(backgroundColor.toArgb())
        // A tiny style layer keeps a plain HTML file readable in the app's dark palette while
        // letting the document's own CSS win wherever it says something.
        val chrome = """
            <style>
                :root { color-scheme: light dark; }
                html, body { background: transparent; }
                body { color: #${contentColor.toHex()}; }
            </style>
        """.trimIndent()
        webView.loadDataWithBaseURL(
            null,
            chrome + source,
            "text/html",
            "utf-8",
            null
        )
    }

    AndroidView(
        factory = { webView },
        modifier = modifier.fillMaxSize()
    )
}

private class PreviewClient : WebViewClient() {

    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean = true

    override fun shouldInterceptRequest(
        view: WebView,
        request: WebResourceRequest,
    ): WebResourceResponse? {
        val scheme = request.url.scheme?.lowercase()
        if (scheme == "http" || scheme == "https") return blocked()
        return null
    }

    @RequiresApi(Build.VERSION_CODES.O)
    override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
        view.destroy()
        return true
    }

    private fun blocked(): WebResourceResponse = WebResourceResponse(
        "text/plain",
        "utf-8",
        HTTP_FORBIDDEN,
        "Forbidden",
        mapOf("Cache-Control" to "no-store"),
        ByteArrayInputStream(ByteArray(0))
    )
}

private const val HTTP_FORBIDDEN = 403
private const val COLOR_CHANNEL_MAX = 255f

private fun ComposeColor.toArgb(): Int = android.graphics.Color.argb(
    (alpha * COLOR_CHANNEL_MAX).toInt(),
    (red * COLOR_CHANNEL_MAX).toInt(),
    (green * COLOR_CHANNEL_MAX).toInt(),
    (blue * COLOR_CHANNEL_MAX).toInt()
)

private fun ComposeColor.toHex(): String = String.format(
    Locale.US,
    "%02X%02X%02X",
    (red * COLOR_CHANNEL_MAX).toInt(),
    (green * COLOR_CHANNEL_MAX).toInt(),
    (blue * COLOR_CHANNEL_MAX).toInt()
)
