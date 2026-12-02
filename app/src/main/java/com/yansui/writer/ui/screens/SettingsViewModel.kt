package com.yansui.writer.ui.screens

import android.app.Application
import android.net.Uri
import androidx.annotation.StringRes
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.yansui.writer.R
import com.yansui.writer.data.AppThemeModePreference
import com.yansui.writer.data.CodeFontPreference
import com.yansui.writer.data.CustomFontImportResult
import com.yansui.writer.data.CustomFontSlot
import com.yansui.writer.data.FileAccessPreference
import com.yansui.writer.data.CustomFontStore
import com.yansui.writer.data.PreferencesRepository
import com.yansui.writer.data.ReadingFontPreference
import com.yansui.writer.data.ReaderThemePreference
import com.yansui.writer.data.TextAlignmentPreference
import com.yansui.writer.data.UserPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class CustomFontUiState(
    val importingSlot: CustomFontSlot? = null,
    @StringRes val messageRes: Int? = null,
    val messageArg: String? = null
)

class SettingsViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = PreferencesRepository.getInstance(application)

    val preferences: StateFlow<UserPreferences> = repository.preferences
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(SHARING_STOP_TIMEOUT_MS), UserPreferences())

    private val _customFontState = MutableStateFlow(CustomFontUiState())
    val customFontState: StateFlow<CustomFontUiState> = _customFontState.asStateFlow()

    fun setAppThemeMode(theme: AppThemeModePreference) {
        viewModelScope.launch { repository.setAppThemeMode(theme) }
    }

    fun setUseDynamicColors(enabled: Boolean) {
        viewModelScope.launch { repository.setUseDynamicColors(enabled) }
    }

    fun setReaderLightTheme(theme: ReaderThemePreference) {
        viewModelScope.launch { repository.setReaderLightTheme(theme) }
    }

    fun setReaderDarkTheme(theme: ReaderThemePreference) {
        viewModelScope.launch { repository.setReaderDarkTheme(theme) }
    }

    fun setReadingFont(font: ReadingFontPreference) {
        viewModelScope.launch { repository.setReadingFont(font) }
    }

    fun setCodeFont(font: CodeFontPreference) {
        viewModelScope.launch { repository.setCodeFont(font) }
    }

    fun setAllowNetworkImages(enabled: Boolean) {
        viewModelScope.launch { repository.setAllowNetworkImages(enabled) }
    }

    fun setWorkspace(uri: Uri) {
        viewModelScope.launch { repository.setWorkspaceTreeUri(uri.toString()) }
    }

    fun setWorkspacePath(path: String) {
        viewModelScope.launch {
            repository.setWorkspaceTreeUri(Uri.fromFile(java.io.File(path)).toString())
        }
    }

    fun setFileAccessPreference(preference: FileAccessPreference) {
        viewModelScope.launch { repository.setFileAccessPreference(preference) }
    }

    fun clearWorkspace() {
        viewModelScope.launch { repository.setWorkspaceTreeUri(null) }
    }

    fun setFontSize(sizeSp: Float) {
        viewModelScope.launch { repository.setFontSize(sizeSp) }
    }

    fun setLineHeight(height: Float) {
        viewModelScope.launch { repository.setLineHeight(height) }
    }

    fun setTextAlignment(alignment: TextAlignmentPreference) {
        viewModelScope.launch { repository.setTextAlignment(alignment) }
    }

    /**
     * Copies the picked file into private storage, then points the matching setting at it.
     *
     * The copy is on IO and the preference write follows it, so a failed import leaves the old
     * font and the old preference untouched. A successful import selects the custom option:
     * picking a file is an explicit request to use it.
     */
    fun importCustomFont(slot: CustomFontSlot, uri: Uri) {
        if (_customFontState.value.importingSlot != null) return
        _customFontState.value = CustomFontUiState(importingSlot = slot)
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                CustomFontStore.import(getApplication(), slot, uri)
            }
            when (result) {
                is CustomFontImportResult.Success -> {
                    when (slot) {
                        CustomFontSlot.Reading -> {
                            repository.setCustomReadingFont(result.displayName)
                            repository.setReadingFont(ReadingFontPreference.Custom)
                        }
                        CustomFontSlot.Code -> {
                            repository.setCustomCodeFont(result.displayName)
                            repository.setCodeFont(CodeFontPreference.Custom)
                        }
                    }
                    _customFontState.value = CustomFontUiState()
                }
                CustomFontImportResult.TooLarge -> _customFontState.value = CustomFontUiState(
                    messageRes = R.string.settings_custom_font_too_large,
                    messageArg = (CustomFontStore.MAX_FONT_BYTES / (1024 * 1024)).toString()
                )
                CustomFontImportResult.Invalid -> _customFontState.value = CustomFontUiState(
                    messageRes = R.string.settings_custom_font_invalid
                )
                CustomFontImportResult.Failed -> _customFontState.value = CustomFontUiState(
                    messageRes = R.string.settings_custom_font_failed
                )
            }
        }
    }

    fun clearCustomFont(slot: CustomFontSlot) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { CustomFontStore.clear(getApplication(), slot) }
            when (slot) {
                CustomFontSlot.Reading -> {
                    repository.setCustomReadingFont(null)
                    if (preferences.value.readingFont == ReadingFontPreference.Custom) {
                        repository.setReadingFont(ReadingFontPreference.LxgwWenkai)
                    }
                }
                CustomFontSlot.Code -> {
                    repository.setCustomCodeFont(null)
                    if (preferences.value.codeFont == CodeFontPreference.Custom) {
                        repository.setCodeFont(CodeFontPreference.JetBrainsMono)
                    }
                }
            }
            _customFontState.value = CustomFontUiState()
        }
    }

    fun dismissCustomFontMessage() {
        _customFontState.value = _customFontState.value.copy(messageRes = null, messageArg = null)
    }

    companion object {
        fun factory(application: Application): ViewModelProvider.Factory {
            return object : ViewModelProvider.Factory {
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    if (modelClass.isAssignableFrom(SettingsViewModel::class.java)) {
                        @Suppress("UNCHECKED_CAST")
                        return SettingsViewModel(application) as T
                    }
                    throw IllegalArgumentException("Unknown ViewModel class")
                }
            }
        }
    }
}
