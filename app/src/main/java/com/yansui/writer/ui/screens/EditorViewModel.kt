package com.yansui.writer.ui.screens

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.annotation.StringRes
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.yansui.writer.R
import com.yansui.writer.file.DocumentSource
import com.yansui.writer.file.EncryptedDocumentException
import com.yansui.writer.file.EncryptedDocumentStore
import com.yansui.writer.file.FileTooLargeException
import com.yansui.writer.file.DecodedText
import com.yansui.writer.file.TextEncoding
import com.yansui.writer.file.TextCodec
import com.yansui.writer.file.tryTakePersistablePermission
import com.yansui.writer.data.AppThemeModePreference
import com.yansui.writer.data.ReaderThemePreference
import com.yansui.writer.data.PreferencesRepository
import com.yansui.writer.data.RecentFilesRepository
import com.yansui.writer.data.UserPreferences
import com.yansui.writer.file.DocumentType
import com.yansui.writer.file.DocumentTypeResolver
import com.yansui.writer.format.DocumentFormat
import com.yansui.writer.format.FormatCapabilities
import com.yansui.writer.format.FormatRegistry
import com.yansui.writer.format.ReaderContent
import com.yansui.writer.ui.UiMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

/** Default for a format that has nothing more specific to ask the picker for. */
private const val PLAIN_TEXT_MIME = "text/plain"

enum class EditorTab { Edit, Preview }

sealed class SaveResult {
    data object Success : SaveResult()
    data object NoPermission : SaveResult()

    /**
     * The document was decoded lossily, so its bytes cannot be reproduced. Writing would
     * save the replacement characters over whatever the original bytes were. Save As is
     * the remedy: a new file, honestly UTF-8, with the original left alone.
     */
    data object UnknownEncoding : SaveResult()
}

data class EditorUiState(
    val isLoading: Boolean = true,
    val fileName: String = "",
    /** The document's source. The editor page is the authority; this is its latest report. */
    val text: String = "",
    /** What the editor may offer, decided by the document's format rather than by its type. */
    val capabilities: FormatCapabilities = FormatCapabilities(),
    /** What an empty document of this format invites the user to type. */
    @StringRes val placeholderRes: Int = R.string.editor_placeholder_text,
    /** The MIME type Save As asks the system picker for. */
    val creationMimeType: String = PLAIN_TEXT_MIME,
    /** The CodeMirror language id for this document, e.g. `javascript` or `markdown`. */
    val editorLanguage: String = "plaintext",
    val isModified: Boolean = false,
    val isSaving: Boolean = false,
    val saveResult: SaveResult? = null,
    val previewText: ReaderContent? = null,
    /**
     * Which palette the preview renders in — the app's theme mode, resolved against the system.
     *
     * Published rather than read off `isSystemInDarkTheme()` at the pane, which is what the
     * Markwon preview did: that ignores an explicit Light or Dark setting, so a document could
     * render in the opposite palette to the app around it.
     */
    val previewTheme: ReaderThemePreference = ReaderThemePreference.Light,
    /** Null once a document has loaded means it cannot be written back — see [SaveResult.UnknownEncoding]. */
    val encoding: TextEncoding? = null,
    val activeTab: EditorTab = EditorTab.Edit,
    val userPreferences: UserPreferences = UserPreferences(),
    val errorMessage: UiMessage? = null,
    val needsPassword: Boolean = false,
    val passwordError: Boolean = false,
)

class EditorViewModel(
    application: Application,
    private val initialUri: String?
) : AndroidViewModel(application) {

    private val repository = PreferencesRepository.getInstance(application)
    private val recentFilesRepository = RecentFilesRepository.getInstance(application)
    private var currentUri: String? = initialUri
    private var documentPassword: String? = null
    private var documentRecoveryCode: String? = null
    private var encryptedDocument = false
    private var systemDarkTheme = false
    private val formats = FormatRegistry()
    private var format: DocumentFormat? = null

    private val _uiState = MutableStateFlow(EditorUiState())
    val uiState: StateFlow<EditorUiState> = _uiState.asStateFlow()

    init {
        observePreferences()
        if (initialUri != null) {
            loadContent()
        } else {
            // No document to resolve a type from, and this app's default is Markdown.
            _uiState.value = _uiState.value
                .withFormat(formats.formatFor(DocumentType.Markdown))
                .copy(
                    isLoading = false,
                    fileName = UNTITLED_MARKDOWN,
                    encoding = TextEncoding.Utf8
                )
        }
    }

    fun onSystemDarkThemeChanged(isDark: Boolean) {
        if (systemDarkTheme == isDark) return
        systemDarkTheme = isDark
        _uiState.value = _uiState.value.copy(previewTheme = previewTheme())
    }

    private fun observePreferences() {
        viewModelScope.launch {
            repository.preferences.collect { prefs ->
                _uiState.value = _uiState.value.copy(
                    userPreferences = prefs,
                    previewTheme = previewTheme(prefs)
                )
            }
        }
    }

    @Suppress("CyclomaticComplexMethod")
    private fun loadContent(
        password: String? = null,
        recoveryCode: String? = null,
    ) {
        viewModelScope.launch {
            val uri = Uri.parse(initialUri)
            val fileName = resolveFileName(uri)
                ?: getApplication<Application>().getString(R.string.untitled)
            var tooLarge = false
            var encrypted = false
            val decoded = try {
                readDocument(uri, password, recoveryCode)
            } catch (e: CancellationException) {
                throw e
            } catch (_: EncryptedDocumentException) {
                encrypted = true
                null
            } catch (_: FileTooLargeException) {
                tooLarge = true
                null
            // The three ways a document refuses to be read, told apart nowhere else because
            // the editor offers the same thing for all of them: a message and an empty buffer.
            } catch (_: SecurityException) {
                null
            } catch (_: IOException) {
                null
            } catch (_: IllegalArgumentException) {
                null
            }
            if (encrypted) {
                _uiState.value = _uiState.value.withFormatFor(fileName).copy(
                    isLoading = false,
                    fileName = fileName,
                    text = "",
                    needsPassword = true,
                    passwordError = password != null || recoveryCode != null,
                    errorMessage = null
                )
                return@launch
            }
            _uiState.value = _uiState.value.withFormatFor(fileName).copy(
                isLoading = false,
                fileName = fileName,
                text = decoded?.text ?: "",
                encoding = decoded?.encoding,
                needsPassword = false,
                passwordError = false,
                errorMessage = when {
                    tooLarge -> UiMessage(R.string.editor_error_file_too_large)
                    decoded == null -> UiMessage(R.string.editor_error_read_failed)
                    else -> null
                }
            )
            if (decoded != null) {
                recentFilesRepository.recordOpen(uri.toString(), fileName)
            }
        }
    }

    fun unlock(password: String, useRecoveryCode: Boolean) {
        loadContent(
            password = password.takeUnless { useRecoveryCode },
            recoveryCode = password.takeIf { useRecoveryCode }
        )
    }

    fun dismissPasswordPrompt() {
        _uiState.value = _uiState.value.copy(
            needsPassword = false,
            passwordError = false,
            errorMessage = UiMessage(R.string.viewer_encrypted_locked)
        )
    }

    fun onTextChanged(text: String) {
        _uiState.value = _uiState.value.copy(text = text, isModified = true)
        if (isPreviewShowing()) {
            viewModelScope.launch { renderPreview(text) }
        }
    }

    /**
     * The page's text is too large to send across the bridge on every keystroke, so it only
     * reports that it changed. The text is requested in chunks when it is actually needed.
     */
    fun onEditorDirty() {
        if (!_uiState.value.isModified) {
            _uiState.value = _uiState.value.copy(isModified = true)
        }
    }

    fun completeEditorTour() {
        viewModelScope.launch { repository.setEditorTourCompleted(true) }
    }

    fun onTabChanged(tab: EditorTab) {
        _uiState.value = _uiState.value.copy(activeTab = tab)
        if (tab == EditorTab.Preview && _uiState.value.capabilities.hasEditorPreview) {
            viewModelScope.launch { renderPreview(_uiState.value.text) }
        }
    }

    /**
     * Writes the document, optionally with text read straight out of the editor.
     *
     * The save button asks the page for its current text first, because the page's change
     * report is debounced and a tap immediately after a keystroke must not save the previous
     * version.
     */
    fun save(textOverride: String? = null) {
        val uri = Uri.parse(currentUri ?: return)
        val content = textOverride ?: _uiState.value.text
        // Refuse rather than guess. The read was lossy, so UTF-8 here would write replacement
        // characters over bytes we never understood.
        val encoding = _uiState.value.encoding ?: run {
            _uiState.value = _uiState.value.copy(saveResult = SaveResult.UnknownEncoding)
            return
        }
        val bytes = bytesForWrite(TextCodec.encode(content, encoding))
        if (bytes == null) {
            _uiState.value = _uiState.value.copy(saveResult = SaveResult.NoPermission)
            return
        }
        _uiState.value = _uiState.value.copy(isSaving = true, saveResult = null)
        viewModelScope.launch {
            val written = DocumentSource.write(
                getApplication(),
                getApplication<Application>().contentResolver,
                uri,
                bytes,
                _uiState.value.userPreferences.fileAccessPreference
            )
            _uiState.value = if (written) {
                _uiState.value.copy(
                    text = content,
                    isSaving = false,
                    isModified = false,
                    saveResult = SaveResult.Success
                )
            } else {
                _uiState.value.copy(isSaving = false, saveResult = SaveResult.NoPermission)
            }
        }
    }

    fun onSaveAs(newUri: Uri) {
        val content = _uiState.value.text
        val encoding = _uiState.value.encoding ?: TextEncoding.Utf8
        val bytes = bytesForWrite(TextCodec.encode(content, encoding))
        if (bytes == null) {
            _uiState.value = _uiState.value.copy(saveResult = SaveResult.NoPermission)
            return
        }
        _uiState.value = _uiState.value.copy(isSaving = true, saveResult = null)
        viewModelScope.launch {
            try {
                val written = DocumentSource.write(
                    getApplication(),
                    getApplication<Application>().contentResolver,
                    newUri,
                    bytes,
                    _uiState.value.userPreferences.fileAccessPreference
                )
                if (!written) {
                    _uiState.value = _uiState.value.copy(
                        isSaving = false, saveResult = SaveResult.NoPermission
                    )
                    return@launch
                }
                // Keep the new document reachable after this session: without a
                // persisted grant it can't be reopened, and recordOpen would skip it.
                getApplication<Application>().contentResolver.tryTakePersistablePermission(
                    newUri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or
                        android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
                val newFileName = resolveFileName(newUri) ?: newUri.lastPathSegment ?: _uiState.value.fileName
                recentFilesRepository.recordOpen(newUri.toString(), newFileName)
                currentUri = newUri.toString()
                _uiState.value = _uiState.value.withFormatFor(newFileName).copy(
                    text = content,
                    isSaving = false, isModified = false,
                    fileName = newFileName, saveResult = SaveResult.Success,
                    // The copy is written in a known encoding, so this one can be saved to.
                    encoding = encoding
                )
            // A revoked grant, a provider that will not take the write, a document that has
            // gone away: the offer is the same for all three, so they are not told apart.
            } catch (_: SecurityException) {
                failSaveAs()
            } catch (_: IOException) {
                failSaveAs()
            } catch (_: IllegalArgumentException) {
                failSaveAs()
            }
        }
    }

    fun onSaveResultConsumed() {
        _uiState.value = _uiState.value.copy(saveResult = null)
    }

    private fun isPreviewShowing(): Boolean =
        _uiState.value.capabilities.hasEditorPreview &&
            _uiState.value.activeTab == EditorTab.Preview

    /**
     * What the preview pane draws.
     *
     * Through [DocumentFormat.load], the same door the viewer uses — there is no second one any
     * more. It also no longer depends on the theme, since the surface holding the rendering owns
     * its own palette, so a theme change re-renders nothing here.
     */
    private suspend fun renderPreview(text: String) {
        _uiState.value = _uiState.value.copy(
            previewText = format?.load(text)
        )
    }

    /**
     * The reader palette the editor and preview should use: the app's light/dark mode chooses
     * between the two reader themes, rather than collapsing Sepia and AMOLED into "light" and
     * "dark" booleans.
     */
    private fun previewTheme(
        prefs: UserPreferences = _uiState.value.userPreferences,
    ): ReaderThemePreference = when (prefs.appThemeMode) {
        AppThemeModePreference.Dark -> prefs.readerDarkTheme
        AppThemeModePreference.Light -> prefs.readerLightTheme
        AppThemeModePreference.System ->
            if (systemDarkTheme) prefs.readerDarkTheme else prefs.readerLightTheme
    }

    /** As [withFormat], for the format a document named [fileName] resolves to. */
    private fun EditorUiState.withFormatFor(fileName: String): EditorUiState =
        withFormat(formats.formatFor(DocumentTypeResolver.resolveFromHints(fileName)))

    /**
     * The state that follows from [next] — and **adopts it as the current format**, which the
     * preview renders through. The side effect is why the two travel together: a state that said
     * "Markdown" while [format] still held the previous document's would show a preview tab that
     * rendered the wrong thing.
     *
     * Null cannot arrive from a name alone, since `resolveFromHints` never answers
     * [DocumentType.Binary]. The editor is honest about it rather than asserting, and plain text
     * is the right floor if it ever does.
     */
    private fun EditorUiState.withFormat(next: DocumentFormat?): EditorUiState {
        format = next
        return copy(
            capabilities = next?.capabilities ?: FormatCapabilities(),
            placeholderRes = next?.editorPlaceholderRes ?: R.string.editor_placeholder_text,
            creationMimeType = next?.creationMimeType ?: PLAIN_TEXT_MIME,
            editorLanguage = next?.editorLanguage ?: "plaintext"
        )
    }

    /** Every way a Save As can fail leaves the same state, so all of them come through here. */
    private fun failSaveAs() {
        _uiState.value = _uiState.value.copy(
            isSaving = false, saveResult = SaveResult.NoPermission
        )
    }

    private suspend fun resolveFileName(uri: Uri): String? = withContext(Dispatchers.IO) {
        val resolver = getApplication<Application>().contentResolver
        try {
            val cursor = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            cursor?.use { if (it.moveToFirst()) return@withContext it.getString(0) }
        } catch (ex: CancellationException) {
            // Rethrown before the clauses below, and load-bearing: CancellationException is an
            // IllegalStateException, so catching that would swallow the coroutine's cancellation.
            throw ex
        } catch (_: SecurityException) {
            // Grant revoked since the document was opened.
        } catch (_: IllegalArgumentException) {
            // No provider behind the authority, or it does not offer the column.
        } catch (_: IllegalStateException) {
            // The provider answered but is in no state to be queried.
        }
        return@withContext uri.lastPathSegment
    }

    private fun bytesForWrite(plain: ByteArray): ByteArray? {
        if (!encryptedDocument) return plain
        val password = documentPassword ?: documentRecoveryCode ?: return null
        val recovery = _uiState.value.userPreferences.recoveryCode
            ?: documentRecoveryCode
            ?: return null
        return runCatching {
            EncryptedDocumentStore.encrypt(plain, password, recovery)
        }.getOrNull()
    }

    private suspend fun readDocument(
        uri: Uri,
        password: String?,
        recoveryCode: String?,
    ): DecodedText? {
        val bytes = DocumentSource.read(
            getApplication(),
            getApplication<Application>().contentResolver,
            uri,
            _uiState.value.userPreferences.fileAccessPreference
        ) ?: return null
        if (EncryptedDocumentStore.isEncrypted(bytes)) {
            val plain = EncryptedDocumentStore.decrypt(bytes, password, recoveryCode)
                ?: throw EncryptedDocumentException()
            encryptedDocument = true
            documentPassword = password
            documentRecoveryCode = recoveryCode
            return withContext(Dispatchers.Default) { TextCodec.decode(plain) }
        }
        encryptedDocument = false
        documentPassword = null
        documentRecoveryCode = null
        return withContext(Dispatchers.Default) { TextCodec.decode(bytes) }
    }

    companion object {
        private const val UNTITLED_MARKDOWN = "untitled.md"

        fun factory(application: Application, uri: String?): ViewModelProvider.Factory {
            return object : ViewModelProvider.Factory {
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    if (modelClass.isAssignableFrom(EditorViewModel::class.java)) {
                        @Suppress("UNCHECKED_CAST")
                        return EditorViewModel(application, uri) as T
                    }
                    throw IllegalArgumentException("Unknown ViewModel class")
                }
            }
        }
    }
}
