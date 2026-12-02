package com.yansui.writer.webview

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.util.Base64
import android.webkit.WebResourceResponse
import androidx.webkit.WebViewAssetLoader
import java.io.ByteArrayInputStream
import java.io.File

/**
 * Serves images that the user selected through the system picker and whose read grant was
 * persisted.
 *
 * The page cannot load `content://` itself: `allowContentAccess` is off, and turning it on would
 * give every document the WebView's whole content-provider view. Instead the editor writes the
 * original `content://` link into the Markdown (so the link remains meaningful to other apps)
 * and the page asks this handler for the bytes through an opaque, same-origin URL.
 *
 * Only URIs with a persisted read grant are served. A document that invents a content URI it was
 * never granted gets a 404, not a provider read.
 */
internal class ContentImageResourceHandler(
    private val context: Context,
    private val onMiss: (String) -> Unit = {},
) : WebViewAssetLoader.PathHandler {

    private val resolver: ContentResolver = context.contentResolver

    @Suppress("ReturnCount", "ComplexCondition")
    override fun handle(path: String): WebResourceResponse {
        val encoded = path.trimStart('/')
        val uri = runCatching {
            val decoded = Base64.decode(
                encoded,
                Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
            )
            Uri.parse(String(decoded, Charsets.UTF_8))
        }.getOrNull()

        if (uri == null || (uri.scheme != "content" && uri.scheme != "file")) {
            onMiss("invalid image path")
            return notFound()
        }
        val body = if (uri.scheme == "file") {
            val file = uri.path?.let(::File)
            val cacheRoot = runCatching { context.cacheDir.canonicalPath }.getOrNull()
            val canonical = runCatching { file?.canonicalPath }.getOrNull()
            if (file == null || cacheRoot == null || canonical == null ||
                !canonical.startsWith("$cacheRoot/")
            ) {
                onMiss("file image outside cache: $uri")
                return notFound()
            }
            runCatching { file.inputStream() }.getOrNull()
        } else {
            val granted = resolver.persistedUriPermissions.any {
                it.isReadPermission && it.uri == uri
            }
            if (!granted) {
                onMiss("no persisted read grant for $uri")
                return notFound()
            }
            runCatching { resolver.openInputStream(uri) }.getOrNull()
        }
        if (body == null) {
            onMiss("unreadable content image $uri")
            return notFound()
        }
        val mime = if (uri.scheme == "file") {
            mimeForFile(uri.path.orEmpty())
        } else {
            runCatching { resolver.getType(uri) }.getOrNull() ?: "image/*"
        }
        return WebResourceResponse(
            mime,
            null,
            HTTP_OK,
            "OK",
            mapOf(
                "X-Content-Type-Options" to "nosniff",
                "Cache-Control" to "no-store",
            ),
            body,
        )
    }

    private fun mimeForFile(path: String): String = when (path.substringAfterLast('.', "").lowercase()) {
        "jpg", "jpeg" -> "image/jpeg"
        "gif" -> "image/gif"
        "webp" -> "image/webp"
        "svg" -> "image/svg+xml"
        "bmp" -> "image/bmp"
        "avif" -> "image/avif"
        else -> "image/png"
    }

    private fun notFound(): WebResourceResponse =
        WebResourceResponse(
            "text/plain",
            "utf-8",
            HTTP_NOT_FOUND,
            "Not Found",
            mapOf("X-Content-Type-Options" to "nosniff"),
            ByteArrayInputStream(ByteArray(0)),
        )

    private companion object {
        const val HTTP_OK = 200
        const val HTTP_NOT_FOUND = 404
    }
}

/** The asset-loader prefix used by [ContentImageResourceHandler]. */
internal const val IMAGE_PREFIX = "/__mdr_image/"
