package com.yansui.writer.ui.screens

import android.app.Application
import android.net.Uri
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.filled.Redo
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.material.icons.filled.FormatItalic
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.filled.FormatStrikethrough
import androidx.compose.material.icons.filled.HorizontalRule
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.yansui.writer.R
import com.yansui.writer.data.AppThemeModePreference
import com.yansui.writer.data.CustomFontSlot
import com.yansui.writer.data.CustomFontStore
import com.yansui.writer.data.DocumentFolderGrants
import com.yansui.writer.data.LocalImageStore
import com.yansui.writer.file.FileAccessManager
import com.yansui.writer.file.tryTakePersistablePermission
import com.yansui.writer.format.ReaderContent
import com.yansui.writer.ui.reader.HtmlPreview
import com.yansui.writer.ui.reader.WebViewPreview
import com.yansui.writer.ui.resolve
import com.yansui.writer.webview.EditorHostHolder
import com.yansui.writer.webview.EditorSettings
import com.yansui.writer.webview.EditorWebViewHost
import com.yansui.writer.webview.rendererSettingsFor
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EditorScreen(
    uriString: String?,
    onNavigateBack: () -> Unit,
    onSaveComplete: () -> Unit,
    modifier: Modifier = Modifier,
    editorHostHolder: EditorHostHolder? = null,
    viewModel: EditorViewModel = viewModel(
        factory = EditorViewModel.factory(
            LocalContext.current.applicationContext as Application,
            uriString
        )
    )
) {
    // Keyed on the save result rather than the callback, so read the caller's current one.
    val currentOnSaveComplete by rememberUpdatedState(onSaveComplete)
    val currentOnNavigateBack by rememberUpdatedState(onNavigateBack)
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val keyboardController = LocalSoftwareKeyboardController.current
    val isSystemDark = isSystemInDarkTheme()

    LaunchedEffect(isSystemDark) { viewModel.onSystemDarkThemeChanged(isSystemDark) }

    // Set once, by the page failing to start. Not saveable and not in the ViewModel: it is a fact
    // about the WebView this Activity built, and a new one gets to be asked again.
    var previewUnavailable by remember { mutableStateOf(false) }
    var showImageDialog by rememberSaveable { mutableStateOf(false) }
    var showImagePathPicker by rememberSaveable { mutableStateOf(false) }
    var showSearch by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var replaceQuery by rememberSaveable { mutableStateOf("") }
    var searchCaseSensitive by rememberSaveable { mutableStateOf(false) }
    var searchRegex by rememberSaveable { mutableStateOf(false) }
    var showEditorTour by rememberSaveable { mutableStateOf(false) }
    var showDiscardDialog by rememberSaveable { mutableStateOf(false) }
    val tourAnchors = remember { mutableStateMapOf<TourTarget, Rect>() }
    val capture: (TourTarget) -> Modifier = remember(tourAnchors) {
        { target ->
            Modifier.onGloballyPositioned { coordinates ->
                val bounds = coordinates.boundsInRoot()
                if (tourAnchors[target] != bounds) tourAnchors[target] = bounds
            }
        }
    }
    // Set by choosing Save on the way out: the editor closes once that save has landed, and
    // stays open if it did not, so a failed write never takes the edits with it.
    var leaveAfterSave by rememberSaveable { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val folderAccessGrantedMessage = stringResource(R.string.folder_access_granted)

    // A document picked with ACTION_OPEN_DOCUMENT grants access to that file only. Relative
    // images live beside it, so the user can grant the containing folder; the tree is remembered
    // per document and re-adopted when the page is reloaded.
    var folderGrantVersion by remember { mutableIntStateOf(0) }
    val treeUri = remember(uriString, folderGrantVersion) {
        if (uriString?.startsWith("file:") == true) {
            Uri.parse(uriString).path
                ?.let { File(it).parentFile }
                ?.let(Uri::fromFile)
        } else {
            DocumentFolderGrants.get(context, uriString)
        }
    }
    val folderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { tree ->
        if (tree != null && uriString != null) {
            context.contentResolver.tryTakePersistablePermission(
                tree,
                android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
            DocumentFolderGrants.put(context, uriString, tree)
            folderGrantVersion++
            scope.launch {
                snackbarHostState.showSnackbar(folderAccessGrantedMessage)
            }
        }
    }

    val initialEditorTheme = when (uiState.userPreferences.appThemeMode) {
        AppThemeModePreference.System ->
            if (isSystemDark) {
                uiState.userPreferences.readerDarkTheme
            } else {
                uiState.userPreferences.readerLightTheme
            }
        AppThemeModePreference.Light -> uiState.userPreferences.readerLightTheme
        AppThemeModePreference.Dark -> uiState.userPreferences.readerDarkTheme
    }
    val editorHolder = editorHostHolder
    val editorHost = remember(context, scope, editorHolder) {
        editorHolder?.acquire(
            theme = initialEditorTheme,
            token = viewModel,
            onDirty = viewModel::onEditorDirty
        ) { text ->
            viewModel.onTextChanged(text)
        } ?: EditorWebViewHost(
            context = context,
            scope = scope,
            initialTheme = initialEditorTheme,
            onDirty = viewModel::onEditorDirty
        ) { text -> viewModel.onTextChanged(text) }
    }
    DisposableEffect(editorHost, editorHolder) {
        onDispose {
            if (editorHolder == null) {
                editorHost.destroy()
            } else {
                editorHolder.release(editorHost, viewModel)
            }
        }
    }

    val localImageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            context.contentResolver.tryTakePersistablePermission(
                uri,
                android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
            val folderTree = DocumentFolderGrants.get(context, uriString)
            val pathFolder = uriString
                ?.takeIf { it.startsWith("file:") }
                ?.let { Uri.parse(it).path }
                ?.let { File(it).parent }
            scope.launch {
                val relative = if (pathFolder != null) {
                    LocalImageStore.importIntoPath(
                        context,
                        pathFolder,
                        uri.path.orEmpty(),
                        uiState.userPreferences.fileAccessPreference
                    )
                } else {
                    folderTree?.let { LocalImageStore.importIntoFolder(context, it, uri) }
                }
                withContext(Dispatchers.Main) {
                    editorHost.insertImage(
                        "",
                        relative?.let { "./$it" } ?: uri.toString()
                    )
                    showImageDialog = false
                }
            }
        }
    }

    // Adopted once the document is loaded: the draft's path has to carry the real file name,
    // because the editor resolves the document's relative images against it.
    var documentPath by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(editorHost, uiState.isLoading, uiState.editorLanguage, treeUri) {
        if (!uiState.isLoading) {
            val path = editorHost.adoptDocument(
                uriString = uriString,
                fileName = uiState.fileName,
                treeUriString = treeUri?.toString()
            )
            documentPath = path
            editorHost.showDocument(uiState.text, path, uiState.editorLanguage)
        }
    }
    DisposableEffect(editorHost, documentPath) {
        val path = documentPath
        onDispose { path?.let(editorHost::forget) }
    }

    // Resolved here rather than in the effect below, which is not a composable scope.
    val savedMessage = stringResource(R.string.editor_saved)
    val cannotSaveDirectlyMessage = stringResource(R.string.editor_cannot_save_directly)
    val cannotSaveEncodingMessage = stringResource(R.string.editor_cannot_save_encoding)
    val saveAsLabel = stringResource(R.string.editor_save_as)

    val saveAsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(uiState.creationMimeType),
        onResult = { uri -> if (uri != null) viewModel.onSaveAs(uri) }
    )

    fun saveCurrent() {
        editorHost.requestText { text -> viewModel.save(text ?: uiState.text) }
    }

    fun saveAsCurrent() {
        editorHost.requestText { text ->
            if (text != null && text != uiState.text) viewModel.onTextChanged(text)
            saveAsLauncher.launch(uiState.fileName)
        }
    }

    fun showPreview() {
        keyboardController?.hide()
        // The page's change report is debounced; sync it before the preview renders, or the
        // preview shows the previous keystroke.
        editorHost.requestText { text ->
            if (text != null && text != uiState.text) viewModel.onTextChanged(text)
            viewModel.onTabChanged(EditorTab.Preview)
        }
    }

    LaunchedEffect(uiState.saveResult) {
        when (uiState.saveResult) {
            is SaveResult.Success -> {
                currentOnSaveComplete()
                if (leaveAfterSave) {
                    leaveAfterSave = false
                    viewModel.onSaveResultConsumed()
                    currentOnNavigateBack()
                } else {
                    snackbarHostState.showSnackbar(savedMessage)
                    viewModel.onSaveResultConsumed()
                }
            }
            // Different cause, same remedy: a copy the app can write honestly.
            is SaveResult.NoPermission, is SaveResult.UnknownEncoding -> {
                leaveAfterSave = false
                val result = snackbarHostState.showSnackbar(
                    message = if (uiState.saveResult is SaveResult.UnknownEncoding) {
                        cannotSaveEncodingMessage
                    } else {
                        cannotSaveDirectlyMessage
                    },
                    actionLabel = saveAsLabel,
                    duration = SnackbarDuration.Long
                )
                if (result == SnackbarResult.ActionPerformed) {
                    saveAsCurrent()
                }
                viewModel.onSaveResultConsumed()
            }
            null -> {}
        }
    }

    BackHandler(enabled = uiState.isModified) { showDiscardDialog = true }

    val keyboardVisible = WindowInsets.isImeVisible
    val prefs = uiState.userPreferences
    LaunchedEffect(
        prefs.editorTourCompleted,
        prefs.demoDocumentUri,
        uriString,
        uiState.isLoading
    ) {
        showEditorTour = !prefs.editorTourCompleted &&
            !uiState.isLoading &&
            uriString != null &&
            uriString == prefs.demoDocumentUri
    }
    val placeholder = stringResource(uiState.placeholderRes)
    // The URL carries the file's last-modified stamp, so replacing a font file with the same
    // display name changes the URL the page loads instead of leaving the old face cached.
    val customReadingFontUrl = CustomFontStore.webUrl(context, CustomFontSlot.Reading)
    val customCodeFontUrl = CustomFontStore.webUrl(context, CustomFontSlot.Code)
    val editorSettings = remember(
        prefs,
        uiState.previewTheme,
        uiState.capabilities.isMonospaced,
        placeholder,
        customReadingFontUrl,
        customCodeFontUrl
    ) {
        EditorSettings.from(
            preferences = prefs,
            theme = uiState.previewTheme,
            isMonospaced = uiState.capabilities.isMonospaced,
            placeholder = placeholder,
            customReadingFontUrl = customReadingFontUrl,
            customCodeFontUrl = customCodeFontUrl
        )
    }
    LaunchedEffect(editorHost, editorSettings, uiState.isLoading) {
        if (!uiState.isLoading) editorHost.applySettings(editorSettings)
    }
    LaunchedEffect(
        editorHost,
        showSearch,
        searchQuery,
        replaceQuery,
        searchCaseSensitive,
        searchRegex
    ) {
        if (showSearch) {
            editorHost.setSearch(
                query = searchQuery,
                replace = replaceQuery,
                caseSensitive = searchCaseSensitive,
                regexp = searchRegex
            )
        }
    }

    val editorColors = remember(uiState.previewTheme) {
        readerColorsFor(uiState.previewTheme)
    }

    Box(modifier = modifier.fillMaxSize()) {
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = editorColors.surface,
        // The bottom inset is handled once, by the Column below. Letting Scaffold apply
        // safeDrawing and then adding imePadding on top is what leaves a navigation-bar-sized
        // gap between the formatting toolbar and the keyboard.
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = editorColors.surface,
                    titleContentColor = editorColors.content,
                    navigationIconContentColor = editorColors.content,
                    actionIconContentColor = editorColors.content
                ),
                title = {
                    Text(
                        text = uiState.fileName,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(onClick = {
                        if (uiState.isModified) showDiscardDialog = true else onNavigateBack()
                    }) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back)
                        )
                    }
                },
                actions = {
                    if (uiState.capabilities.hasEditorPreview) {
                        IconButton(
                            onClick = {
                                if (uiState.activeTab == EditorTab.Preview) {
                                    viewModel.onTabChanged(EditorTab.Edit)
                                } else {
                                    showPreview()
                                }
                            },
                            enabled = !uiState.isLoading,
                            modifier = capture(TourTarget.EditorPreview)
                        ) {
                            Icon(
                                imageVector = if (uiState.activeTab == EditorTab.Preview) {
                                    Icons.Filled.Edit
                                } else {
                                    Icons.Filled.Visibility
                                },
                                contentDescription = stringResource(
                                    if (uiState.activeTab == EditorTab.Preview) {
                                        R.string.editor_tab_edit
                                    } else {
                                        R.string.editor_tab_preview
                                    }
                                )
                            )
                        }
                    }
                    // In the bar rather than floating over the text, so the keyboard can
                    // never cover it.
                    IconButton(
                        onClick = ::saveCurrent,
                        enabled = uiState.isModified && !uiState.isLoading && !uiState.isSaving
                    ) {
                        Icon(
                            Icons.Filled.Save,
                            contentDescription = stringResource(R.string.editor_save)
                        )
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                // Max(navigation bar, IME), not the sum. When the keyboard is up the IME inset
                // already includes the navigation bar; adding both is the gap this fixes.
                .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
        ) {
            AnimatedVisibility(
                visible = showSearch,
                enter = expandVertically(),
                exit = shrinkVertically()
            ) {
                EditorSearchBar(
                    colors = editorColors,
                    query = searchQuery,
                    replacement = replaceQuery,
                    caseSensitive = searchCaseSensitive,
                    regexp = searchRegex,
                    onQueryChange = { searchQuery = it },
                    onReplacementChange = { replaceQuery = it },
                    onCaseSensitiveChange = { searchCaseSensitive = it },
                    onRegexpChange = { searchRegex = it },
                    onPrevious = editorHost::searchPrevious,
                    onNext = editorHost::searchNext,
                    onReplace = editorHost::replaceNext,
                    onReplaceAll = editorHost::replaceAll,
                    onClose = {
                        showSearch = false
                        editorHost.clearSearch()
                        keyboardController?.hide()
                    }
                )
            }
            when {
                uiState.isLoading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                uiState.errorMessage != null -> {
                    Box(
                        modifier = Modifier.fillMaxSize().padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(uiState.errorMessage?.resolve() ?: stringResource(R.string.error_open_file))
                    }
                }
                else -> {
                    val showEdit = !uiState.capabilities.hasEditorPreview ||
                        uiState.activeTab == EditorTab.Edit

                    if (showEdit) {
                        EditorPageView(
                            host = editorHost,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .then(capture(TourTarget.EditorArea))
                        )
                    } else {
                        // Preview tab
                        val previewText = uiState.previewText
                        val previewMessage = when {
                            previewUnavailable -> stringResource(R.string.editor_preview_unavailable)
                            previewText == null -> stringResource(R.string.editor_rendering_preview)
                            else -> null
                        }
                        if (previewMessage != null) {
                            Box(
                                modifier = Modifier.weight(1f).fillMaxWidth().padding(24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = previewMessage,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                when (previewText) {
                                    is ReaderContent.Markdown -> WebViewPreview(
                                        source = previewText.source,
                                        documentUri = uriString,
                                        fileName = uiState.fileName,
                                        treeUri = treeUri?.toString(),
                                        settings = rendererSettingsFor(
                                            preferences = prefs,
                                            theme = uiState.previewTheme,
                                            // The preview has always wrapped its code blocks. The
                                            // reader's toggle belongs to the reader.
                                            isCodeBlockWrapEnabled = true,
                                            customReadingFontUrl = customReadingFontUrl,
                                            customCodeFontUrl = customCodeFontUrl
                                        ),
                                        onRendererUnavailable = { previewUnavailable = true }
                                    )
                                    is ReaderContent.Html -> {
                                        val previewColors = readerColorsFor(uiState.previewTheme)
                                        HtmlPreview(
                                            source = previewText.source,
                                            backgroundColor = previewColors.surface,
                                            contentColor = previewColors.content
                                        )
                                    }
                                    // Nothing else reaches here: the pane is only offered where
                                    // the format sets `hasEditorPreview`, and the one that does
                                    // renders through the page. Spelled out rather than hidden
                                    // behind an `else` so that a format changing its mind has to
                                    // decide what the editor draws.
                                    is ReaderContent.Spans,
                                    is ReaderContent.Table,
                                    null -> Unit
                                }
                            }
                        }
                    }

                    // Visible when the keyboard is up, for formats with markup to insert.
                    if (uiState.capabilities.hasFormattingToolbar && uiState.activeTab == EditorTab.Edit) {
                        AnimatedVisibility(
                            visible = keyboardVisible,
                            enter = expandVertically(),
                            exit = shrinkVertically()
                        ) {
                            FormattingToolbar(
                                colors = editorColors,
                                onFormat = { action ->
                                    editorHost.applyFormat(action.name)
                                },
                                onSearch = { showSearch = !showSearch },
                                onImage = { showImageDialog = true },
                                onUndo = editorHost::undo,
                                onRedo = editorHost::redo,
                                modifier = capture(TourTarget.EditorToolbar)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            title = { Text(stringResource(R.string.editor_unsaved_title)) },
            text = { Text(stringResource(R.string.editor_discard_body)) },
            confirmButton = {
                TextButton(onClick = {
                    showDiscardDialog = false
                    leaveAfterSave = true
                    saveCurrent()
                }) { Text(stringResource(R.string.editor_save)) }
            },
            dismissButton = {
                TextButton(onClick = { showDiscardDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
                TextButton(onClick = {
                    showDiscardDialog = false
                    onNavigateBack()
                }) { Text(stringResource(R.string.editor_discard_confirm)) }
            }
        )
    }

    if (showEditorTour) {
        CoachTourOverlay(
            steps = listOf(
                TourStep(
                    stringResource(R.string.tour_editor_area_title),
                    stringResource(R.string.tour_editor_area_body),
                    TourTarget.EditorArea
                ),
                TourStep(
                    stringResource(R.string.tour_editor_toolbar_title),
                    stringResource(R.string.tour_editor_toolbar_body),
                    TourTarget.EditorToolbar
                ),
                TourStep(
                    stringResource(R.string.tour_editor_preview_title),
                    stringResource(R.string.tour_editor_preview_body),
                    TourTarget.EditorPreview
                )
            ),
            anchors = tourAnchors,
            onFinish = {
                showEditorTour = false
                viewModel.completeEditorTour()
            },
            onSkip = {
                showEditorTour = false
                viewModel.completeEditorTour()
            },
            onStepChange = { step ->
                if (step.target == TourTarget.EditorToolbar) {
                    editorHost.focus()
                    keyboardController?.show()
                }
            }
        )
    }
    }

    if (showImageDialog) {
        EditorImageDialog(
            onDismiss = { showImageDialog = false },
            onPickLocal = { localImageLauncher.launch(arrayOf("image/*")) },
            onPickPath = { showImagePathPicker = true },
            onAllowFolder = { folderLauncher.launch(null) },
            onInsertNetwork = { alt, url ->
                editorHost.insertImage(alt, url)
                showImageDialog = false
            }
        )
    }

    if (uiState.needsPassword) {
        UnlockDocumentDialog(
            wrongSecret = uiState.passwordError,
            onDismiss = viewModel::dismissPasswordPrompt,
            onUnlock = viewModel::unlock
        )
    }

    if (showImagePathPicker) {
        PathPickerDialog(
            mode = PathPickerMode.Image,
            preference = uiState.userPreferences.fileAccessPreference,
            onDismiss = { showImagePathPicker = false },
            onSelect = { path ->
                showImagePathPicker = false
                showImageDialog = false
                val preference = uiState.userPreferences.fileAccessPreference
                val documentFolder = uriString
                    ?.takeIf { it.startsWith("file:") }
                    ?.let { Uri.parse(it).path }
                    ?.let { File(it).parent }
                val workspaceFolder = uiState.userPreferences.workspaceTreeUri
                    ?.takeIf { it.startsWith("file:") }
                    ?.let { Uri.parse(it).path }
                scope.launch {
                    val relative = (documentFolder ?: workspaceFolder)?.let { folder ->
                        LocalImageStore.importIntoPath(context, folder, path, preference)
                    }
                    if (relative != null) {
                        editorHost.insertImage("", "./$relative")
                    } else {
                        val bytes = FileAccessManager.read(context, path, preference)
                        if (bytes != null) {
                            val extension = File(path).extension.ifBlank { "png" }
                            val cached = File(
                                context.cacheDir,
                                "picked-image-${System.currentTimeMillis()}.$extension"
                            )
                            runCatching { cached.writeBytes(bytes) }
                                .onSuccess {
                                    editorHost.insertImage("", Uri.fromFile(cached).toString())
                                }
                        }
                    }
                }
            }
        )
    }
}

@Composable
private fun EditorImageDialog(
    onDismiss: () -> Unit,
    onPickLocal: () -> Unit,
    onPickPath: () -> Unit,
    onAllowFolder: () -> Unit,
    onInsertNetwork: (alt: String, url: String) -> Unit,
) {
    var mode by rememberSaveable { mutableStateOf("network") }
    var url by rememberSaveable { mutableStateOf("") }
    var alt by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val networkHint = stringResource(R.string.editor_image_network_hint)
    val invalidUrl = stringResource(R.string.editor_image_invalid_url)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.editor_image_title)) },
        text = {
            Column {
                TabRow(
                    selectedTabIndex = if (mode == "network") 0 else 1,
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = Color.Transparent,
                    divider = {}
                ) {
                    Tab(
                        selected = mode == "network",
                        onClick = { mode = "network" },
                        modifier = Modifier.height(40.dp),
                        text = { Text(stringResource(R.string.editor_image_network)) }
                    )
                    Tab(
                        selected = mode == "local",
                        onClick = { mode = "local" },
                        modifier = Modifier.height(40.dp),
                        text = { Text(stringResource(R.string.editor_image_local)) }
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                if (mode == "network") {
                    OutlinedTextField(
                        value = url,
                        onValueChange = { url = it; error = null },
                        singleLine = true,
                        label = { Text(stringResource(R.string.editor_image_url)) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = alt,
                        onValueChange = { alt = it },
                        singleLine = true,
                        label = { Text(stringResource(R.string.editor_image_alt)) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = networkHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    error?.let {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(it, color = MaterialTheme.colorScheme.error)
                    }
                } else {
                    Text(
                        text = stringResource(R.string.editor_image_local_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = onPickLocal,
                        modifier = Modifier.height(44.dp)
                    ) {
                        Icon(Icons.Rounded.FolderOpen, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.editor_image_pick_local))
                    }
                    Column {
                        TextButton(
                            onClick = onPickPath,
                            modifier = Modifier.height(36.dp),
                            contentPadding = PaddingValues(horizontal = 6.dp)
                        ) {
                            Text(stringResource(R.string.editor_image_pick_path))
                        }
                        TextButton(
                            onClick = onAllowFolder,
                            modifier = Modifier.height(36.dp),
                            contentPadding = PaddingValues(horizontal = 6.dp)
                        ) {
                            Text(stringResource(R.string.folder_access_title))
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (mode == "network") {
                TextButton(onClick = {
                    if (!url.startsWith("http://") && !url.startsWith("https://")) {
                        error = invalidUrl
                    } else {
                        onInsertNetwork(alt, url)
                    }
                }) {
                    Text(stringResource(R.string.editor_image_insert))
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

/** The editor page in whichever surface is drawing it. */
@Composable
private fun EditorPageView(
    host: EditorWebViewHost,
    modifier: Modifier = Modifier
) {
    val page = host.webView
    AndroidView(
        modifier = modifier.fillMaxSize(),
        factory = { context ->
            FrameLayout(context).apply {
                (page.parent as? ViewGroup)?.removeView(page)
                addView(
                    page,
                    ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                )
            }
        }
    )
}

/** What the formatting toolbar can ask for; the page decides how to insert it. */
enum class FormatAction {
    Bold,
    Italic,
    Strikethrough,
    Heading1,
    Heading2,
    Heading3,
    Bullet,
    Numbered,
    HorizontalRule,
    InlineCode,
    CodeBlock,
    Blockquote,
    Link
}

@Composable
private fun EditorSearchBar(
    colors: ViewerColors,
    query: String,
    replacement: String,
    caseSensitive: Boolean,
    regexp: Boolean,
    onQueryChange: (String) -> Unit,
    onReplacementChange: (String) -> Unit,
    onCaseSensitiveChange: (Boolean) -> Unit,
    onRegexpChange: (Boolean) -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onReplace: () -> Unit,
    onReplaceAll: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = colors.content,
        unfocusedTextColor = colors.content,
        cursorColor = colors.content,
        focusedBorderColor = colors.content.copy(alpha = 0.6f),
        unfocusedBorderColor = colors.muted.copy(alpha = 0.5f),
        focusedPlaceholderColor = colors.muted,
        unfocusedPlaceholderColor = colors.muted
    )

    Surface(
        modifier = modifier,
        color = colors.tonalContainer,
        contentColor = colors.content,
        tonalElevation = 1.dp
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium,
                    placeholder = { Text(stringResource(R.string.editor_search_hint)) },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onNext() }),
                    colors = fieldColors,
                    modifier = Modifier.weight(1f).focusRequester(focusRequester)
                )
                IconButton(onClick = onPrevious) {
                    Icon(
                        Icons.Rounded.KeyboardArrowUp,
                        contentDescription = stringResource(R.string.editor_search_previous)
                    )
                }
                IconButton(onClick = onNext) {
                    Icon(
                        Icons.Rounded.KeyboardArrowDown,
                        contentDescription = stringResource(R.string.editor_search_next)
                    )
                }
                IconButton(onClick = onClose) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.editor_search_close)
                    )
                }
            }
            OutlinedTextField(
                value = replacement,
                onValueChange = onReplacementChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium,
                placeholder = { Text(stringResource(R.string.editor_replace_hint)) },
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                FilterChip(
                    selected = caseSensitive,
                    onClick = { onCaseSensitiveChange(!caseSensitive) },
                    label = { Text("Aa") }
                )
                FilterChip(
                    selected = regexp,
                    onClick = { onRegexpChange(!regexp) },
                    label = { Text(".*") }
                )
                Spacer(modifier = Modifier.weight(1f))
                TextButton(onClick = onReplace) {
                    Text(stringResource(R.string.editor_replace))
                }
                TextButton(onClick = onReplaceAll) {
                    Text(stringResource(R.string.editor_replace_all))
                }
            }
        }
    }
}

@Composable
private fun FormattingToolbar(
    colors: ViewerColors,
    onFormat: (FormatAction) -> Unit,
    onSearch: () -> Unit,
    onImage: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        tonalElevation = 2.dp,
        color = colors.tonalContainer,
        contentColor = colors.content,
        modifier = modifier.fillMaxWidth()
    ) {
        Column {
            HorizontalDivider()
            Row(
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 4.dp, vertical = 2.dp)
            ) {
                FormatIconButton(Icons.Filled.Search, R.string.editor_search_replace) {
                    onSearch()
                }
                FormatIconButton(Icons.Filled.Image, R.string.editor_insert_image) {
                    onImage()
                }
                FormatIconButton(Icons.Filled.Undo, R.string.editor_undo) {
                    onUndo()
                }
                FormatIconButton(Icons.Filled.Redo, R.string.editor_redo) {
                    onRedo()
                }
                FormatIconButton(Icons.Filled.FormatBold, R.string.format_bold) {
                    onFormat(FormatAction.Bold)
                }
                FormatIconButton(Icons.Filled.FormatItalic, R.string.format_italic) {
                    onFormat(FormatAction.Italic)
                }
                FormatIconButton(
                    Icons.Filled.FormatStrikethrough,
                    R.string.format_strikethrough
                ) { onFormat(FormatAction.Strikethrough) }
                FormatTextButton("H1") { onFormat(FormatAction.Heading1) }
                FormatTextButton("H2") { onFormat(FormatAction.Heading2) }
                FormatTextButton("H3") { onFormat(FormatAction.Heading3) }
                FormatIconButton(
                    Icons.AutoMirrored.Filled.FormatListBulleted,
                    R.string.format_bullet_list
                ) { onFormat(FormatAction.Bullet) }
                FormatIconButton(
                    Icons.Filled.FormatListNumbered,
                    R.string.format_numbered_list
                ) { onFormat(FormatAction.Numbered) }
                FormatIconButton(
                    Icons.Filled.HorizontalRule,
                    R.string.format_horizontal_rule
                ) { onFormat(FormatAction.HorizontalRule) }
                FormatIconButton(Icons.Filled.Code, R.string.format_inline_code) {
                    onFormat(FormatAction.InlineCode)
                }
                FormatTextButton("```") { onFormat(FormatAction.CodeBlock) }
                FormatIconButton(Icons.Filled.FormatQuote, R.string.format_blockquote) {
                    onFormat(FormatAction.Blockquote)
                }
                FormatIconButton(Icons.Filled.Link, R.string.format_link) {
                    onFormat(FormatAction.Link)
                }
                Spacer(modifier = Modifier.width(4.dp))
            }
        }
    }
}

@Composable
private fun FormatIconButton(
    icon: ImageVector,
    @StringRes contentDescription: Int,
    onClick: () -> Unit
) {
    IconButton(onClick = onClick, modifier = Modifier.size(40.dp)) {
        Icon(
            imageVector = icon,
            contentDescription = stringResource(contentDescription),
            modifier = Modifier.size(20.dp),
            tint = LocalContentColor.current
        )
    }
}

@Composable
private fun FormatTextButton(label: String, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(40.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = LocalContentColor.current
        )
    }
}


