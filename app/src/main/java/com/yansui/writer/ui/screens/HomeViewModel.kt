package com.yansui.writer.ui.screens

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.yansui.writer.data.PreferencesRepository
import com.yansui.writer.data.RecentFile
import com.yansui.writer.data.RecentFilesRepository
import com.yansui.writer.data.UserPreferences
import com.yansui.writer.data.WorkspaceRepository
import com.yansui.writer.data.WorkspaceSnapshot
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

    private val _launchPickerSignal = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val launchPickerSignal: SharedFlow<Unit> = _launchPickerSignal.asSharedFlow()

    private val _navigateToViewer = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val navigateToViewer: SharedFlow<String> = _navigateToViewer.asSharedFlow()

    private val _navigateToEditor = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val navigateToEditor: SharedFlow<String> = _navigateToEditor.asSharedFlow()

    /** Null until the first DataStore emission, so the UI can avoid flashing the empty state. */
    val recentFiles: StateFlow<List<RecentFile>?> = recentFilesRepository.recentFiles
        .map<List<RecentFile>, List<RecentFile>?> { it.take(HOME_RECENT_LIMIT) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(SHARING_STOP_TIMEOUT_MS), null)

    init {
        viewModelScope.launch {
            preferencesRepository.preferences.collect { prefs ->
                val next = prefs.workspaceTreeUri
                if (next != workspaceTreeUri) {
                    workspaceTreeUri = next
                    refreshWorkspace()
                }
            }
        }
    }

    fun completeCoachMarks() {
        viewModelScope.launch { preferencesRepository.setCoachMarksCompleted(true) }
    }

    fun refreshWorkspace() {
        val treeUri = workspaceTreeUri
        if (treeUri == null) {
            _workspace.value = WorkspaceUiState.NoWorkspace
            return
        }
        _workspace.value = WorkspaceUiState.Loading
        viewModelScope.launch {
            val snapshot = runCatching { workspaceRepository.scan(treeUri) }.getOrNull()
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

    fun onNewFileCreated(uri: Uri?) {
        if (uri == null) return
        viewModelScope.launch {
            val displayName = resolveDisplayName(uri)
            recentFilesRepository.recordOpen(uri.toString(), displayName)
            _navigateToEditor.emit(uri.toString())
        }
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
