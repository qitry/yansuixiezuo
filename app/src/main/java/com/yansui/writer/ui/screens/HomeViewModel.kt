package com.yansui.writer.ui.screens

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.yansui.writer.R
import com.yansui.writer.data.PreferencesRepository
import com.yansui.writer.data.RecentFile
import com.yansui.writer.data.RecentFilesRepository
import com.yansui.writer.data.FileAccessPreference
import com.yansui.writer.data.UserPreferences
import com.yansui.writer.data.WorkspaceRepository
import com.yansui.writer.data.WorkspaceSnapshot
import com.yansui.writer.file.EncryptedDocumentStore
import com.yansui.writer.file.FileAccessManager
import com.yansui.writer.file.TextCodec
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

sealed interface WorkspaceUiState {
    data object Loading : WorkspaceUiState
    data object NoWorkspace : WorkspaceUiState
    data class Ready(val snapshot: WorkspaceSnapshot) : WorkspaceUiState
    data object Error : WorkspaceUiState
}

private const val HOME_RECENT_LIMIT = 3

class HomeViewModel(application: Application) : AndroidViewModel(application) {
    private val recentFilesRepository = RecentFilesRepository.getInstance(application)
    private val preferencesRepository = PreferencesRepository.getInstance(application)
    private val workspaceRepository = WorkspaceRepository(application)

    private val _workspace = MutableStateFlow<WorkspaceUiState>(WorkspaceUiState.Loading)
    val workspace: StateFlow<WorkspaceUiState> = _workspace.asStateFlow()

    val preferences: StateFlow<UserPreferences> = preferencesRepository.preferences
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(SHARING_STOP_TIMEOUT_MS), UserPreferences())

    private var workspaceTreeUri: String? = null
    private var fileAccessPreference = FileAccessPreference.System

    private val _launchPickerSignal = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val launchPickerSignal: SharedFlow<Unit> = _launchPickerSignal.asSharedFlow()

    private val _navigateToViewer = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val navigateToViewer: SharedFlow<String> = _navigateToViewer.asSharedFlow()

    private val _navigateToEditor = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val navigateToEditor: SharedFlow<String> = _navigateToEditor.asSharedFlow()

    private val _message = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val message: SharedFlow<String> = _message.asSharedFlow()

    data class ShareRequest(val name: String, val text: String)

    private val _shareRequests = MutableSharedFlow<ShareRequest>(extraBufferCapacity = 1)
    val shareRequests: SharedFlow<ShareRequest> = _shareRequests.asSharedFlow()

    /** Null until the first DataStore emission, so the UI can avoid flashing the empty state. */
    val recentFiles: StateFlow<List<RecentFile>?> = recentFilesRepository.recentFiles
        .map<List<RecentFile>, List<RecentFile>?> { it.take(HOME_RECENT_LIMIT) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(SHARING_STOP_TIMEOUT_MS), null)

    init {
        viewModelScope.launch {
            preferencesRepository.preferences.collect { prefs ->
                val next = prefs.workspaceTreeUri
                val accessChanged = prefs.fileAccessPreference != fileAccessPreference
                fileAccessPreference = prefs.fileAccessPreference
                if (next != workspaceTreeUri || accessChanged) {
                    workspaceTreeUri = next
                    refreshWorkspace()
                }
            }
        }
    }

    fun completeHomeTour() {
        viewModelScope.launch { preferencesRepository.setHomeTourCompleted(true) }
    }

    fun completeAllTours() {
        viewModelScope.launch {
            preferencesRepository.setHomeTourCompleted(true)
            preferencesRepository.setEditorTourCompleted(true)
        }
    }

    fun refreshWorkspace() {
        val treeUri = workspaceTreeUri
        if (treeUri == null) {
            _workspace.value = WorkspaceUiState.NoWorkspace
            return
        }
        _workspace.value = WorkspaceUiState.Loading
        viewModelScope.launch {
            val snapshot = runCatching {
                workspaceRepository.scan(treeUri, fileAccessPreference)
            }.getOrNull()
            _workspace.value = if (snapshot == null) {
                WorkspaceUiState.Error
            } else {
                WorkspaceUiState.Ready(snapshot)
            }
        }
    }

    fun currentWorkspaceTreeUri(): String? = workspaceTreeUri

    fun onOpenFileRequested() {
        _launchPickerSignal.tryEmit(Unit)
    }

    fun onFilePicked(uri: Uri?) {
        if (uri == null) return
        viewModelScope.launch {
            _navigateToViewer.emit(uri.toString())
        }
    }

    fun onRecentFileClicked(uriString: String) {
        viewModelScope.launch {
            _navigateToViewer.emit(uriString)
        }
    }

    fun onRemoveRecentFile(uriString: String) {
        viewModelScope.launch {
            recentFilesRepository.remove(uriString)
        }
    }

    fun togglePinned(uriString: String) {
        viewModelScope.launch {
            val pinned = preferences.value.pinnedWorkspaceFiles.toMutableSet()
            if (!pinned.add(uriString)) pinned.remove(uriString)
            preferencesRepository.setPinnedWorkspaceFiles(pinned)
        }
    }

    fun renameFile(uriString: String, newName: String) {
        viewModelScope.launch {
            val newUri = workspaceRepository.rename(uriString, newName, fileAccessPreference)
            if (newUri == null) {
                _message.emit(getApplication<Application>().getString(R.string.workspace_action_failed))
                return@launch
            }
            recentFilesRepository.remove(uriString)
            val pinned = preferences.value.pinnedWorkspaceFiles.toMutableSet()
            if (pinned.remove(uriString)) pinned.add(newUri)
            preferencesRepository.setPinnedWorkspaceFiles(pinned)
            refreshWorkspace()
        }
    }

    fun deleteFile(uriString: String) {
        viewModelScope.launch {
            if (!workspaceRepository.delete(uriString, fileAccessPreference)) {
                _message.emit(getApplication<Application>().getString(R.string.workspace_action_failed))
                return@launch
            }
            recentFilesRepository.remove(uriString)
            val pinned = preferences.value.pinnedWorkspaceFiles.toMutableSet()
            pinned.remove(uriString)
            preferencesRepository.setPinnedWorkspaceFiles(pinned)
            refreshWorkspace()
        }
    }

    fun shareFile(uriString: String, displayName: String) {
        viewModelScope.launch {
            val bytes = workspaceRepository.readBytes(uriString, fileAccessPreference)
            if (bytes == null) {
                _message.emit(getApplication<Application>().getString(R.string.workspace_action_failed))
                return@launch
            }
            if (EncryptedDocumentStore.isEncrypted(bytes)) {
                _message.emit(getApplication<Application>().getString(R.string.workspace_share_blocked))
                return@launch
            }
            _shareRequests.emit(
                ShareRequest(
                    name = displayName,
                    text = TextCodec.decode(bytes).text
                )
            )
        }
    }

    fun encryptFile(uriString: String, password: String) {
        viewModelScope.launch {
            val bytes = workspaceRepository.readBytes(uriString, fileAccessPreference)
            if (bytes == null) {
                _message.emit(getApplication<Application>().getString(R.string.workspace_action_failed))
                return@launch
            }
            if (EncryptedDocumentStore.isEncrypted(bytes)) {
                _message.emit(getApplication<Application>().getString(R.string.workspace_already_encrypted))
                return@launch
            }
            val recovery = preferences.value.recoveryCode
                ?: EncryptedDocumentStore.newRecoveryCode().also {
                    preferencesRepository.setRecoveryCode(it)
                }
            val encrypted = runCatching {
                EncryptedDocumentStore.encrypt(bytes, password, recovery)
            }.getOrNull()
            if (encrypted == null ||
                !workspaceRepository.writeBytes(uriString, encrypted, fileAccessPreference)
            ) {
                _message.emit(getApplication<Application>().getString(R.string.workspace_action_failed))
            } else {
                _message.emit(getApplication<Application>().getString(R.string.workspace_encrypted))
                refreshWorkspace()
            }
        }
    }

    fun decryptFile(uriString: String, password: String) {
        viewModelScope.launch {
            val bytes = workspaceRepository.readBytes(uriString, fileAccessPreference)
            if (bytes == null) {
                _message.emit(getApplication<Application>().getString(R.string.workspace_action_failed))
                return@launch
            }
            val plain = EncryptedDocumentStore.decrypt(bytes, password)
            if (plain == null) {
                _message.emit(getApplication<Application>().getString(R.string.workspace_wrong_password))
                return@launch
            }
            if (!workspaceRepository.writeBytes(uriString, plain, fileAccessPreference)) {
                _message.emit(getApplication<Application>().getString(R.string.workspace_action_failed))
            } else {
                _message.emit(getApplication<Application>().getString(R.string.workspace_decrypted))
                refreshWorkspace()
            }
        }
    }

    fun onNewFileCreated(uri: Uri?) {
        if (uri == null) return
        viewModelScope.launch {
            val displayName = resolveDisplayName(uri)
            recentFilesRepository.recordOpen(uri.toString(), displayName)
            _navigateToEditor.emit(uri.toString())
        }
    }

    /** Creates a file directly in a path-backed workspace, bypassing ACTION_CREATE_DOCUMENT. */
    fun createFileInWorkspace(fileName: String) {
        val workspace = workspaceTreeUri?.takeIf { it.startsWith("file:") } ?: return
        viewModelScope.launch {
            val root = runCatching { File(Uri.parse(workspace).path.orEmpty()) }.getOrNull()
                ?: return@launch
            val candidate = uniqueFile(root, fileName)
            val written = FileAccessManager.write(
                getApplication(),
                candidate.absolutePath,
                ByteArray(0),
                fileAccessPreference
            )
            if (written) {
                val uri = Uri.fromFile(candidate).toString()
                recentFilesRepository.recordOpen(uri, candidate.name)
                _navigateToEditor.emit(uri)
                refreshWorkspace()
            }
        }
    }

    private fun uniqueFile(root: File, fileName: String): File {
        val base = fileName.substringBeforeLast('.', fileName)
        val extension = fileName.substringAfterLast('.', "").let { if (it.isEmpty()) "" else ".$it" }
        var candidate = File(root, fileName)
        var index = 2
        while (candidate.exists()) {
            candidate = File(root, "$base-$index$extension")
            index++
        }
        return candidate
    }

    private suspend fun resolveDisplayName(uri: Uri): String = withContext(Dispatchers.IO) {
        try {
            val cursor = getApplication<Application>().contentResolver
                .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            cursor?.use { if (it.moveToFirst()) it.getString(0) else null }
        } catch (ex: CancellationException) {
            // Rethrown before the clauses below, and load-bearing: CancellationException is an
            // IllegalStateException, so catching that would swallow the coroutine's cancellation.
            throw ex
        } catch (_: SecurityException) {
            // Grant revoked since the document was last opened.
            null
        } catch (_: IllegalArgumentException) {
            // No provider behind the authority, or it does not offer the column.
            null
        } catch (_: IllegalStateException) {
            // The provider answered but is in no state to be queried.
            null
        } ?: uri.lastPathSegment?.substringAfterLast('/') ?: ""
    }
}
