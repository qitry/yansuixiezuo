package com.yansui.writer.ui.screens

import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.yansui.writer.R
import com.yansui.writer.data.FileAccessPreference
import com.yansui.writer.file.EncryptedDocumentStore
import com.yansui.writer.file.StorageAccess
import com.yansui.writer.file.tryTakePersistablePermission
import kotlinx.coroutines.launch
import rikka.shizuku.Shizuku
import java.io.File

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun OnboardingScreen(
    onComplete: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: OnboardingViewModel = viewModel(
        factory = OnboardingViewModel.factory(
            LocalContext.current.applicationContext as Application
        )
    )
) {
    val context = LocalContext.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    val pagerState = rememberPagerState(pageCount = { 4 })
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current

    var workspaceUri by rememberSaveable { mutableStateOf<String?>(null) }
    var allowNetworkImages by rememberSaveable { mutableStateOf(true) }
    var recoveryCode by rememberSaveable {
        mutableStateOf(EncryptedDocumentStore.newRecoveryCode())
    }
    var accessPreferenceName by rememberSaveable {
        mutableStateOf(FileAccessPreference.System.name)
    }
    var allFilesGranted by remember { mutableStateOf(StorageAccess.hasAllFilesAccess(context)) }
    var rootGranted by remember { mutableStateOf(false) }
    var checkingRoot by remember { mutableStateOf(false) }
    var shizukuGranted by remember { mutableStateOf(StorageAccess.hasShizukuPermission()) }
    var showPathPicker by remember { mutableStateOf(false) }

    val accessPreference = FileAccessPreference.valueOf(accessPreferenceName)
    val shizukuInstalled = remember { StorageAccess.isShizukuInstalled(context) }

    LifecycleResumeEffect(Unit) {
        allFilesGranted = StorageAccess.hasAllFilesAccess(context)
        shizukuGranted = StorageAccess.hasShizukuPermission()
        if (allFilesGranted && accessPreferenceName == FileAccessPreference.System.name) {
            accessPreferenceName = FileAccessPreference.AllFiles.name
        }
        if (shizukuGranted && accessPreferenceName == FileAccessPreference.System.name) {
            accessPreferenceName = FileAccessPreference.Shizuku.name
        }
        onPauseOrDispose {}
    }

    val shizukuListener = remember {
        Shizuku.OnRequestPermissionResultListener { _, grantResult ->
            shizukuGranted = grantResult == PackageManager.PERMISSION_GRANTED
            if (shizukuGranted) accessPreferenceName = FileAccessPreference.Shizuku.name
        }
    }
    DisposableEffect(Unit) {
        runCatching { Shizuku.addRequestPermissionResultListener(shizukuListener) }
        onDispose {
            runCatching { Shizuku.removeRequestPermissionResultListener(shizukuListener) }
        }
    }

    val legacyStorageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        allFilesGranted = StorageAccess.hasAllFilesAccess(context)
        if (allFilesGranted) accessPreferenceName = FileAccessPreference.AllFiles.name
    }

    val workspacePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            context.contentResolver.tryTakePersistablePermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
            workspaceUri = uri.toString()
            if (accessPreference == FileAccessPreference.System) {
                accessPreferenceName = FileAccessPreference.System.name
            }
        }
    }

    val workspaceLabel = workspaceUri?.let {
        runCatching { Uri.decode(Uri.parse(it).lastPathSegment.orEmpty()) }
            .getOrNull()?.takeIf { name -> name.isNotBlank() }
    } ?: stringResource(R.string.onboarding_workspace_none)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.weight(1f).fillMaxWidth()
        ) { page ->
            when (page) {
                0 -> OnboardingPage(
                    icon = {
                        Image(
                            painter = painterResource(R.drawable.ic_logo),
                            contentDescription = null,
                            colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.primary),
                            modifier = Modifier.size(104.dp)
                        )
                    },
                    eyebrow = stringResource(R.string.onboarding_page_home_eyebrow),
                    title = stringResource(R.string.onboarding_page_home_title),
                    body = stringResource(R.string.onboarding_page_home_body),
                )

                1 -> OnboardingPage(
                    icon = { OnboardingIcon(Icons.Rounded.Security) },
                    eyebrow = stringResource(R.string.onboarding_page_permission_eyebrow),
                    title = stringResource(R.string.onboarding_page_permission_title),
                    body = stringResource(R.string.onboarding_page_permission_body),
                ) {
                    Spacer(modifier = Modifier.height(18.dp))
                    AccessOptionCard(
                        title = stringResource(R.string.onboarding_all_files_title),
                        subtitle = stringResource(R.string.onboarding_all_files_body),
                        granted = allFilesGranted,
                        actionLabel = stringResource(
                            if (allFilesGranted) {
                                R.string.onboarding_access_granted
                            } else {
                                R.string.onboarding_all_files_action
                            }
                        ),
                        onAction = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                StorageAccess.openAllFilesSettings(context)
                            } else {
                                legacyStorageLauncher.launch(
                                    arrayOf(
                                        android.Manifest.permission.READ_EXTERNAL_STORAGE,
                                        android.Manifest.permission.WRITE_EXTERNAL_STORAGE
                                    )
                                )
                            }
                        }
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    AccessOptionCard(
                        title = stringResource(R.string.onboarding_root_title),
                        subtitle = stringResource(R.string.onboarding_root_body),
                        granted = rootGranted,
                        busy = checkingRoot,
                        actionLabel = stringResource(
                            if (rootGranted) {
                                R.string.onboarding_access_granted
                            } else {
                                R.string.onboarding_root_action
                            }
                        ),
                        onAction = {
                            scope.launch {
                                checkingRoot = true
                                val granted = StorageAccess.hasRoot()
                                rootGranted = granted
                                if (granted) {
                                    accessPreferenceName = FileAccessPreference.Root.name
                                }
                                checkingRoot = false
                            }
                        }
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    AccessOptionCard(
                        title = stringResource(R.string.onboarding_shizuku_title),
                        subtitle = stringResource(
                            if (shizukuInstalled) {
                                R.string.onboarding_shizuku_body
                            } else {
                                R.string.onboarding_shizuku_not_installed
                            }
                        ),
                        granted = shizukuGranted,
                        actionLabel = stringResource(
                            when {
                                shizukuGranted -> R.string.onboarding_access_granted
                                !shizukuInstalled -> R.string.onboarding_shizuku_install
                                else -> R.string.onboarding_shizuku_action
                            }
                        ),
                        onAction = {
                            if (!shizukuInstalled) {
                                runCatching {
                                    context.startActivity(
                                        Intent(
                                            Intent.ACTION_VIEW,
                                            Uri.parse("https://shizuku.rikka.app/")
                                        )
                                    )
                                }
                            } else {
                                runCatching { StorageAccess.requestShizukuPermission() }
                            }
                        }
                    )
                }

                2 -> OnboardingPage(
                    icon = { OnboardingIcon(Icons.Rounded.FolderOpen) },
                    eyebrow = stringResource(R.string.onboarding_page_workspace_eyebrow),
                    title = stringResource(R.string.onboarding_page_workspace_title),
                    body = stringResource(R.string.onboarding_page_workspace_body),
                ) {
                    Spacer(modifier = Modifier.height(18.dp))
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Rounded.FolderOpen,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary
                                )
                                Spacer(modifier = Modifier.size(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.onboarding_workspace_label),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = workspaceLabel,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(onClick = { workspacePicker.launch(null) }) {
                                    Text(stringResource(R.string.onboarding_workspace_pick_folder))
                                }
                                TextButton(onClick = { showPathPicker = true }) {
                                    Text(stringResource(R.string.onboarding_workspace_pick_path))
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Rounded.Language,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary
                            )
                            Spacer(modifier = Modifier.size(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.settings_network_images),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = stringResource(R.string.onboarding_network_toggle_body),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = allowNetworkImages,
                                onCheckedChange = { allowNetworkImages = it }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(
                            Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.size(8.dp))
                        Text(
                            text = stringResource(R.string.onboarding_network_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                else -> OnboardingPage(
                    icon = { OnboardingIcon(Icons.Rounded.Shield) },
                    eyebrow = stringResource(R.string.onboarding_page_privacy_eyebrow),
                    title = stringResource(R.string.onboarding_page_privacy_title),
                    body = stringResource(R.string.onboarding_page_privacy_body),
                ) {
                    Spacer(modifier = Modifier.height(18.dp))
                    PrivacyCard()
                    Spacer(modifier = Modifier.height(12.dp))
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = stringResource(R.string.onboarding_recovery_title),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = stringResource(R.string.onboarding_recovery_body),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = recoveryCode,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                            Row {
                                TextButton(onClick = {
                                    clipboard.setText(AnnotatedString(recoveryCode))
                                }) {
                                    Icon(
                                        Icons.Rounded.ContentCopy,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.size(4.dp))
                                    Text(stringResource(R.string.onboarding_recovery_copy))
                                }
                                TextButton(onClick = {
                                    recoveryCode = EncryptedDocumentStore.newRecoveryCode()
                                }) {
                                    Icon(
                                        Icons.Rounded.Refresh,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.size(4.dp))
                                    Text(stringResource(R.string.onboarding_recovery_regenerate))
                                }
                            }
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (pagerState.currentPage > 0) {
                TextButton(
                    onClick = {
                        scope.launch {
                            pagerState.animateScrollToPage(pagerState.currentPage - 1)
                        }
                    },
                    enabled = !state.isSaving
                ) {
                    Text(stringResource(R.string.onboarding_previous))
                }
            }
            Spacer(modifier = Modifier.weight(1f))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(4) { index ->
                    Box(
                        modifier = Modifier
                            .size(if (pagerState.currentPage == index) 9.dp else 6.dp)
                            .background(
                                color = if (pagerState.currentPage == index) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant
                                },
                                shape = CircleShape
                            )
                    )
                }
            }
            Spacer(modifier = Modifier.weight(1f))
            if (pagerState.currentPage < 3) {
                Button(
                    onClick = {
                        scope.launch {
                            pagerState.animateScrollToPage(pagerState.currentPage + 1)
                        }
                    },
                    enabled = !state.isSaving
                ) {
                    Text(stringResource(R.string.onboarding_next))
                }
            } else {
                Button(
                    onClick = {
                        workspaceUri?.let {
                            viewModel.complete(
                                treeUri = Uri.parse(it),
                                allowNetworkImages = allowNetworkImages,
                                fileAccessPreference = accessPreference,
                                recoveryCode = recoveryCode,
                                onComplete = onComplete
                            )
                        }
                    },
                    enabled = workspaceUri != null && !state.isSaving
                ) {
                    if (state.isSaving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Text(stringResource(R.string.onboarding_finish))
                    }
                }
            }
        }
        if (state.error) {
            Text(
                text = stringResource(R.string.onboarding_error),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
    }

    if (showPathPicker) {
        PathPickerDialog(
            mode = PathPickerMode.Folder,
            preference = accessPreference,
            onDismiss = { showPathPicker = false },
            onSelect = { path ->
                workspaceUri = Uri.fromFile(File(path)).toString()
                showPathPicker = false
            }
        )
    }
}

@Composable
private fun AccessOptionCard(
    title: String,
    subtitle: String,
    granted: Boolean,
    actionLabel: String,
    onAction: () -> Unit,
    busy: Boolean = false,
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (granted) {
                        Icons.Rounded.CheckCircle
                    } else {
                        Icons.Rounded.Security
                    },
                    contentDescription = null,
                    tint = if (granted) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.secondary
                    }
                )
                Spacer(modifier = Modifier.size(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedButton(onClick = onAction, enabled = !busy) {
                if (busy) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                } else {
                    Text(actionLabel)
                }
            }
        }
    }
}

@Composable
private fun PrivacyCard() {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Rounded.Shield,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer
                )
                Spacer(modifier = Modifier.size(8.dp))
                Text(
                    text = stringResource(R.string.onboarding_privacy_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.onboarding_privacy_body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
        }
    }
}

@Composable
private fun OnboardingPage(
    icon: @Composable () -> Unit,
    eyebrow: String,
    title: String,
    body: String,
    content: @Composable () -> Unit = {},
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        icon()
        Spacer(modifier = Modifier.height(24.dp))
        Text(
            text = eyebrow,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = body,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
        content()
    }
}

@Composable
private fun OnboardingIcon(icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier.size(104.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(48.dp)
            )
        }
    }
}
