package com.yansui.writer.ui.screens

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.yansui.writer.file.DocumentType
import com.yansui.writer.file.DocumentTypeResolver
import com.yansui.writer.file.OPENABLE_MIME_TYPES
import com.yansui.writer.R
import com.yansui.writer.file.tryTakePersistablePermission
import com.yansui.writer.data.RecentFile
import com.yansui.writer.data.WorkspaceFile
import com.yansui.writer.ui.expressive.CollapsingLargeTopBar
import com.yansui.writer.ui.expressive.SectionHeader
import com.yansui.writer.ui.expressive.SegmentPosition
import com.yansui.writer.ui.expressive.rememberExpressiveScrollBehavior
import com.yansui.writer.ui.expressive.segmentPositionFor
import com.yansui.writer.ui.expressive.segmentShape
import kotlinx.coroutines.flow.collectLatest

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    onOpenSettings: () -> Unit,
    onOpenViewer: (String) -> Unit,
    modifier: Modifier = Modifier,
    onOpenEditor: (String) -> Unit = {},
    viewModel: HomeViewModel = viewModel()
) {
    val context = LocalContext.current

    // The navigation effects below are keyed on Unit, so they capture whichever callback
    // they saw first. Reading through these keeps a recomposed caller's lambda live.
    val currentOnOpenViewer by rememberUpdatedState(onOpenViewer)
    val currentOnOpenEditor by rememberUpdatedState(onOpenEditor)

    val openFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = { uri ->
            if (uri != null) {
                context.contentResolver.tryTakePersistablePermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            viewModel.onFilePicked(uri)
        }
    )

    var showNewFileDialog by rememberSaveable { mutableStateOf(false) }
    var selectedFiles by remember { mutableStateOf(setOf<String>()) }
    var manageFile by remember { mutableStateOf<WorkspaceFile?>(null) }
    var renameTarget by remember { mutableStateOf<WorkspaceFile?>(null) }
    var deleteUris by remember { mutableStateOf<List<String>?>(null) }
    var encryptionTargets by remember { mutableStateOf<List<String>?>(null) }
    var decryptMode by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val toggleSelection: (String) -> Unit = { uri ->
        selectedFiles = if (uri in selectedFiles) selectedFiles - uri else selectedFiles + uri
    }

    val createFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            result.data?.data?.let { uri ->
                context.contentResolver.tryTakePersistablePermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or
                        Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
                viewModel.onNewFileCreated(uri)
                viewModel.refreshWorkspace()
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.launchPickerSignal.collectLatest {
            openFileLauncher.launch(OPENABLE_MIME_TYPES)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.refreshWorkspace()
    }

    LaunchedEffect(Unit) {
        viewModel.navigateToViewer.collectLatest { uriString ->
            currentOnOpenViewer(uriString)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.navigateToEditor.collectLatest { uriString ->
            currentOnOpenEditor(uriString)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.message.collectLatest { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.shareRequests.collectLatest { request ->
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, request.name)
                putExtra(Intent.EXTRA_TEXT, request.text)
            }
            context.startActivity(Intent.createChooser(send, request.name))
        }
    }

    val recentFiles by viewModel.recentFiles.collectAsStateWithLifecycle()
    val workspaceState by viewModel.workspace.collectAsStateWithLifecycle()
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    var showHomeTour by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(
        preferences.onboardingCompleted,
        preferences.homeTourCompleted,
        preferences.demoDocumentUri
    ) {
        showHomeTour = preferences.onboardingCompleted &&
            !preferences.homeTourCompleted &&
            preferences.demoDocumentUri != null
    }
    val tourAnchors = remember { mutableStateMapOf<TourTarget, Rect>() }
    val capture: (TourTarget) -> Modifier = remember(tourAnchors) {
        { target ->
            Modifier.onGloballyPositioned { coordinates ->
                val bounds = coordinates.boundsInRoot()
                if (tourAnchors[target] != bounds) tourAnchors[target] = bounds
            }
        }
    }
    val scrollBehavior = rememberExpressiveScrollBehavior()

    Box(modifier = modifier.fillMaxSize()) {
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (selectedFiles.isNotEmpty()) {
                SelectionActionBar(
                    count = selectedFiles.size,
                    onPin = {
                        selectedFiles.forEach(viewModel::togglePinned)
                        selectedFiles = emptySet()
                    },
                    onEncrypt = {
                        encryptionTargets = selectedFiles.toList()
                        decryptMode = false
                    },
                    onDelete = { deleteUris = selectedFiles.toList() },
                    onClear = { selectedFiles = emptySet() }
                )
            }
        },
        topBar = {
            CollapsingLargeTopBar(
                title = stringResource(R.string.app_name),
                scrollBehavior = scrollBehavior
            ) {
                IconButton(
                    onClick = onOpenSettings,
                    modifier = capture(TourTarget.HomeSettings)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = stringResource(R.string.home_settings_description)
                    )
                }
            }
        }
    ) { paddingValues: PaddingValues ->
        val recents = recentFiles
        if (recents == null) {
            // Waiting for the first DataStore emission; avoid flashing the empty state.
            Box(modifier = Modifier.fillMaxSize().padding(paddingValues))
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp)
            ) {
                item(key = "quick_actions") {
                    QuickActionsRow(
                        onOpenFile = viewModel::onOpenFileRequested,
                        onNewFile = { showNewFileDialog = true },
                        modifier = capture(TourTarget.HomeQuickActions)
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                }
                item(key = "recent_header") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(capture(TourTarget.HomeRecent))
                    ) {
                        SectionHeader(stringResource(R.string.home_section_recent))
                    }
                }
                if (recents.isEmpty()) {
                    item(key = "recent_empty") {
                        HomeEmptyHint(stringResource(R.string.home_recent_empty))
                    }
                } else {
                    itemsIndexed(
                        items = recents,
                        key = { _, file -> "recent:${file.uri}" }
                    ) { index, file ->
                        RecentFileRow(
                            file = file,
                            position = segmentPositionFor(index, recents.size),
                            onClick = { viewModel.onRecentFileClicked(file.uri) },
                            onRemove = { viewModel.onRemoveRecentFile(file.uri) },
                            modifier = Modifier
                                .animateItem(
                                    fadeInSpec = tween(durationMillis = 180),
                                    fadeOutSpec = tween(durationMillis = 120),
                                    placementSpec = tween(durationMillis = 200)
                                )
                                .padding(bottom = 2.dp)
                        )
                    }
                }

                item(key = "workspace_header") {
                    Spacer(modifier = Modifier.height(28.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(capture(TourTarget.HomeWorkspace))
                    ) {
                        SectionHeader(stringResource(R.string.home_section_workspace))
                    }
                }
                when (val workspace = workspaceState) {
                    WorkspaceUiState.Loading -> item(key = "workspace_loading") {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    }
                    WorkspaceUiState.NoWorkspace -> item(key = "workspace_empty") {
                        WorkspaceEmptyCard(onOpenSettings = onOpenSettings)
                    }
                    WorkspaceUiState.Error -> item(key = "workspace_error") {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.workspace_error),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = viewModel::refreshWorkspace) {
                                Text(stringResource(R.string.workspace_retry))
                            }
                        }
                    }
                    is WorkspaceUiState.Ready -> {
                        if (workspace.snapshot.files.isEmpty()) {
                            item(key = "workspace_files_empty") {
                                HomeEmptyHint(stringResource(R.string.workspace_empty_files))
                            }
                        } else {
                            val pinned = preferences.pinnedWorkspaceFiles
                            val files = workspace.snapshot.files.sortedWith(
                                compareByDescending<WorkspaceFile> { it.uri in pinned }
                                    .thenBy { it.relativePath.lowercase() }
                            )
                            itemsIndexed(
                                items = files,
                                key = { _, file -> "workspace:${file.uri}" }
                            ) { index, file ->
                                WorkspaceFileRow(
                                    file = file,
                                    position = segmentPositionFor(index, files.size),
                                    selected = file.uri in selectedFiles,
                                    pinned = file.uri in pinned,
                                    onClick = {
                                        if (selectedFiles.isEmpty()) {
                                            viewModel.onRecentFileClicked(file.uri)
                                        } else {
                                            toggleSelection(file.uri)
                                        }
                                    },
                                    onLongClick = { toggleSelection(file.uri) },
                                    onManage = { manageFile = file },
                                    modifier = Modifier.padding(bottom = 2.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showHomeTour) {
        CoachTourOverlay(
            steps = listOf(
                TourStep(
                    stringResource(R.string.tour_home_actions_title),
                    stringResource(R.string.tour_home_actions_body),
                    TourTarget.HomeQuickActions
                ),
                TourStep(
                    stringResource(R.string.tour_home_recent_title),
                    stringResource(R.string.tour_home_recent_body),
                    TourTarget.HomeRecent
                ),
                TourStep(
                    stringResource(R.string.tour_home_workspace_title),
                    stringResource(R.string.tour_home_workspace_body),
                    TourTarget.HomeWorkspace
                ),
                TourStep(
                    stringResource(R.string.tour_home_settings_title),
                    stringResource(R.string.tour_home_settings_body),
                    TourTarget.HomeSettings
                ),
                TourStep(
                    stringResource(R.string.tour_home_demo_title),
                    stringResource(R.string.tour_home_demo_body),
                    null
                )
            ),
            anchors = tourAnchors,
            onFinish = {
                showHomeTour = false
                viewModel.completeHomeTour()
                preferences.demoDocumentUri?.let(onOpenEditor)
            },
            onSkip = {
                showHomeTour = false
                viewModel.completeAllTours()
            }
        )
    }
    }

    if (showNewFileDialog) {
        NewFileDialog(
            onDismiss = { showNewFileDialog = false },
            onCreate = { fileName, mimeType ->
                showNewFileDialog = false
                val workspace = viewModel.currentWorkspaceTreeUri()
                if (workspace?.startsWith("file:") == true) {
                    viewModel.createFileInWorkspace(fileName)
                } else {
                    val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE)
                        type = mimeType
                        putExtra(Intent.EXTRA_TITLE, fileName)
                        workspace?.let {
                            putExtra(DocumentsContract.EXTRA_INITIAL_URI, Uri.parse(it))
                        }
                    }
                    createFileLauncher.launch(intent)
                }
            }
        )
    }

    manageFile?.let { file ->
        ManageFileDialog(
            file = file,
            pinned = file.uri in preferences.pinnedWorkspaceFiles,
            onPin = {
                viewModel.togglePinned(file.uri)
                manageFile = null
            },
            onRename = {
                renameTarget = file
                manageFile = null
            },
            onEncrypt = {
                encryptionTargets = listOf(file.uri)
                decryptMode = false
                manageFile = null
            },
            onDecrypt = {
                encryptionTargets = listOf(file.uri)
                decryptMode = true
                manageFile = null
            },
            onShare = {
                viewModel.shareFile(file.uri, file.displayName)
                manageFile = null
            },
            onDelete = {
                deleteUris = listOf(file.uri)
                manageFile = null
            },
            onDismiss = { manageFile = null }
        )
    }

    renameTarget?.let { target ->
        RenameFileDialog(
            initialName = target.displayName,
            onDismiss = { renameTarget = null },
            onRename = { newName ->
                viewModel.renameFile(target.uri, newName)
                renameTarget = null
            }
        )
    }

    deleteUris?.let { uris ->
        val displayName = (workspaceState as? WorkspaceUiState.Ready)
            ?.snapshot?.files?.firstOrNull { it.uri == uris.firstOrNull() }
            ?.displayName
        DeleteFilesDialog(
            count = uris.size,
            displayName = displayName,
            onDismiss = { deleteUris = null },
            onDelete = {
                uris.forEach(viewModel::deleteFile)
                selectedFiles = emptySet()
                deleteUris = null
            }
        )
    }

    encryptionTargets?.let { uris ->
        WorkspacePasswordDialog(
            decryptMode = decryptMode,
            count = uris.size,
            onDismiss = { encryptionTargets = null },
            onConfirm = { password ->
                uris.forEach { uri ->
                    if (decryptMode) {
                        viewModel.decryptFile(uri, password)
                    } else {
                        viewModel.encryptFile(uri, password)
                    }
                }
                selectedFiles = emptySet()
                encryptionTargets = null
            }
        )
    }
}

// ── Quick actions ──────────────────────────────────────────────────────────────

@Composable
private fun QuickActionsRow(
    onOpenFile: () -> Unit,
    onNewFile: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp)
    ) {
        Button(
            onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                onOpenFile()
            },
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
            shape = RoundedCornerShape(
                topStart = 28.dp, topEnd = 12.dp,
                bottomStart = 28.dp, bottomEnd = 12.dp
            ),
            contentPadding = PaddingValues(horizontal = 16.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.FolderOpen,
                contentDescription = null,
                modifier = Modifier.size(ButtonDefaults.IconSize)
            )
            Spacer(modifier = Modifier.width(ButtonDefaults.IconSpacing))
            Text(text = stringResource(R.string.home_open_file))
        }
        Spacer(modifier = Modifier.width(8.dp))
        FilledTonalButton(
            onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                onNewFile()
            },
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
            shape = RoundedCornerShape(
                topStart = 12.dp, topEnd = 28.dp,
                bottomStart = 12.dp, bottomEnd = 28.dp
            ),
            contentPadding = PaddingValues(horizontal = 16.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = null,
                modifier = Modifier.size(ButtonDefaults.IconSize)
            )
            Spacer(modifier = Modifier.width(ButtonDefaults.IconSpacing))
            Text(text = stringResource(R.string.home_new_file))
        }
    }
}

// ── Recent file row ────────────────────────────────────────────────────────────

@Composable
private fun RecentFileRow(
    file: RecentFile,
    position: SegmentPosition,
    onClick: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current
    val relativeTime = remember(file.lastOpenedMillis) {
        DateUtils.getRelativeTimeSpanString(
            file.lastOpenedMillis,
            System.currentTimeMillis(),
            DateUtils.MINUTE_IN_MILLIS,
            DateUtils.FORMAT_ABBREV_RELATIVE
        ).toString()
    }

    Surface(
        onClick = onClick,
        shape = segmentShape(position),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                shape = CircleShape,
                modifier = Modifier.size(48.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = fileTypeIcon(file.displayName),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = file.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(
                        R.string.home_recent_subtitle,
                        fileTypeLabel(file.displayName),
                        relativeTime
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
            IconButton(
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                    onRemove()
                },
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.home_remove_from_recents),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

// ── Empty state ────────────────────────────────────────────────────────────────

// ── File type helpers ──────────────────────────────────────────────────────────

@Composable
private fun fileTypeLabel(displayName: String): String =
    when (DocumentTypeResolver.resolveFromHints(displayName)) {
        DocumentType.Markdown -> stringResource(R.string.file_type_markdown)
        DocumentType.PlainText -> stringResource(R.string.file_type_text)
        // The extension is the most specific name we have for the rest, and shorter than
        // anything we would write for it.
        else -> displayName.substringAfterLast('.', "").uppercase()
    }

private fun fileTypeIcon(displayName: String): ImageVector =
    when (DocumentTypeResolver.resolveFromHints(displayName)) {
        DocumentType.Markdown -> Icons.AutoMirrored.Rounded.MenuBook
        DocumentType.PlainText -> Icons.Rounded.Description
        else -> Icons.Rounded.Code
    }

// ── Workspace and new-file UI ─────────────────────────────────────────────────

@Composable
private fun HomeEmptyHint(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
    )
}

@Composable
private fun WorkspaceEmptyCard(onOpenSettings: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text(
                text = stringResource(R.string.workspace_not_set),
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.workspace_not_set_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(14.dp))
            OutlinedButton(onClick = onOpenSettings) {
                Text(stringResource(R.string.workspace_open_settings))
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun WorkspaceFileRow(
    file: WorkspaceFile,
    position: SegmentPosition,
    selected: Boolean,
    pinned: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onManage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = segmentShape(position),
        color = if (selected) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        modifier = modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 16.dp, end = 4.dp, top = 12.dp, bottom = 12.dp)
        ) {
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                shape = CircleShape,
                modifier = Modifier.size(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = fileTypeIcon(file.displayName),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = file.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (pinned) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.Rounded.Star,
                            contentDescription = stringResource(R.string.workspace_pin),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = if (file.relativePath == file.displayName) {
                        stringResource(R.string.workspace_root)
                    } else {
                        file.relativePath
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onManage) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = stringResource(R.string.workspace_manage),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun NewFileDialog(
    onDismiss: () -> Unit,
    onCreate: (fileName: String, mimeType: String) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf("untitled") }
    var extension by rememberSaveable { mutableStateOf("md") }
    var error by remember { mutableStateOf<String?>(null) }
    var extensionMenuExpanded by remember { mutableStateOf(false) }
    val invalidNameMessage = stringResource(R.string.new_file_name_invalid)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.new_file_title)) },
        text = {
            Column {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = {
                            name = it
                            error = null
                        },
                        singleLine = true,
                        label = { Text(stringResource(R.string.new_file_name)) },
                        modifier = Modifier.weight(1f)
                    )
                    Box {
                        OutlinedButton(
                            onClick = { extensionMenuExpanded = true },
                            modifier = Modifier.width(120.dp).height(56.dp)
                        ) {
                            Text(
                                text = ".$extension",
                                modifier = Modifier.fillMaxWidth(),
                                textAlign = TextAlign.Center
                            )
                        }
                        DropdownMenu(
                            expanded = extensionMenuExpanded,
                            onDismissRequest = { extensionMenuExpanded = false }
                        ) {
                            listOf("md", "txt").forEach { option ->
                                DropdownMenuItem(
                                    text = { Text(".$option") },
                                    onClick = {
                                        extension = option
                                        extensionMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }
                error?.let {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(it, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val base = name.trim()
                    .removeSuffix(".md")
                    .removeSuffix(".txt")
                if (base.isBlank() || base.contains('/') || base.contains('\\')) {
                    error = invalidNameMessage
                } else {
                    onCreate(
                        "$base.$extension",
                        if (extension == "md") "text/markdown" else "text/plain"
                    )
                }
            }) {
                Text(stringResource(R.string.new_file_create))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

@Composable
private fun SelectionActionBar(
    count: Int,
    onPin: () -> Unit,
    onEncrypt: () -> Unit,
    onDelete: () -> Unit,
    onClear: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 3.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.workspace_selected_count, count),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 8.dp)
            )
            TextButton(onClick = onClear) {
                Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(stringResource(R.string.workspace_clear_selection))
            }
            TextButton(onClick = onPin) {
                Icon(Icons.Rounded.Star, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(stringResource(R.string.workspace_pin_selected))
            }
            TextButton(onClick = onEncrypt) {
                Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(stringResource(R.string.workspace_encrypt_selected))
            }
            TextButton(onClick = onDelete) {
                Icon(
                    Icons.Rounded.DeleteOutline,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(stringResource(R.string.workspace_delete_selected))
            }
        }
    }
}

@Composable
private fun ManageFileDialog(
    file: WorkspaceFile,
    pinned: Boolean,
    onPin: () -> Unit,
    onRename: () -> Unit,
    onEncrypt: () -> Unit,
    onDecrypt: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(file.displayName, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column {
                ManageActionRow(
                    icon = Icons.Rounded.Star,
                    label = if (pinned) R.string.workspace_unpin else R.string.workspace_pin,
                    onClick = onPin
                )
                ManageActionRow(Icons.Rounded.Edit, R.string.workspace_rename, onRename)
                ManageActionRow(Icons.Rounded.Lock, R.string.workspace_encrypt, onEncrypt)
                ManageActionRow(Icons.Rounded.LockOpen, R.string.workspace_decrypt, onDecrypt)
                ManageActionRow(Icons.Rounded.Share, R.string.workspace_export_share, onShare)
                ManageActionRow(
                    icon = Icons.Rounded.DeleteOutline,
                    label = R.string.workspace_delete,
                    onClick = onDelete,
                    destructive = true
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

@Composable
private fun ManageActionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    @StringRes label: Int,
    onClick: () -> Unit,
    destructive: Boolean = false,
) {
    TextButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (destructive) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = stringResource(label),
                color = if (destructive) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurface
                }
            )
        }
    }
}

@Composable
private fun RenameFileDialog(
    initialName: String,
    onDismiss: () -> Unit,
    onRename: (String) -> Unit,
) {
    var name by rememberSaveable(initialName) { mutableStateOf(initialName) }
    var error by remember { mutableStateOf<String?>(null) }
    val invalid = stringResource(R.string.new_file_name_invalid)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.workspace_rename_title)) },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        error = null
                    },
                    singleLine = true,
                    label = { Text(stringResource(R.string.workspace_rename_hint)) },
                    modifier = Modifier.fillMaxWidth()
                )
                error?.let {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(it, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val trimmed = name.trim()
                if (trimmed.isBlank() || trimmed.contains('/') || trimmed.contains('\\')) {
                    error = invalid
                } else {
                    onRename(trimmed)
                }
            }) {
                Text(stringResource(R.string.workspace_rename))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

@Composable
private fun DeleteFilesDialog(
    count: Int,
    displayName: String?,
    onDismiss: () -> Unit,
    onDelete: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.workspace_delete_title)) },
        text = {
            Text(
                if (count == 1 && displayName != null) {
                    stringResource(R.string.workspace_delete_message, displayName)
                } else {
                    stringResource(R.string.workspace_delete_selected_message, count)
                }
            )
        },
        confirmButton = {
            TextButton(onClick = onDelete) {
                Text(
                    text = stringResource(R.string.workspace_delete),
                    color = MaterialTheme.colorScheme.error
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

@Composable
private fun WorkspacePasswordDialog(
    decryptMode: Boolean,
    count: Int,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var password by rememberSaveable { mutableStateOf("") }
    var confirmation by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val mismatch = stringResource(R.string.workspace_password_mismatch)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(
                    if (decryptMode) R.string.workspace_decrypt_title else R.string.workspace_encrypt_title
                )
            )
        },
        text = {
            Column {
                if (count > 1) {
                    Text(
                        text = stringResource(R.string.workspace_selected_count, count),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }
                OutlinedTextField(
                    value = password,
                    onValueChange = {
                        password = it
                        error = null
                    },
                    singleLine = true,
                    label = { Text(stringResource(R.string.workspace_password)) },
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
                if (!decryptMode) {
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = confirmation,
                        onValueChange = {
                            confirmation = it
                            error = null
                        },
                        singleLine = true,
                        label = { Text(stringResource(R.string.workspace_password_confirm)) },
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                error?.let {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(it, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (password.isBlank()) return@TextButton
                if (!decryptMode && password != confirmation) {
                    error = mismatch
                } else {
                    onConfirm(password)
                }
            }) {
                Text(
                    stringResource(
                        if (decryptMode) R.string.workspace_decrypt_action else R.string.workspace_encrypt_action
                    )
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}
