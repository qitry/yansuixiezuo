package com.yansui.writer.webview

import org.json.JSONObject

/** How the document decides between the light and dark VS Code palettes. */
enum class RendererTheme(internal val wire: String) {
    LIGHT("light"),
    DARK("dark"),
    SEPIA("sepia"),
    AMOLED("amoled"),

    /** Follows the WebView's `prefers-color-scheme`, which follows the system. */
    SYSTEM("system"),
}

/**
 * The renderer settings the Android host drives.
 *
 * A deliberately small slice of the shared renderer's configuration — the fields the app has an
 * opinion about today, plus [codeFontFamily], which is this host's alone. The wire format is the
 * object `config.ts` persists, and the page validates every value again through `parseConfig` on
 * the way in: an out-of-range font size falls back to the host default for that one setting
 * rather than rendering something unreadable.
 *
 * A null means "leave the host default alone". `android-host.js` sets phone-appropriate
 * typography through `setHostDefaults`, and an absent key is not overwritten by `parseConfig` —
 * so the app only has to state what it actually wants to change.
 */
data class RendererSettings(
    val theme: RendererTheme = RendererTheme.SYSTEM,
    val wordWrap: Boolean = true,
    val fontSize: Int? = null,
    val lineHeight: Int? = null,
    val fontFamily: String? = null,
    /**
     * The monospace stack for fenced code.
     *
     * The one field here that is **not** part of the shared configuration. Code takes its font
     * from `--vscode-editor-font-family`, which the vendored theme shim declares as a palette
     * value, so there is no `config.ts` key to fill — `parseConfig` drops this one and
     * `android-host.js` reads it off the raw payload instead. It is here rather than in a second
     * call because it is a reader setting like the other four, and it changes with them.
     */
    val codeFontFamily: String? = null,
    /**
     * The same exception as [codeFontFamily], for the user's imported font files.
     *
     * The page declares these faces itself because their bytes are in app storage rather than
     * `res/font/`, and the URL carries a version query so replacing a file cannot leave the
     * WebView's font cache serving the old one. Null means the user has not imported a font.
     */
    val customReadingFontUrl: String? = null,
    val customCodeFontUrl: String? = null,
    /** Opt-in; the WebView client blocks remote image requests while this is false. */
    val allowNetworkImages: Boolean = false,
) {
    internal fun toJson(): JSONObject = JSONObject().apply {
        put("theme", theme.wire)
        put("wordWrap", wordWrap)
        put("allowNetworkImages", allowNetworkImages)
        fontSize?.let { put("fontSize", it) }
        lineHeight?.let { put("lineHeight", it) }
        fontFamily?.let { put("fontFamily", it) }
        codeFontFamily?.let { put("codeFontFamily", it) }
        customReadingFontUrl?.let { put("customReadingFontUrl", it) }
        customCodeFontUrl?.let { put("customCodeFontUrl", it) }
    }
}
