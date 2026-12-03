package com.yansui.writer.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private const val DATASTORE_NAME = "yansui_writer_preferences"

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(
    name = DATASTORE_NAME
)

@Suppress("TooManyFunctions")
class PreferencesRepository private constructor(private val context: Context) {
    private object Keys {
        val LEGACY_THEME = stringPreferencesKey("theme")
        val APP_THEME_MODE = stringPreferencesKey("app_theme_mode")
        val READER_LIGHT_THEME = stringPreferencesKey("reader_light_theme")
        val READER_DARK_THEME = stringPreferencesKey("reader_dark_theme")
        val READING_FONT = stringPreferencesKey("reading_font")
        val CODE_FONT = stringPreferencesKey("code_font")
        val CUSTOM_READING_FONT_NAME = stringPreferencesKey("custom_reading_font_name")
        val CUSTOM_CODE_FONT_NAME = stringPreferencesKey("custom_code_font_name")
        val ALLOW_NETWORK_IMAGES = booleanPreferencesKey("allow_network_images")
        val WORKSPACE_TREE_URI = stringPreferencesKey("workspace_tree_uri")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val COACH_MARKS_COMPLETED = booleanPreferencesKey("coach_marks_completed")
        val HOME_TOUR_COMPLETED = booleanPreferencesKey("home_tour_completed")
        val EDITOR_TOUR_COMPLETED = booleanPreferencesKey("editor_tour_completed")
        val FILE_ACCESS_PREFERENCE = stringPreferencesKey("file_access_preference")
        val RECOVERY_CODE = stringPreferencesKey("recovery_code")
        val PINNED_WORKSPACE_FILES = stringSetPreferencesKey("pinned_workspace_files")
        val DEMO_DOCUMENT_URI = stringPreferencesKey("demo_document_uri")
        val FONT_SIZE = floatPreferencesKey("font_size")
        val LINE_HEIGHT = floatPreferencesKey("line_height")
        val TEXT_ALIGNMENT = stringPreferencesKey("text_alignment")
    }

    val preferences: Flow<UserPreferences> = context.dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(androidx.datastore.preferences.core.emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            val legacyTheme = prefs[Keys.LEGACY_THEME]?.let {
                runCatching { ReaderThemePreference.valueOf(it) }.getOrNull()
            }
            val appThemeMode = prefs[Keys.APP_THEME_MODE]?.let {
                runCatching { AppThemeModePreference.valueOf(it) }.getOrNull()
            }
                ?: when (legacyTheme) {
                    ReaderThemePreference.Amoled,
                    ReaderThemePreference.Dark -> AppThemeModePreference.Dark
                    ReaderThemePreference.Sepia,
                    ReaderThemePreference.Light -> AppThemeModePreference.Light
                    null -> AppThemeModePreference.System
                }
            val readerLightTheme = prefs[Keys.READER_LIGHT_THEME]?.let {
                runCatching { ReaderThemePreference.valueOf(it) }.getOrNull()
            }?.takeIf { it == ReaderThemePreference.Light || it == ReaderThemePreference.Sepia }
                ?: when (legacyTheme) {
                    ReaderThemePreference.Sepia -> ReaderThemePreference.Sepia
                    else -> ReaderThemePreference.Light
                }
            val readerDarkTheme = prefs[Keys.READER_DARK_THEME]?.let {
                runCatching { ReaderThemePreference.valueOf(it) }.getOrNull()
            }?.takeIf { it == ReaderThemePreference.Dark || it == ReaderThemePreference.Amoled }
                ?: when (legacyTheme) {
                    ReaderThemePreference.Amoled -> ReaderThemePreference.Amoled
                    else -> ReaderThemePreference.Dark
                }
            val readingFont = prefs[Keys.READING_FONT]?.let(::readReadingFont)
                ?: ReadingFontPreference.HarmonyOS
            val codeFont = prefs[Keys.CODE_FONT]?.let(::readCodeFont)
                ?: CodeFontPreference.OpenMonoMedium
            val fontSize = prefs[Keys.FONT_SIZE] ?: DEFAULT_FONT_SIZE_SP
            val lineHeight = prefs[Keys.LINE_HEIGHT] ?: DEFAULT_LINE_HEIGHT
            val alignment = prefs[Keys.TEXT_ALIGNMENT]?.let {
                runCatching { TextAlignmentPreference.valueOf(it) }.getOrNull()
            }
                ?: TextAlignmentPreference.Left

            UserPreferences(
                appThemeMode = appThemeMode,
                readerLightTheme = readerLightTheme,
                readerDarkTheme = readerDarkTheme,
                readingFont = readingFont,
                codeFont = codeFont,
                customReadingFontName = prefs[Keys.CUSTOM_READING_FONT_NAME],
                customCodeFontName = prefs[Keys.CUSTOM_CODE_FONT_NAME],
                allowNetworkImages = prefs[Keys.ALLOW_NETWORK_IMAGES] ?: true,
                workspaceTreeUri = prefs[Keys.WORKSPACE_TREE_URI],
                onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
                coachMarksCompleted = prefs[Keys.COACH_MARKS_COMPLETED] ?: false,
                homeTourCompleted = prefs[Keys.HOME_TOUR_COMPLETED]
                    ?: prefs[Keys.COACH_MARKS_COMPLETED] ?: false,
                editorTourCompleted = prefs[Keys.EDITOR_TOUR_COMPLETED]
                    ?: prefs[Keys.COACH_MARKS_COMPLETED] ?: false,
                fileAccessPreference = prefs[Keys.FILE_ACCESS_PREFERENCE]
                    ?.let { name -> runCatching { FileAccessPreference.valueOf(name) }.getOrNull() }
                    ?: FileAccessPreference.System,
                recoveryCode = prefs[Keys.RECOVERY_CODE],
                pinnedWorkspaceFiles = prefs[Keys.PINNED_WORKSPACE_FILES].orEmpty(),
                demoDocumentUri = prefs[Keys.DEMO_DOCUMENT_URI],
                fontSizeSp = fontSize,
                lineHeight = lineHeight,
                textAlignment = alignment
            )
        }

    suspend fun setAppThemeMode(themeMode: AppThemeModePreference) {
        context.dataStore.edit { it[Keys.APP_THEME_MODE] = themeMode.name }
    }

    suspend fun setReaderLightTheme(theme: ReaderThemePreference) {
        val safeTheme =
            if (theme == ReaderThemePreference.Sepia) ReaderThemePreference.Sepia else ReaderThemePreference.Light
        context.dataStore.edit { it[Keys.READER_LIGHT_THEME] = safeTheme.name }
    }

    suspend fun setReaderDarkTheme(theme: ReaderThemePreference) {
        val safeTheme =
            if (theme == ReaderThemePreference.Amoled) ReaderThemePreference.Amoled else ReaderThemePreference.Dark
        context.dataStore.edit { it[Keys.READER_DARK_THEME] = safeTheme.name }
    }

    suspend fun setReadingFont(font: ReadingFontPreference) {
        context.dataStore.edit { it[Keys.READING_FONT] = font.name }
    }

    suspend fun setCodeFont(font: CodeFontPreference) {
        context.dataStore.edit { it[Keys.CODE_FONT] = font.name }
    }

    suspend fun setCustomReadingFont(name: String?) {
        context.dataStore.edit {
            if (name == null) {
                it.remove(Keys.CUSTOM_READING_FONT_NAME)
            } else {
                it[Keys.CUSTOM_READING_FONT_NAME] = name
            }
        }
    }

    suspend fun setCustomCodeFont(name: String?) {
        context.dataStore.edit {
            if (name == null) {
                it.remove(Keys.CUSTOM_CODE_FONT_NAME)
            } else {
                it[Keys.CUSTOM_CODE_FONT_NAME] = name
            }
        }
    }

    suspend fun setAllowNetworkImages(enabled: Boolean) {
        context.dataStore.edit { it[Keys.ALLOW_NETWORK_IMAGES] = enabled }
    }

    suspend fun setWorkspaceTreeUri(uri: String?) {
        context.dataStore.edit {
            if (uri == null) {
                it.remove(Keys.WORKSPACE_TREE_URI)
            } else {
                it[Keys.WORKSPACE_TREE_URI] = uri
            }
        }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.dataStore.edit { it[Keys.ONBOARDING_COMPLETED] = completed }
    }

    suspend fun setCoachMarksCompleted(completed: Boolean) {
        context.dataStore.edit {
            it[Keys.COACH_MARKS_COMPLETED] = completed
            it[Keys.HOME_TOUR_COMPLETED] = completed
            it[Keys.EDITOR_TOUR_COMPLETED] = completed
        }
    }

    suspend fun setHomeTourCompleted(completed: Boolean) {
        context.dataStore.edit { it[Keys.HOME_TOUR_COMPLETED] = completed }
    }

    suspend fun setEditorTourCompleted(completed: Boolean) {
        context.dataStore.edit { it[Keys.EDITOR_TOUR_COMPLETED] = completed }
    }

    suspend fun setFileAccessPreference(preference: FileAccessPreference) {
        context.dataStore.edit { it[Keys.FILE_ACCESS_PREFERENCE] = preference.name }
    }

    suspend fun setRecoveryCode(code: String?) {
        context.dataStore.edit {
            if (code.isNullOrBlank()) {
                it.remove(Keys.RECOVERY_CODE)
            } else {
                it[Keys.RECOVERY_CODE] = code
            }
        }
    }

    suspend fun setPinnedWorkspaceFiles(uris: Set<String>) {
        context.dataStore.edit { it[Keys.PINNED_WORKSPACE_FILES] = uris }
    }

    suspend fun setDemoDocumentUri(uri: String?) {
        context.dataStore.edit {
            if (uri == null) {
                it.remove(Keys.DEMO_DOCUMENT_URI)
            } else {
                it[Keys.DEMO_DOCUMENT_URI] = uri
            }
        }
    }

    suspend fun setFontSize(sizeSp: Float) {
        context.dataStore.edit { it[Keys.FONT_SIZE] = sizeSp }
    }

    suspend fun setLineHeight(height: Float) {
        context.dataStore.edit { it[Keys.LINE_HEIGHT] = height }
    }

    suspend fun setTextAlignment(alignment: TextAlignmentPreference) {
        context.dataStore.edit { it[Keys.TEXT_ALIGNMENT] = alignment.name }
    }

    companion object {
        @Volatile
        private var instance: PreferencesRepository? = null

        fun getInstance(context: Context): PreferencesRepository {
            return instance ?: synchronized(this) {
                instance ?: PreferencesRepository(context.applicationContext).also { instance = it }
            }
        }

        /**
         * The old build offered Merriweather and a system serif. Neither ships any more, and a
         * stored preference must not turn into a crash on the first launch after the rename.
         */
        private fun readReadingFont(raw: String): ReadingFontPreference = when (raw) {
            "Merriweather", "SystemSerif" -> ReadingFontPreference.LxgwWenkai
            "MerriweatherSans", "SystemSans" -> ReadingFontPreference.HarmonyOS
            else -> runCatching { ReadingFontPreference.valueOf(raw) }
                .getOrDefault(ReadingFontPreference.LxgwWenkai)
        }

        private fun readCodeFont(raw: String): CodeFontPreference =
            runCatching { CodeFontPreference.valueOf(raw) }
                .getOrDefault(CodeFontPreference.OpenMonoMedium)
    }
}
