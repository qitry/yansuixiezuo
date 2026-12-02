package com.yansui.writer.data

enum class AppThemeModePreference {
    System,
    Light,
    Dark
}

enum class ReaderThemePreference {
    Light,
    Dark,
    Amoled,
    Sepia
}

enum class ReadingFontPreference {
    LxgwWenkai,
    HarmonyOS,
    Custom
}

enum class CodeFontPreference {
    JetBrainsMono,
    SystemMono,
    Custom
}

enum class TextAlignmentPreference {
    Left,
    Justified
}

/**
 * The reader's typography defaults, named once because two places need them: the defaults on
 * [UserPreferences] and the fallbacks [PreferencesRepository] reads when the store holds nothing.
 */
const val DEFAULT_FONT_SIZE_SP = 18f
const val DEFAULT_LINE_HEIGHT = 1.6f

data class UserPreferences(
    val appThemeMode: AppThemeModePreference = AppThemeModePreference.System,
    val useDynamicColors: Boolean = true,
    val readerLightTheme: ReaderThemePreference = ReaderThemePreference.Light,
    val readerDarkTheme: ReaderThemePreference = ReaderThemePreference.Dark,
    val readingFont: ReadingFontPreference = ReadingFontPreference.LxgwWenkai,
    val codeFont: CodeFontPreference = CodeFontPreference.JetBrainsMono,
    /**
     * The name of the font file the user imported for reading, or null when none has been
     * imported. The bytes live at a fixed path under the app's files directory; this is only
     * what the settings row shows and what tells the renderer a custom face exists.
     */
    val customReadingFontName: String? = null,
    val customCodeFontName: String? = null,
    /**
     * Opt-in. Remote images are blocked by default, because the app's promise is that opening a
     * document does not make a network request. Turning this on lets the WebView fetch `http(s)`
     * images while the setting stays enabled.
     */
    val allowNetworkImages: Boolean = false,
    /** SAF tree URI selected as the workspace, or null when no workspace is set. */
    val workspaceTreeUri: String? = null,
    /** First-run pages have been completed. */
    val onboardingCompleted: Boolean = false,
    /** The post-onboarding coach-mark tour has been completed or skipped. */
    val coachMarksCompleted: Boolean = false,
    /** URI of the demo document created by onboarding, used by the editor tour. */
    val demoDocumentUri: String? = null,
    val fontSizeSp: Float = DEFAULT_FONT_SIZE_SP,
    val lineHeight: Float = DEFAULT_LINE_HEIGHT,
    val textAlignment: TextAlignmentPreference = TextAlignmentPreference.Left
)
