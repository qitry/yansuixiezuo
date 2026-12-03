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
    OpenMonoMedium,
    OpenMonoKinkyMedium,
    JetBrainsMono,
    SystemMono,
    Custom
}

enum class TextAlignmentPreference {
    Left,
    Justified
}

/** How the app reaches files outside its own sandbox. */
enum class FileAccessPreference {
    /** Android's Storage Access Framework picker. */
    System,
    /** MANAGE_EXTERNAL_STORAGE: ordinary paths under shared storage. */
    AllFiles,
    /** A root shell (`su`) for paths the app cannot read directly. */
    Root,
    /** Shizuku's shell for paths the app cannot read directly. */
    Shizuku
}

/**
 * The reader's typography defaults, named once because two places need them: the defaults on
 * [UserPreferences] and the fallbacks [PreferencesRepository] reads when the store holds nothing.
 */
const val DEFAULT_FONT_SIZE_SP = 14f
const val DEFAULT_LINE_HEIGHT = 1.2f

data class UserPreferences(
    val appThemeMode: AppThemeModePreference = AppThemeModePreference.System,
    val readerLightTheme: ReaderThemePreference = ReaderThemePreference.Light,
    val readerDarkTheme: ReaderThemePreference = ReaderThemePreference.Dark,
    val readingFont: ReadingFontPreference = ReadingFontPreference.HarmonyOS,
    val codeFont: CodeFontPreference = CodeFontPreference.OpenMonoMedium,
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
    val allowNetworkImages: Boolean = true,
    /** SAF tree URI or `file://` path selected as the workspace, or null. */
    val workspaceTreeUri: String? = null,
    /** First-run pages have been completed. */
    val onboardingCompleted: Boolean = false,
    /** The post-onboarding coach-mark tour has been completed or skipped. */
    val coachMarksCompleted: Boolean = false,
    /** The home tour has been completed or skipped. */
    val homeTourCompleted: Boolean = false,
    /** The editor tour has been completed or skipped. */
    val editorTourCompleted: Boolean = false,
    /** The file backend the user prefers when more than one is available. */
    val fileAccessPreference: FileAccessPreference = FileAccessPreference.System,
    /** The emergency recovery code shown during onboarding, used to wrap encrypted files. */
    val recoveryCode: String? = null,
    /** Workspace document URIs pinned to the top of the home list. */
    val pinnedWorkspaceFiles: Set<String> = emptySet(),
    /** URI of the demo document created by onboarding, used by the editor tour. */
    val demoDocumentUri: String? = null,
    val fontSizeSp: Float = DEFAULT_FONT_SIZE_SP,
    val lineHeight: Float = DEFAULT_LINE_HEIGHT,
    val textAlignment: TextAlignmentPreference = TextAlignmentPreference.Left
)
