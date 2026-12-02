package com.yansui.writer.webview

import com.yansui.writer.data.CodeFontPreference
import com.yansui.writer.data.DEFAULT_FONT_SIZE_SP
import com.yansui.writer.data.DEFAULT_LINE_HEIGHT
import com.yansui.writer.data.ReaderThemePreference
import com.yansui.writer.data.ReadingFontPreference
import com.yansui.writer.data.UserPreferences
import org.json.JSONObject
import kotlin.math.roundToInt

private const val MIN_EDITOR_FONT_SIZE = 6
private const val MAX_EDITOR_FONT_SIZE = 96

/**
 * The editor page's typography and palette.
 *
 * Deliberately separate from [RendererSettings]: the editor draws source, so it wants the
 * reader's family and the code family as plain CSS stacks, a size in CSS pixels and a unitless
 * line-height, while the document renderer wants a theme enum and a line height already
 * multiplied out.
 */
data class EditorSettings(
    val theme: ReaderThemePreference,
    val fontFamily: String,
    val codeFontFamily: String,
    val fontSize: Int,
    val lineHeight: Float,
    val placeholder: String? = null,
    val customReadingFontUrl: String? = null,
    val customCodeFontUrl: String? = null,
    val allowNetworkImages: Boolean = false,
) {
    internal fun toJson(): JSONObject = JSONObject().apply {
        put(
            "theme",
            when (theme) {
                ReaderThemePreference.Light -> "light"
                ReaderThemePreference.Dark -> "dark"
                ReaderThemePreference.Sepia -> "sepia"
                ReaderThemePreference.Amoled -> "amoled"
            }
        )
        put("allowNetworkImages", allowNetworkImages)
        put("fontFamily", fontFamily)
        put("codeFontFamily", codeFontFamily)
        put("fontSize", fontSize)
        put("lineHeight", lineHeight.toDouble())
        placeholder?.let { put("placeholder", it) }
        customReadingFontUrl?.let { put("customReadingFontUrl", it) }
        customCodeFontUrl?.let { put("customCodeFontUrl", it) }
    }

    companion object {
        fun from(
            preferences: UserPreferences,
            theme: ReaderThemePreference,
            isMonospaced: Boolean,
            placeholder: String? = null,
            customReadingFontUrl: String? = null,
            customCodeFontUrl: String? = null,
        ): EditorSettings {
            val readingCustomUrl = customReadingFontUrl.takeIf {
                preferences.readingFont == ReadingFontPreference.Custom
            }
            val codeCustomUrl = customCodeFontUrl.takeIf {
                preferences.codeFont == CodeFontPreference.Custom
            }
            val reading = readingStack(preferences.readingFont, readingCustomUrl)
            val code = codeStack(preferences.codeFont, codeCustomUrl)
            val fontSize = preferences.fontSizeSp
                .takeIf { it.isFinite() }
                ?.roundToInt()
                ?: DEFAULT_FONT_SIZE_SP.roundToInt()
            val lineHeight = preferences.lineHeight
                .takeIf { it.isFinite() && it > 0f }
                ?: DEFAULT_LINE_HEIGHT
            return EditorSettings(
                theme = theme,
                // A source file is monospaced throughout; a Markdown document is prose with
                // code blocks, and those take the code family through the page's own style.
                fontFamily = if (isMonospaced) code else reading,
                codeFontFamily = code,
                fontSize = fontSize.coerceIn(MIN_EDITOR_FONT_SIZE, MAX_EDITOR_FONT_SIZE),
                lineHeight = lineHeight,
                placeholder = placeholder,
                customReadingFontUrl = readingCustomUrl,
                customCodeFontUrl = codeCustomUrl,
                allowNetworkImages = preferences.allowNetworkImages,
            )
        }
    }
}
