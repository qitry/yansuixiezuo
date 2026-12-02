package com.yansui.writer.ui.screens

import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.yansui.writer.R
import com.yansui.writer.data.DocumentFolderGrants
import com.yansui.writer.data.FileAccessPreference
import com.yansui.writer.file.StorageAccess
import com.yansui.writer.file.tryTakePersistablePermission
import com.yansui.writer.ui.expressive.ActionRow
import com.yansui.writer.ui.expressive.CollapsingLargeTopBar
import com.yansui.writer.ui.expressive.ControlSettingsRow
import com.yansui.writer.ui.expressive.InfoSettingsRow
import com.yansui.writer.ui.expressive.SectionHeader
import com.yansui.writer.ui.expressive.SegmentPosition
import com.yansui.writer.ui.expressive.SegmentedGroup
import com.yansui.writer.ui.expressive.SwitchSettingsRow
import com.yansui.writer.ui.expressive.rememberExpressiveScrollBehavior
import kotlinx.coroutines.launch
import rikka.shizuku.Shizuku

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PermissionsScreen(
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = viewModel(
        factory = SettingsViewModel.factory(
            application = LocalContext.current.applicationContext as Application
        )
    )
) {
    val context = LocalContext.current
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val scrollBehavior = rememberExpressiveScrollBehavior()
    var grantsVersion by remember { mutableIntStateOf(0) }
    var showWorkspacePathPicker by remember { mutableStateOf(false) }
    var allFilesGranted by remember { mutableStateOf(StorageAccess.hasAllFilesAccess(context)) }
    var rootGranted by remember { mutableStateOf(false) }
    var checkingRoot by remember { mutableStateOf(false) }
    var shizukuGranted by remember { mutableStateOf(StorageAccess.hasShizukuPermission()) }
    val shizukuInstalled = remember { StorageAccess.isShizukuInstalled(context) }
    val folderGrants = remember(grantsVersion) {
        DocumentFolderGrants.all(context).toList().sortedBy { it.first }
    }

    LifecycleResumeEffect(Unit) {
        allFilesGranted = StorageAccess.hasAllFilesAccess(context)
        shizukuGranted = StorageAccess.hasShizukuPermission()
        onPauseOrDispose {}
    }

    val shizukuListener = remember {
        Shizuku.OnRequestPermissionResultListener { _, grantResult ->
            shizukuGranted = grantResult == PackageManager.PERMISSION_GRANTED
            if (shizukuGranted) {
                viewModel.setFileAccessPreference(FileAccessPreference.Shizuku)
            }
        }
    }
    DisposableEffect(Unit) {
        runCatching { Shizuku.addRequestPermissionResultListener(shizukuListener) }
        onDispose {
            runCatching { Shizuku.removeRequestPermissionResultListener(shizukuListener) }
        }
    }

    val workspacePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            context.contentResolver.tryTakePersistablePermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
            viewModel.setWorkspace(uri)
        }
    }
    val workspaceLabel = preferences.workspaceTreeUri?.let { raw ->
        runCatching { Uri.decode(Uri.parse(raw).lastPathSegment.orEmpty()) }
            .getOrNull()?.takeIf { it.isNotBlank() }
    } ?: stringResource(R.string.workspace_not_set)

    Scaffold(
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        topBar = {
            CollapsingLargeTopBar(
                title = stringResource(R.string.permissions_title),
                scrollBehavior = scrollBehavior,
                onNavigateBack = onNavigateBack,
                navigateBackDescription = stringResource(R.string.action_back)
            )
        }
    ) { paddingValues: PaddingValues ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(paddingValues),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp)
        ) {
            item {
                Text(
                    text = stringResource(R.string.permissions_intro),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)
                )
            }

            item {
                SectionHeader(
                    title = stringResource(R.string.permissions_section_access),
                    modifier = Modifier.padding(top = 8.dp)
                )
                SegmentedGroup {
                    ControlSettingsRow(
                        position = SegmentPosition.First,
                        icon = Icons.Rounded.FolderOpen,
                        title = stringResource(R.string.settings_workspace),
                        subtitle = workspaceLabel
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(onClick = { workspacePicker.launch(null) }) {
                                    Text(stringResource(R.string.settings_workspace_change))
                                }
                                TextButton(onClick = { showWorkspacePathPicker = true }) {
                                    Text(stringResource(R.string.settings_workspace_path))
                                }
                            }
                            if (preferences.workspaceTreeUri != null) {
                                TextButton(onClick = viewModel::clearWorkspace) {
                                    Text(stringResource(R.string.settings_workspace_clear))
                                }
                            }
                        }
                    }
                    ControlSettingsRow(
                        position = SegmentPosition.Middle,
                        icon = Icons.Rounded.Security,
                        title = stringResource(R.string.permissions_all_files),
                        subtitle = stringResource(
                            if (allFilesGranted) {
                                R.string.permissions_access_granted
                            } else {
                                R.string.permissions_all_files_body
                            }
                        )
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedButton(
                                onClick = { StorageAccess.openAllFilesSettings(context) },
                                enabled = !allFilesGranted
                            ) {
                                Text(
                                    stringResource(
                                        if (allFilesGranted) {
                                            R.string.permissions_access_granted
                                        } else {
                                            R.string.permissions_grant
                                        }
                                    )
                                )
                            }
                        }
                    }
                    ControlSettingsRow(
                        position = SegmentPosition.Middle,
                        icon = Icons.Rounded.Terminal,
                        title = stringResource(R.string.permissions_root),
                        subtitle = stringResource(R.string.permissions_root_body)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        checkingRoot = true
                                        rootGranted = StorageAccess.hasRoot()
                                        if (rootGranted) {
                                            viewModel.setFileAccessPreference(FileAccessPreference.Root)
                                        }
                                        checkingRoot = false
                                    }
                                },
                                enabled = !checkingRoot && !rootGranted
                            ) {
                                if (checkingRoot) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Text(
                                        stringResource(
                                            if (rootGranted) {
                                                R.string.permissions_access_granted
                                            } else {
                                                R.string.permissions_root_action
                                            }
                                        )
                                    )
                                }
                            }
                        }
                    }
                    ControlSettingsRow(
                        position = SegmentPosition.Last,
                        icon = Icons.Rounded.Terminal,
                        title = stringResource(R.string.permissions_shizuku),
                        subtitle = stringResource(
                            when {
                                shizukuGranted -> R.string.permissions_access_granted
                                shizukuInstalled -> R.string.permissions_shizuku_body
                                else -> R.string.permissions_shizuku_not_installed
                            }
                        )
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedButton(
                                onClick = {
                                    if (shizukuInstalled) {
                                        runCatching { StorageAccess.requestShizukuPermission() }
                                    } else {
                                        runCatching {
                                            context.startActivity(
                                                Intent(
                                                    Intent.ACTION_VIEW,
                                                    Uri.parse("https://shizuku.rikka.app/")
                                                )
                                            )
                                        }
                                    }
                                },
                                enabled = !shizukuGranted
                            ) {
                                Text(
                                    stringResource(
                                        when {
                                            shizukuGranted -> R.string.permissions_access_granted
                                            shizukuInstalled -> R.string.permissions_grant
                                            else -> R.string.permissions_shizuku_install
                                        }
                                    )
                                )
                            }
                        }
                    }
                }
            }

            item {
                SectionHeader(
                    title = stringResource(R.string.permissions_section_network),
                    modifier = Modifier.padding(top = 20.dp)
                )
                SegmentedGroup {
                    SwitchSettingsRow(
                        position = SegmentPosition.Single,
                        icon = Icons.Rounded.Language,
                        title = stringResource(R.string.settings_network_images),
                        subtitle = stringResource(R.string.settings_network_images_subtitle),
                        checked = preferences.allowNetworkImages,
                        onCheckedChange = viewModel::setAllowNetworkImages
                    )
                }
            }

            item {
                SectionHeader(
                    title = stringResource(R.string.permissions_section_folder_grants),
                    modifier = Modifier.padding(top = 20.dp)
                )
                SegmentedGroup {
                    if (folderGrants.isEmpty()) {
                        InfoSettingsRow(
                            position = SegmentPosition.Single,
                            title = stringResource(R.string.permissions_no_folder_grants),
                            icon = Icons.Rounded.FolderOpen
                        )
                    } else {
                        folderGrants.forEachIndexed { index, (documentUri, treeUri) ->
                            InfoSettingsRow(
                                position = when {
                                    folderGrants.size == 1 -> SegmentPosition.Single
                                    index == 0 -> SegmentPosition.First
                                    index == folderGrants.lastIndex -> SegmentPosition.Last
                                    else -> SegmentPosition.Middle
                                },
                                title = displayNameOf(documentUri),
                                subtitle = displayNameOf(treeUri),
                                icon = Icons.Rounded.FolderOpen,
                                trailing = {
                                    TextButton(onClick = {
                                        DocumentFolderGrants.remove(context, documentUri)
                                        runCatching {
                                            context.contentResolver.releasePersistableUriPermission(
                                                Uri.parse(treeUri),
                                                Intent.FLAG_GRANT_READ_URI_PERMISSION
                                            )
                                        }
                                        grantsVersion++
                                    }) {
                                        Text(stringResource(R.string.permissions_revoke))
                                    }
                                }
                            )
                        }
                    }
                }
            }

            item {
                SectionHeader(
                    title = stringResource(R.string.permissions_section_system),
                    modifier = Modifier.padding(top = 20.dp)
                )
                SegmentedGroup {
                    ActionRow(
                        position = SegmentPosition.Single,
                        title = stringResource(R.string.permissions_open_settings),
                        subtitle = stringResource(R.string.permissions_system_detail),
                        icon = Icons.Rounded.Security,
                        onClick = {
                            context.startActivity(
                                Intent(
                                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    Uri.parse("package:${context.packageName}")
                                )
                            )
                        }
                    )
                }
            }
        }
    }

    if (showWorkspacePathPicker) {
        PathPickerDialog(
            mode = PathPickerMode.Folder,
            preference = preferences.fileAccessPreference,
            onDismiss = { showWorkspacePathPicker = false },
            onSelect = { path ->
                viewModel.setWorkspacePath(path)
                showWorkspacePathPicker = false
            }
        )
    }
}

private fun displayNameOf(uri: String): String =
    runCatching {
        Uri.decode(Uri.parse(uri).lastPathSegment.orEmpty())
    }.getOrNull()?.takeIf { it.isNotBlank() } ?: uri
