package com.yansui.writer.webview

import com.yansui.writer.data.CodeFontPreference
import com.yansui.writer.data.ReaderThemePreference
import com.yansui.writer.data.ReadingFontPreference
import com.yansui.writer.data.UserPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The app's reader preferences as the renderer's settings. The unit mismatch on line height is
 * the one that would be invisible until a device showed it.
 */
class ReaderRendererSettingsTest {

    private fun settings(
        preferences: UserPreferences = UserPreferences(),
        isDark: Boolean = false,
        wrap: Boolean = true,
    ) = rendererSettingsFor(preferences, isDark, wrap)

    @Test
    fun `line height crosses as pixels, not as the multiplier`() {
        val result = settings(UserPreferences(fontSizeSp = 20f, lineHeight = 1.5f))

        assertEquals(20, result.fontSize)
        // 1.5 would be read as 1.5px and clamped away to the host default.
        assertEquals(30, result.lineHeight)
    }

    @Test
    fun `an extreme font size is clamped into the range the page accepts`() {
        // `parseConfig` drops an out-of-range value and falls back per setting, so an unclamped
        // 400 would silently become the 16px host default rather than the largest legal size.
        assertEquals(96, settings(UserPreferences(fontSizeSp = 400f)).fontSize)
        assertEquals(6, settings(UserPreferences(fontSizeSp = 1f)).fontSize)
    }

    @Test
    fun `line height is clamped independently of the size that produced it`() {
        assertEquals(200, settings(UserPreferences(fontSizeSp = 96f, lineHeight = 4f)).lineHeight)
    }

    @Test
    fun `sepia reads as light and amoled as dark, the only two palettes there are`() {
        val sepia = UserPreferences(readerLightTheme = ReaderThemePreference.Sepia)
        val amoled = UserPreferences(readerDarkTheme = ReaderThemePreference.Amoled)

        assertEquals(RendererTheme.LIGHT, settings(sepia, isDark = false).theme)
        assertEquals(RendererTheme.DARK, settings(amoled, isDark = true).theme)
    }

    @Test
    fun `the theme is stated, never left to the page to guess`() {
        // SYSTEM would follow the WebView's own prefers-color-scheme and ignore the reader's
        // in-app dark override.
        assertEquals(RendererTheme.LIGHT, settings(isDark = false).theme)
        assertEquals(RendererTheme.DARK, settings(isDark = true).theme)
    }

    @Test
    fun `the bundled family is named first, and the stack still ends in a generic`() {
        val wenkai = settings(UserPreferences(readingFont = ReadingFontPreference.LxgwWenkai))

        assertTrue(wenkai.fontFamily!!.startsWith("\"LXGW WenKai Lite\","))
        // The generic is not vestigial now that the font is served: the page falls back per
        // family, so a face whose fetch fails lands on something the phone has.
        assertTrue(wenkai.fontFamily!!.endsWith("serif"))
    }

    @Test
    fun `a custom font only reaches the page when an imported file exists`() {
        val missing = settings(UserPreferences(readingFont = ReadingFontPreference.Custom))
        assertTrue(missing.fontFamily!!.startsWith("\"LXGW WenKai Lite\","))
        assertEquals(null, missing.customReadingFontUrl)

        val imported = rendererSettingsFor(
            UserPreferences(
                readingFont = ReadingFontPreference.Custom,
                codeFont = CodeFontPreference.Custom
            ),
            isDark = false,
            isCodeBlockWrapEnabled = true,
            customReadingFontUrl = "/__mdr_fonts/custom_reading.ttf?v=1",
            customCodeFontUrl = "/__mdr_fonts/custom_code.ttf?v=2"
        )
        assertTrue(imported.fontFamily!!.startsWith("\"Yansui Custom Reading\","))
        assertTrue(imported.codeFontFamily!!.startsWith("\"Yansui Custom Code\","))
        assertEquals("/__mdr_fonts/custom_reading.ttf?v=1", imported.customReadingFontUrl)
        assertEquals("/__mdr_fonts/custom_code.ttf?v=2", imported.customCodeFontUrl)
    }

    @Test
    fun `the code font travels as its own setting`() {
        // Not a `config.ts` key — fenced code takes `--vscode-editor-font-family` from the theme
        // shim, so this one is the host's and `android-host.js` reads it off the raw payload.
        // A null here is a code-font preference that silently does nothing in rendered Markdown.
        val jetBrains = settings(UserPreferences(codeFont = CodeFontPreference.JetBrainsMono))

        assertTrue(jetBrains.codeFontFamily!!.startsWith("\"JetBrains Mono\","))
        assertTrue(jetBrains.codeFontFamily!!.endsWith("monospace"))
        assertTrue(settings(UserPreferences(codeFont = CodeFontPreference.SystemMono))
            .codeFontFamily!!.startsWith("\"Roboto Mono\""))
    }

    @Test
    fun `the code block wrap toggle drives word wrap`() {
        assertTrue(settings(wrap = true).wordWrap)
        assertEquals(false, settings(wrap = false).wordWrap)
    }
}
