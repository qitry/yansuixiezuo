package com.yansui.writer.webview

import com.yansui.writer.data.CodeFontPreference
import com.yansui.writer.data.DEFAULT_LINE_HEIGHT
import com.yansui.writer.data.ReaderThemePreference
import com.yansui.writer.data.ReadingFontPreference
import com.yansui.writer.data.UserPreferences
import kotlin.math.roundToInt

/**
 * The reader's stored preferences, as the settings the renderer understands.
 *
 * One of the app's settings still does not survive the trip, and it is deliberate rather than
 * overlooked: **Sepia and AMOLED have no palette in the renderer.** It ships VS Code's two,
 * `vscode-light` and `vscode-dark`, and [RendererTheme] says so. Sepia reads as light and AMOLED
 * as dark until a third and fourth palette are written — and they belong in the *desktop* repo's
 * `document-overrides.css`, since this app only vendors a copy of it.
 *
 * The fonts do arrive now. Both stacks below name a bundled family first, [FontResourceHandler]
 * serves it out of `res/font/`, and `android-host.html` declares the `@font-face` rules that join
 * the two. **Each stack still ends in a generic**, and that is not vestigial: the page falls back
 * per family, so a font whose fetch fails degrades to something a phone actually has rather than
 * to the WebView's default.
 *
 * Custom fonts are the exception to "bundled": their bytes live in the app's private storage, so
 * the URL is passed through to the page, which declares the face at runtime. A null URL means the
 * user has not imported one, and the stack falls back to the bundled default.
 */
fun rendererSettingsFor(
    preferences: UserPreferences,
    theme: ReaderThemePreference,
    isCodeBlockWrapEnabled: Boolean,
    customReadingFontUrl: String? = null,
    customCodeFontUrl: String? = null,
): RendererSettings {
    // `fontSize` and `lineHeight` are both CSS pixels over there, where the app holds a size in
    // sp and a *multiplier*. Sending the multiplier would be a line height of 2px.
    val fontSize = preferences.fontSizeSp
        .takeIf { it.isFinite() }
        ?.roundToInt()
        ?.coerceIn(MIN_FONT_SIZE, MAX_FONT_SIZE)
        ?: MIN_FONT_SIZE
    val safeLineHeight = preferences.lineHeight
        .takeIf { it.isFinite() && it > 0f }
        ?: DEFAULT_LINE_HEIGHT
    val lineHeight = (fontSize * safeLineHeight).roundToInt()
    val readingCustomUrl = customReadingFontUrl.takeIf {
        preferences.readingFont == ReadingFontPreference.Custom
    }
    val codeCustomUrl = customCodeFontUrl.takeIf {
        preferences.codeFont == CodeFontPreference.Custom
    }
    return RendererSettings(
        theme = when (theme) {
            ReaderThemePreference.Light -> RendererTheme.LIGHT
            ReaderThemePreference.Dark -> RendererTheme.DARK
            ReaderThemePreference.Sepia -> RendererTheme.SEPIA
            ReaderThemePreference.Amoled -> RendererTheme.AMOLED
        },
        wordWrap = isCodeBlockWrapEnabled,
        fontSize = fontSize,
        lineHeight = lineHeight.coerceIn(MIN_LINE_HEIGHT, MAX_LINE_HEIGHT),
        fontFamily = readingStack(preferences.readingFont, readingCustomUrl),
        codeFontFamily = codeStack(preferences.codeFont, codeCustomUrl),
        customReadingFontUrl = readingCustomUrl,
        customCodeFontUrl = codeCustomUrl,
        allowNetworkImages = preferences.allowNetworkImages,
    )
}

/**
 * The body stack. It does not reach fenced code, which takes its font from
 * `--vscode-editor-font-family` in the vendored theme — hence [codeStack] as a second setting
 * rather than one family for the whole document.
 */
internal fun readingStack(
    font: ReadingFontPreference,
    customUrl: String?,
): String = when (font) {
    ReadingFontPreference.LxgwWenkai ->
        "\"LXGW WenKai Lite\", \"LXGW WenKai\", \"HarmonyOS Sans SC\", \"Noto Serif CJK SC\", serif"
    ReadingFontPreference.HarmonyOS ->
        "\"HarmonyOS Sans SC\", system-ui, \"Roboto\", \"Noto Sans\", sans-serif"
    ReadingFontPreference.Custom ->
        if (customUrl != null) {
            "\"Yansui Custom Reading\", \"LXGW WenKai Lite\", \"HarmonyOS Sans SC\", serif"
        } else {
            "\"LXGW WenKai Lite\", \"HarmonyOS Sans SC\", \"Noto Serif CJK SC\", serif"
        }
}

/**
 * The stack for fenced code, which the page applies over the theme's own monospace value.
 *
 * `SystemMono` deliberately keeps `"Roboto Mono"` ahead of the generic even though it is the
 * *system* choice: `monospace` on Android resolves to Droid Sans Mono on older builds, and the
 * point of the setting is "not the bundled font", not "the oldest font on the device".
 */
internal fun codeStack(
    font: CodeFontPreference,
    customUrl: String? = null,
): String = when (font) {
    CodeFontPreference.OpenMonoMedium -> "\"OpenMono\", \"Roboto Mono\", monospace"
    CodeFontPreference.OpenMonoKinkyMedium -> "\"OpenMono Kinky\", \"Roboto Mono\", monospace"
    CodeFontPreference.JetBrainsMono -> "\"JetBrains Mono\", \"Roboto Mono\", monospace"
    CodeFontPreference.SystemMono -> "\"Roboto Mono\", monospace"
    CodeFontPreference.Custom ->
        if (customUrl != null) {
            "\"Yansui Custom Code\", \"OpenMono\", monospace"
        } else {
            "\"OpenMono\", monospace"
        }
}

// The page validates again through `parseConfig` and falls back per setting, so a value outside
// these would be silently replaced by the host default rather than refused. Clamping here means
// an extreme reader setting stays extreme instead of snapping back to 16px.
private const val MIN_FONT_SIZE = 6
private const val MAX_FONT_SIZE = 96
private const val MIN_LINE_HEIGHT = 8
private const val MAX_LINE_HEIGHT = 200
