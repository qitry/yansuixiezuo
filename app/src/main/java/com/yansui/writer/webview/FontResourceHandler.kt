package com.yansui.writer.webview

import android.content.Context
import android.webkit.WebResourceResponse
import androidx.webkit.WebViewAssetLoader
import com.yansui.writer.R
import com.yansui.writer.data.CustomFontSlot
import com.yansui.writer.data.CustomFontStore
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream

/**
 * Serves the app's bundled reading fonts to the page.
 *
 * The fonts live in `res/font/`, which is where the platform wants them: Compose's typography
 * and the raw-text reader both reach them through `R.font`, and a `TextView` cannot load a
 * typeface out of `assets/` without being handed one. But the page can only fetch what a
 * [WebViewAssetLoader] handler serves, so without this the reading-font setting had no effect on
 * rendered Markdown at all — the CSS named a family, nothing supplied it, and the stack fell
 * straight through to a generic.
 *
 * ### Why a handler of our own
 *
 * [WebViewAssetLoader.ResourcesPathHandler] over `res/` is the obvious answer, and it resolves
 * names with `Resources.getIdentifier` — a lookup by string, in a release build that has
 * `shrinkResources` on. In the release APK these files are renamed, so a name is already the
 * *only* way to address them and it is the thing a shrinker is entitled to take. It also opens
 * the door to every resource the app has, by name, for the sake of a handful of files. A fixed
 * table of ids costs nothing and is the whole door.
 *
 * ### Custom fonts
 *
 * A user-imported font is not in `res/font/`; it is a file this app copied into its private
 * storage. Those two routes are deliberately kept apart in the table below, so the bundled set
 * stays a compile-time fact and the custom pair is looked up on every request — a font imported
 * while the reader is open has to be visible without rebuilding the WebView.
 *
 * ### The other half is in the page
 *
 * Serving bytes is not enough — CSS has to declare the families. Those `@font-face` rules are in
 * `android-host.html`, not in any vendored stylesheet, because **which fonts a host bundles is
 * host business**: desktop ships none of these and would have to serve them from somewhere else
 * if it did. [BUNDLED_FONTS] and that block are one fact in two files, and `BundledFontsTest` is
 * what stops them drifting apart.
 */
internal class FontResourceHandler(
    private val context: Context,
    private val onMiss: (String) -> Unit = {},
) : WebViewAssetLoader.PathHandler {

    override fun handle(path: String): WebResourceResponse {
        val name = path.trimStart('/')
        val bundled = BUNDLED_FONTS[name]
        if (bundled != null) return bundledResponse(path, bundled)

        val slot = CUSTOM_FONTS[name]
        if (slot == null) {
            onMiss(path)
            return notFound()
        }
        return customResponse(path, slot)
    }

    private fun bundledResponse(path: String, id: Int): WebResourceResponse {
        val body = runCatching { context.resources.openRawResource(id) }.getOrNull()
        if (body == null) {
            onMiss("$path — no such resource")
            return notFound()
        }
        return WebResourceResponse(MIME_TYPE, null, HTTP_OK, "OK", HEADERS, body)
    }

    private fun customResponse(path: String, slot: CustomFontSlot): WebResourceResponse {
        val file = CustomFontStore.fontFile(context, slot)
        if (!file.isFile || file.length() <= 0) {
            onMiss("$path — not imported")
            return notFound()
        }
        val body = runCatching { FileInputStream(file) }.getOrNull()
        if (body == null) {
            onMiss("$path — unreadable")
            return notFound()
        }
        return WebResourceResponse(
            customMimeType(file),
            null,
            HTTP_OK,
            "OK",
            CUSTOM_HEADERS,
            body,
        )
    }

    private fun notFound(): WebResourceResponse =
        WebResourceResponse(
            "text/plain", "utf-8", HTTP_NOT_FOUND, "Not Found",
            HEADERS, ByteArrayInputStream(ByteArray(0)),
        )

    internal companion object {

        /**
         * The served set, as URL name -> resource. Nothing else is reachable.
         *
         * Names match the resource names so a grep for either finds both. Only the weights the
         * app actually bundles are here: there is no italic of any of them, so emphasis is
         * synthesised by the WebView — the same skew the `TextView` reader has always drawn, and
         * not a regression.
         */
        val BUNDLED_FONTS = mapOf(
            "lxgw_wenkai_regular.ttf" to R.font.lxgw_wenkai_regular,
            "lxgw_wenkai_medium.ttf" to R.font.lxgw_wenkai_medium,
            "harmonyos_sans_sc_regular.ttf" to R.font.harmonyos_sans_sc_regular,
            "harmonyos_sans_sc_bold.ttf" to R.font.harmonyos_sans_sc_bold,
            "jetbrains_mono_regular.ttf" to R.font.jetbrains_mono_regular,
            "openmono_medium.ttf" to R.font.openmono_medium,
            "openmono_kinky_medium.ttf" to R.font.openmono_kinky_medium,
        )

        /** URL name -> the slot whose imported file answers for it. */
        val CUSTOM_FONTS = mapOf(
            "custom_reading.ttf" to CustomFontSlot.Reading,
            "custom_code.ttf" to CustomFontSlot.Code,
        )

        private const val MIME_TYPE = "font/ttf"

        const val HTTP_OK = 200
        const val HTTP_NOT_FOUND = 404

        private const val HEADER_BYTES = 4
        private const val MAGIC_OPENTYPE = 0x4F54544F
        private const val MAGIC_COLLECTION = 0x74746366

        /**
         * `nosniff` for the same reason [DocumentResourceHandler] states it: the type here is
         * asserted, and sniffing is how an asserted type becomes a different one.
         */
        val HEADERS = mapOf("X-Content-Type-Options" to "nosniff")

        /**
         * `no-store` for the custom pair. The URL carries a version query, but a WebView that
         * ignores it must still not serve yesterday's face after the user replaces a font.
         */
        val CUSTOM_HEADERS = HEADERS + mapOf("Cache-Control" to "no-store")

        private fun customMimeType(file: File): String {
            val header = ByteArray(HEADER_BYTES)
            val read = runCatching { FileInputStream(file).use { it.read(header) } }.getOrDefault(0)
            if (read < HEADER_BYTES) return MIME_TYPE
            val magic = java.nio.ByteBuffer.wrap(header).int
            return when (magic) {
                MAGIC_OPENTYPE -> "font/otf"
                MAGIC_COLLECTION -> "font/collection"
                else -> MIME_TYPE
            }
        }
    }
}

/**
 * The [WebViewAssetLoader] prefix the bundled fonts are served under.
 *
 * Deliberately not inside [RESOURCE_PREFIX]. Every path there names something the user adopted
 * through SAF, and an app resource is not that — sharing the prefix would mean
 * [SafPathSpace] having a branch for paths that are not virtual paths at all.
 *
 * Shared with the `@font-face` rules in `android-host.html`, which name it as an absolute path.
 */
internal const val FONT_PREFIX = "/__mdr_fonts/"
