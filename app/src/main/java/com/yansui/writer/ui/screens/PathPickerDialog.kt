@file:Suppress("MatchingDeclarationName")

package com.yansui.writer.ui.screens

import android.os.Environment
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yansui.writer.R
import com.yansui.writer.data.FileAccessPreference
import com.yansui.writer.file.FileAccessManager
import com.yansui.writer.file.PathEntry
import com.yansui.writer.file.StorageAccess
import java.io.File

enum class PathPickerMode { Folder, Image }

private val IMAGE_EXTENSIONS = setOf("png", "jpg", "jpeg", "gif", "webp", "bmp", "svg", "avif")
private const val BYTES_PER_KIB = 1024L
private const val BYTES_PER_MIB = BYTES_PER_KIB * 1024L

@Composable
fun PathPickerDialog(
    mode: PathPickerMode,
    preference: FileAccessPreference,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit,
    initialPath: String? = null,
) {
    val context = LocalContext.current
    val startPath = remember(initialPath) {
        initialPath?.takeIf { it.isNotBlank() }
            ?: if (StorageAccess.hasAllFilesAccess(context)) {
                Environment.getExternalStorageDirectory().absolutePath
            } else {
                "/"
            }
    }
    var currentPath by remember { mutableStateOf(startPath) }
    var entries by remember { mutableStateOf<List<PathEntry>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }

    LaunchedEffect(currentPath, preference) {
        loading = true
        failed = false
        val result = FileAccessManager.list(context, currentPath, preference)
        entries = result.orEmpty()
            .filter { entry ->
                entry.isDirectory || (mode == PathPickerMode.Image && entry.isImage())
            }
        failed = result == null
        loading = false
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(
                    if (mode == PathPickerMode.Folder) {
                        R.string.path_picker_folder_title
                    } else {
                        R.string.path_picker_image_title
                    }
                )
            )
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = {
                            val parent = File(currentPath).parent
                            if (parent != null) currentPath = parent
                        },
                        enabled = currentPath != "/" && !loading
                    ) {
                        Icon(
                            Icons.Rounded.KeyboardArrowUp,
                            contentDescription = stringResource(R.string.path_picker_up)
                        )
                    }
                    Text(
                        text = currentPath,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp)
                ) {
                    when {
                        loading -> Column(
                            modifier = Modifier.fillMaxWidth().padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp))
                        }
                        failed -> Text(
                            text = stringResource(R.string.path_picker_failed),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(16.dp)
                        )
                        entries.isEmpty() -> Text(
                            text = stringResource(R.string.path_picker_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                        else -> LazyColumn(
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 6.dp)
                        ) {
                            items(entries, key = { it.path }) { entry ->
                                PathEntryRow(entry) {
                                    if (entry.isDirectory) {
                                        currentPath = entry.path
                                    } else {
                                        onSelect(entry.path)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (mode == PathPickerMode.Folder) {
                TextButton(onClick = { onSelect(currentPath) }, enabled = !loading && !failed) {
                    Text(stringResource(R.string.path_picker_choose_this))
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

@Composable
private fun PathEntryRow(entry: PathEntry, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = if (entry.isDirectory) Icons.Rounded.Folder else Icons.Rounded.Description,
            contentDescription = null,
            tint = if (entry.isDirectory) {
                MaterialTheme.colorScheme.secondary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = entry.name,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!entry.isDirectory) {
                Text(
                    text = formatSize(entry.size),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private fun PathEntry.isImage(): Boolean = !isDirectory &&
    name.substringAfterLast('.', "").lowercase() in IMAGE_EXTENSIONS

private fun formatSize(bytes: Long): String = when {
    bytes >= BYTES_PER_MIB -> "${bytes / BYTES_PER_MIB} MB"
    bytes >= BYTES_PER_KIB -> "${bytes / BYTES_PER_KIB} KB"
    else -> "$bytes B"
}
