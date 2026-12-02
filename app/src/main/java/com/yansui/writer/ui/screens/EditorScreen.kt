package com.yansui.writer.ui.screens

import android.app.Application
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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.material.icons.filled.FormatItalic
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.filled.FormatStrikethrough
import androidx.compose.material.icons.filled.HorizontalRule
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.yansui.writer.R
import com.yansui.writer.data.CustomFontSlot
import com.yansui.writer.data.CustomFontStore
import com.yansui.writer.data.DocumentFolderGrants
import com.yansui.writer.file.tryTakePersistablePermission
import com.yansui.writer.format.ReaderContent
import com.yansui.writer.ui.resolve
import com.yansui.writer.ui.reader.WebViewPreview
import com.yansui.writer.webview.EditorSettings
import com.yansui.writer.webview.EditorWebViewHost
import com.yansui.writer.webview.rendererSettingsFor
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EditorScreen(
    uriString: String?,
    onNavigateBack: () -> Unit,
    onSaveComplete: () -> Unit,
    modifier: Modifier = Modifier,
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
    var folderMenuExpanded by remember { mutableStateOf(false) }
    var showDiscardDialog by rememberSaveable { mutableStateOf(false) }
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
        DocumentFolderGrants.get(context, uriString)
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

    val editorHost = remember(context, scope) {
        EditorWebViewHost(context, scope) { text -> viewModel.onTextChanged(text) }
    }
    DisposableEffect(editorHost) {
        onDispose { editorHost.destroy() }
    }

    // Adopted once the document is loaded: the draft's path has to carry the real file name,
    // because the editor resolves the document's relative images against it.
    var documentPath by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(editorHost, uiState.isLoading, treeUri) {
        if (!uiState.isLoading) {
            val path = editorHost.adoptDocument(
                uriString = uriString,
                fileName = uiState.fileName,
                treeUriString = treeUri?.toString()
            )
            documentPath = path
            editorHost.showDocument(uiState.text, path)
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
    val placeholder = stringResource(uiState.placeholderRes)
    // The URL carries the file's last-modified stamp, so replacing a font file with the same
    // display name changes the URL the page loads instead of leaving the old face cached.
    val customReadingFontUrl = CustomFontStore.webUrl(context, CustomFontSlot.Reading)
    val customCodeFontUrl = CustomFontStore.webUrl(context, CustomFontSlot.Code)
    val editorSettings = remember(
        prefs,
        uiState.isPreviewDark,
        uiState.capabilities.isMonospaced,
        placeholder,
        customReadingFontUrl,
        customCodeFontUrl
    ) {
        EditorSettings.from(
            preferences = prefs,
            isDark = uiState.isPreviewDark,
            isMonospaced = uiState.capabilities.isMonospaced,
            placeholder = placeholder,
            customReadingFontUrl = customReadingFontUrl,
            customCodeFontUrl = customCodeFontUrl
        )
    }
    LaunchedEffect(editorHost, editorSettings, uiState.isLoading) {
        if (!uiState.isLoading) editorHost.applySettings(editorSettings)
    }

    Scaffold(
        modifier = modifier,
        // The bottom inset is handled once, by the Column below. Letting Scaffold apply
        // safeDrawing and then adding imePadding on top is what leaves a navigation-bar-sized
        // gap between the formatting toolbar and the keyboard.
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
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
                    Box {
                        IconButton(onClick = { folderMenuExpanded = true }) {
                            Icon(
                                Icons.Filled.MoreVert,
                                contentDescription = stringResource(R.string.editor_more_options)
                            )
                        }
                        DropdownMenu(
                            expanded = folderMenuExpanded,
                            onDismissRequest = { folderMenuExpanded = false }
                        ) {
                            DropdownMenuItem(
                                leadingIcon = {
                                    Icon(Icons.Rounded.FolderOpen, contentDescription = null)
                                },
                                text = { Text(stringResource(R.string.folder_access_title)) },
                                enabled = uriString != null,
                                onClick = {
                                    folderMenuExpanded = false
                                    folderLauncher.launch(null)
                                }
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
                    if (uiState.capabilities.hasEditorPreview) {
                        PrimaryTabRow(selectedTabIndex = if (uiState.activeTab == EditorTab.Edit) 0 else 1) {
                            Tab(
                                selected = uiState.activeTab == EditorTab.Edit,
                                onClick = { viewModel.onTabChanged(EditorTab.Edit) }
                            ) {
                                Text(
                                    text = stringResource(R.string.editor_tab_edit),
                                    modifier = Modifier.padding(vertical = 12.dp),
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                            Tab(
                                selected = uiState.activeTab == EditorTab.Preview,
                                onClick = {
                                    keyboardController?.hide()
                                    // The page's change report is debounced; sync it before
                                    // the preview renders, or the preview shows the previous
                                    // keystroke.
                                    editorHost.requestText { text ->
                                        if (text != null && text != uiState.text) {
                                            viewModel.onTextChanged(text)
                                        }
                                        viewModel.onTabChanged(EditorTab.Preview)
                                    }
                                }
                            ) {
                                Text(
                                    text = stringResource(R.string.editor_tab_preview),
                                    modifier = Modifier.padding(vertical = 12.dp),
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }

                    val showEdit = !uiState.capabilities.hasEditorPreview ||
                        uiState.activeTab == EditorTab.Edit

                    if (showEdit) {
                        EditorPageView(
                            host = editorHost,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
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
                                            isDark = uiState.isPreviewDark,
                                            // The preview has always wrapped its code blocks. The
                                            // reader's toggle belongs to the reader.
                                            isCodeBlockWrapEnabled = true,
                                            customReadingFontUrl = customReadingFontUrl,
                                            customCodeFontUrl = customCodeFontUrl
                                        ),
                                        onRendererUnavailable = { previewUnavailable = true }
                                    )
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
                            FormattingToolbar(onFormat = { action ->
                                editorHost.applyFormat(action.name)
                            })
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
private fun FormattingToolbar(onFormat: (FormatAction) -> Unit) {
    Surface(
        tonalElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            HorizontalDivider()
            Row(
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 4.dp, vertical = 2.dp)
            ) {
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
                FormatDivider()
                FormatTextButton("H1") { onFormat(FormatAction.Heading1) }
                FormatTextButton("H2") { onFormat(FormatAction.Heading2) }
                FormatTextButton("H3") { onFormat(FormatAction.Heading3) }
                FormatDivider()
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
                FormatDivider()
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
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun FormatTextButton(label: String, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(40.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun FormatDivider(modifier: Modifier = Modifier) {
    // Horizontal padding rather than two Spacers, so this emits a single element.
    VerticalDivider(
        modifier = modifier
            .padding(horizontal = 2.dp)
            .height(24.dp)
    )
}
