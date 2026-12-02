package com.yansui.writer.ui.screens

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.yansui.writer.R
import com.yansui.writer.data.DocumentFolderGrants
import com.yansui.writer.file.tryTakePersistablePermission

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
    var grantsVersion by remember { mutableIntStateOf(0) }
    val folderGrants = remember(grantsVersion) {
        DocumentFolderGrants.all(context).toList().sortedBy { it.first }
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
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.permissions_title)) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.action_back)
                        )
                    }
                }
            )
        }
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(paddingValues),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Text(
                    text = stringResource(R.string.permissions_intro),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                )
            }

            item {
                PermissionSection(
                    icon = { Icon(Icons.Rounded.FolderOpen, contentDescription = null) },
                    title = stringResource(R.string.settings_workspace),
                    subtitle = workspaceLabel
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { workspacePicker.launch(null) }) {
                            Text(
                                stringResource(
                                    if (preferences.workspaceTreeUri == null) {
                                        R.string.settings_workspace_choose
                                    } else {
                                        R.string.settings_workspace_change
                                    }
                                )
                            )
                        }
                        if (preferences.workspaceTreeUri != null) {
                            TextButton(onClick = viewModel::clearWorkspace) {
                                Text(stringResource(R.string.settings_workspace_clear))
                            }
                        }
                    }
                }
            }

            item {
                PermissionSection(
                    icon = { Icon(Icons.Rounded.Security, contentDescription = null) },
                    title = stringResource(R.string.permissions_document_folders),
                    subtitle = stringResource(R.string.permissions_document_folders_subtitle)
                ) {
                    if (folderGrants.isEmpty()) {
                        Text(
                            text = stringResource(R.string.permissions_no_folder_grants),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            folderGrants.forEach { (documentUri, treeUri) ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = displayNameOf(documentUri),
                                            style = MaterialTheme.typography.bodyMedium,
                                            maxLines = 1
                                        )
                                        Text(
                                            text = displayNameOf(treeUri),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1
                                        )
                                    }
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
                            }
                        }
                    }
                }
            }

            item {
                PermissionSection(
                    icon = { Icon(Icons.Rounded.Language, contentDescription = null) },
                    title = stringResource(R.string.settings_network_images),
                    subtitle = stringResource(R.string.settings_network_images_subtitle)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = stringResource(
                                if (preferences.allowNetworkImages) {
                                    R.string.permissions_enabled
                                } else {
                                    R.string.permissions_disabled
                                }
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = preferences.allowNetworkImages,
                            onCheckedChange = viewModel::setAllowNetworkImages
                        )
                    }
                }
            }

            item {
                PermissionSection(
                    icon = { Icon(Icons.Rounded.Security, contentDescription = null) },
                    title = stringResource(R.string.permissions_system),
                    subtitle = stringResource(R.string.permissions_system_subtitle)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = stringResource(R.string.permissions_system_detail),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(onClick = {
                            context.startActivity(
                                Intent(
                                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    Uri.parse("package:${context.packageName}")
                                )
                            )
                        }) {
                            Text(stringResource(R.string.permissions_open_settings))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionSection(
    icon: @Composable () -> Unit,
    title: String,
    subtitle: String,
    content: @Composable () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.padding(end = 12.dp)
                ) {
                    Column(modifier = Modifier.padding(10.dp)) { icon() }
                }
                Column {
                    Text(text = title, style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            content()
        }
    }
}

private fun displayNameOf(uri: String): String =
    runCatching {
        Uri.decode(Uri.parse(uri).lastPathSegment.orEmpty())
    }.getOrNull()?.takeIf { it.isNotBlank() } ?: uri
