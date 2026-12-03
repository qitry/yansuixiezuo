package com.yansui.writer.ui.screens

import android.app.Application
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatAlignLeft
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.Article
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FormatAlignJustify
import androidx.compose.material.icons.rounded.FormatLineSpacing
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.FormatSize
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.yansui.writer.R
import com.yansui.writer.data.AppThemeModePreference
import com.yansui.writer.data.CodeFontPreference
import com.yansui.writer.data.CustomFontSlot
import com.yansui.writer.data.CustomFontStore
import com.yansui.writer.data.ReaderThemePreference
import com.yansui.writer.data.ReadingFontPreference
import com.yansui.writer.data.TextAlignmentPreference
import com.yansui.writer.data.UserPreferences
import com.yansui.writer.ui.expressive.ActionRow
import com.yansui.writer.ui.expressive.CollapsingLargeTopBar
import com.yansui.writer.ui.expressive.ControlSettingsRow
import com.yansui.writer.ui.expressive.ExternalLinkRow
import com.yansui.writer.ui.expressive.GroupOuterRadius
import com.yansui.writer.ui.expressive.PickerSettingsRow
import com.yansui.writer.ui.expressive.SectionHeader
import com.yansui.writer.ui.expressive.SegmentPosition
import com.yansui.writer.ui.expressive.SegmentedGroup
import com.yansui.writer.ui.expressive.SliderSettingsRow
import com.yansui.writer.ui.expressive.SwitchSettingsRow
import com.yansui.writer.ui.expressive.rememberAppVersionLabel
import com.yansui.writer.ui.expressive.rememberExpressiveScrollBehavior
import com.yansui.writer.file.tryTakePersistablePermission
import com.yansui.writer.ui.theme.resolveCodeFontFamily
import com.yansui.writer.ui.theme.resolveReadingFontFamily
import java.util.Locale
import kotlin.math.abs

private const val GITHUB_REPO_URL = "https://github.com/qitry/yansuixiezuo"

/** Some document pickers report a font as a stream rather than a font MIME type. */
private val FONT_MIME_TYPES = arrayOf(
    "font/ttf",
    "font/otf",
    "application/x-font-ttf",
    "application/x-font-opentype",
    "application/octet-stream",
    "*/*"
)

// ── Reader preview ─────────────────────────────────────────────────────────────

@Composable
private fun ReaderPreviewCard(
    preferences: UserPreferences,
    fontSizeSp: Float,
    lineHeight: Float
) {
    val context = LocalContext.current
    val isSystemDark = isSystemInDarkTheme()
    val haptics = LocalHapticFeedback.current

    val (lightReaderColors, darkReaderColors) = resolveReaderColors(
        readerLightTheme = preferences.readerLightTheme,
        readerDarkTheme = preferences.readerDarkTheme
    )
    val isBaseDark = when (preferences.appThemeMode) {
        AppThemeModePreference.System -> isSystemDark
        AppThemeModePreference.Light -> false
        AppThemeModePreference.Dark -> true
    }
    var previewDark by rememberSaveable(isBaseDark) { mutableStateOf(isBaseDark) }
    val colors = if (previewDark) darkReaderColors else lightReaderColors

    val surfaceColor by animateColorAsState(colors.surface, label = "previewSurface")
    val contentColor by animateColorAsState(colors.content, label = "previewContent")
    val mutedColor by animateColorAsState(colors.muted, label = "previewMuted")
    val tonalColor by animateColorAsState(colors.tonalContainer, label = "previewTonal")

    val readingFontVersion = remember(preferences.customReadingFontName) {
        CustomFontStore.fontFile(context, CustomFontSlot.Reading).lastModified()
    }
    val codeFontVersion = remember(preferences.customCodeFontName) {
        CustomFontStore.fontFile(context, CustomFontSlot.Code).lastModified()
    }
    val readingFamily = remember(
        preferences.readingFont,
        preferences.customReadingFontName,
        readingFontVersion
    ) {
        resolveReadingFontFamily(context, preferences.readingFont)
    }
    val codeFamily = remember(
        preferences.codeFont,
        preferences.customCodeFontName,
        codeFontVersion
    ) {
        resolveCodeFontFamily(context, preferences.codeFont)
    }
    val textAlign = when (preferences.textAlignment) {
        TextAlignmentPreference.Left -> TextAlign.Start
        TextAlignmentPreference.Justified -> TextAlign.Justify
    }

    val readingFontLabel = stringResource(preferences.readingFont.displayLabel())
    val codeFontLabel = stringResource(preferences.codeFont.displayLabel())

    Surface(
        shape = RoundedCornerShape(GroupOuterRadius),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.settings_preview),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = stringResource(
                            R.string.settings_preview_meta,
                            fontSizeSp.toInt(),
                            String.format(Locale.US, "%.1f", lineHeight)
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    onClick = {
                        haptics.performHapticFeedback(
                            if (previewDark) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn
                        )
                        previewDark = !previewDark
                    },
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = if (previewDark) Icons.Rounded.DarkMode else Icons.Rounded.LightMode,
                            contentDescription = stringResource(R.string.settings_preview_toggle),
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = stringResource(
                                if (previewDark) R.string.reader_theme_dark else R.string.reader_theme_light
                            ),
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = surfaceColor,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = stringResource(R.string.settings_preview_body_label),
                        style = MaterialTheme.typography.labelSmall,
                        color = mutedColor
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.settings_preview_heading),
                        fontFamily = readingFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = (fontSizeSp * 1.3f).sp,
                        lineHeight = (fontSizeSp * 1.3f * lineHeight).sp,
                        color = contentColor
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.settings_preview_body),
                        fontFamily = readingFamily,
                        fontSize = fontSizeSp.sp,
                        lineHeight = (fontSizeSp * lineHeight).sp,
                        textAlign = textAlign,
                        color = contentColor,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Surface(
                        color = tonalColor,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = stringResource(R.string.settings_preview_code),
                            fontFamily = codeFamily,
                            fontSize = (fontSizeSp * 0.85f).sp,
                            lineHeight = (fontSizeSp * 0.85f * lineHeight).sp,
                            color = contentColor,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(
                                R.string.settings_preview_fonts,
                                readingFontLabel,
                                codeFontLabel
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = mutedColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

// ── Main screen ────────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenAbout: () -> Unit = {},
    onOpenAcknowledgements: () -> Unit = {},
    onOpenPermissions: () -> Unit = {},
    onOpenPrivacy: () -> Unit = {},
    onOpenCrashLog: () -> Unit = {},
    viewModel: SettingsViewModel = viewModel(
        factory = SettingsViewModel.factory(
            application = LocalContext.current.applicationContext as Application
        )
    )
) {
    val context = LocalContext.current
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val customFontState by viewModel.customFontState.collectAsStateWithLifecycle()
    val readingFontPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.importCustomFont(CustomFontSlot.Reading, uri)
    }
    val codeFontPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.importCustomFont(CustomFontSlot.Code, uri)
    }
    val workspacePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            context.contentResolver.tryTakePersistablePermission(
                uri,
                android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
            viewModel.setWorkspace(uri)
        }
    }
    val versionLabel = rememberAppVersionLabel(
        prefix = stringResource(R.string.settings_version_prefix),
        unknown = stringResource(R.string.settings_version_unknown)
    )
    val workspaceLabel = preferences.workspaceTreeUri?.let { raw ->
        runCatching {
            Uri.decode(Uri.parse(raw).lastPathSegment.orEmpty())
        }.getOrNull()?.takeIf { it.isNotBlank() }
    } ?: stringResource(R.string.workspace_not_set)

    var fontSizeDraft by rememberSaveable(preferences.fontSizeSp) {
        mutableFloatStateOf(preferences.fontSizeSp)
    }
    var lineHeightDraft by rememberSaveable(preferences.lineHeight) {
        mutableFloatStateOf(preferences.lineHeight)
    }
    var showWorkspacePathPicker by rememberSaveable { mutableStateOf(false) }

    val scrollBehavior = rememberExpressiveScrollBehavior()

    Scaffold(
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        topBar = {
            CollapsingLargeTopBar(
                title = stringResource(R.string.settings_title),
                scrollBehavior = scrollBehavior,
                onNavigateBack = onNavigateBack,
                navigateBackDescription = stringResource(R.string.action_back)
            )
        }
    ) { paddingValues: PaddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // ── Reading and interface ──────────────────────────────────
            Column {
                SectionHeader(stringResource(R.string.settings_section_reader))

                SegmentedGroup {
                    ControlSettingsRow(
                        position = SegmentPosition.Single,
                        icon = Icons.Rounded.Palette,
                        title = stringResource(R.string.settings_app_theme),
                        subtitle = stringResource(R.string.settings_app_theme_subtitle)
                    ) {
                        AppThemeModePreferenceControl(
                            selected = preferences.appThemeMode,
                            onSelect = viewModel::setAppThemeMode
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                ReaderPreviewCard(
                    preferences = preferences,
                    fontSizeSp = fontSizeDraft,
                    lineHeight = lineHeightDraft
                )
                Spacer(modifier = Modifier.height(10.dp))

                // The picker rows take a plain label lambda, so every option's string is
                // resolved here rather than inside the row.
                val lightThemeOptions = listOf(
                    ReaderThemePreference.Light,
                    ReaderThemePreference.Sepia
                )
                val darkThemeOptions = listOf(
                    ReaderThemePreference.Dark,
                    ReaderThemePreference.Amoled
                )
                val readingFontOptions = listOf(
                    ReadingFontPreference.LxgwWenkai,
                    ReadingFontPreference.HarmonyOS,
                    ReadingFontPreference.Custom
                )
                val codeFontOptions = listOf(
                    CodeFontPreference.OpenMonoMedium,
                    CodeFontPreference.OpenMonoKinkyMedium,
                    CodeFontPreference.JetBrainsMono,
                    CodeFontPreference.SystemMono,
                    CodeFontPreference.Custom
                )
                val lightThemeLabels = optionLabels(lightThemeOptions) { it.displayLabel() }
                val darkThemeLabels = optionLabels(darkThemeOptions) { it.displayLabel() }
                val readingFontLabels = optionLabels(readingFontOptions) { it.displayLabel() }
                val codeFontLabels = optionLabels(codeFontOptions) { it.displayLabel() }
                val selectedDescription = stringResource(R.string.settings_selected)

                SegmentedGroup {
                    PickerSettingsRow(
                        position = SegmentPosition.First,
                        icon = Icons.Rounded.LightMode,
                        title = stringResource(R.string.settings_reader_light_theme),
                        subtitle = stringResource(R.string.settings_reader_light_theme_subtitle),
                        options = lightThemeOptions,
                        optionLabel = lightThemeLabels,
                        selected = preferences.readerLightTheme,
                        selectedDescription = selectedDescription,
                        onSelect = viewModel::setReaderLightTheme
                    )
                    PickerSettingsRow(
                        position = SegmentPosition.Last,
                        icon = Icons.Rounded.DarkMode,
                        title = stringResource(R.string.settings_reader_dark_theme),
                        subtitle = stringResource(R.string.settings_reader_dark_theme_subtitle),
                        options = darkThemeOptions,
                        optionLabel = darkThemeLabels,
                        selected = preferences.readerDarkTheme,
                        selectedDescription = selectedDescription,
                        onSelect = viewModel::setReaderDarkTheme
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))
                SegmentedGroup {
                    PickerSettingsRow(
                        position = SegmentPosition.First,
                        icon = Icons.Rounded.TextFields,
                        title = stringResource(R.string.settings_reading_font),
                        subtitle = stringResource(R.string.settings_reading_font_subtitle),
                        options = readingFontOptions,
                        optionLabel = readingFontLabels,
                        selected = preferences.readingFont,
                        selectedDescription = selectedDescription,
                        onSelect = viewModel::setReadingFont
                    )
                    CustomFontRow(
                        position = SegmentPosition.Middle,
                        icon = Icons.Rounded.UploadFile,
                        title = stringResource(R.string.settings_custom_font_reading),
                        fontName = preferences.customReadingFontName,
                        isImporting = customFontState.importingSlot == CustomFontSlot.Reading,
                        onPick = { readingFontPicker.launch(FONT_MIME_TYPES) },
                        onClear = { viewModel.clearCustomFont(CustomFontSlot.Reading) }
                    )
                    PickerSettingsRow(
                        position = SegmentPosition.Middle,
                        icon = Icons.Rounded.Code,
                        title = stringResource(R.string.settings_code_font),
                        subtitle = stringResource(R.string.settings_code_font_subtitle),
                        options = codeFontOptions,
                        optionLabel = codeFontLabels,
                        selected = preferences.codeFont,
                        selectedDescription = selectedDescription,
                        onSelect = viewModel::setCodeFont
                    )
                    CustomFontRow(
                        position = SegmentPosition.Last,
                        icon = Icons.Rounded.UploadFile,
                        title = stringResource(R.string.settings_custom_font_code),
                        fontName = preferences.customCodeFontName,
                        isImporting = customFontState.importingSlot == CustomFontSlot.Code,
                        onPick = { codeFontPicker.launch(FONT_MIME_TYPES) },
                        onClear = { viewModel.clearCustomFont(CustomFontSlot.Code) }
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))
                SegmentedGroup {
                    SliderSettingsRow(
                        position = SegmentPosition.First,
                        icon = Icons.Rounded.FormatSize,
                        title = stringResource(R.string.settings_font_size),
                        valueLabel = stringResource(
                            R.string.settings_font_size_value,
                            fontSizeDraft.toInt()
                        ),
                        value = fontSizeDraft,
                        onValueChange = { fontSizeDraft = it },
                        onValueChangeFinished = {
                            if (abs(fontSizeDraft - preferences.fontSizeSp) > 0.01f) {
                                viewModel.setFontSize(fontSizeDraft)
                            }
                        },
                        valueRange = 12f..24f,
                        steps = 11
                    )
                    SliderSettingsRow(
                        position = SegmentPosition.Middle,
                        icon = Icons.Rounded.FormatLineSpacing,
                        title = stringResource(R.string.settings_line_height),
                        valueLabel = stringResource(
                            R.string.settings_line_height_value,
                            String.format(Locale.US, "%.1f", lineHeightDraft)
                        ),
                        value = lineHeightDraft,
                        onValueChange = { lineHeightDraft = it },
                        onValueChangeFinished = {
                            if (abs(lineHeightDraft - preferences.lineHeight) > 0.01f) {
                                viewModel.setLineHeight(lineHeightDraft)
                            }
                        },
                        valueRange = 1.2f..2.0f,
                        steps = 7
                    )
                    ControlSettingsRow(
                        position = SegmentPosition.Last,
                        icon = Icons.AutoMirrored.Rounded.FormatAlignLeft,
                        title = stringResource(R.string.settings_text_alignment),
                        subtitle = stringResource(R.string.settings_text_alignment_subtitle)
                    ) {
                        AlignmentPreference(
                            selected = preferences.textAlignment,
                            onSelect = viewModel::setTextAlignment
                        )
                    }
                }

                customFontState.messageRes?.let { messageRes ->
                    val message = customFontState.messageArg?.let {
                        stringResource(messageRes, it)
                    } ?: stringResource(messageRes)
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(start = 4.dp, top = 8.dp)
                    )
                }
            }

            // ── Files and permissions ─────────────────────────────────
            Column {
                SectionHeader(stringResource(R.string.settings_section_files))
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
                    SwitchSettingsRow(
                        position = SegmentPosition.Middle,
                        icon = Icons.Rounded.Language,
                        title = stringResource(R.string.settings_network_images),
                        subtitle = stringResource(R.string.settings_network_images_subtitle),
                        checked = preferences.allowNetworkImages,
                        onCheckedChange = viewModel::setAllowNetworkImages
                    )
                    ActionRow(
                        position = SegmentPosition.Middle,
                        title = stringResource(R.string.settings_privacy),
                        subtitle = stringResource(R.string.settings_privacy_subtitle),
                        icon = Icons.Rounded.Security,
                        onClick = onOpenPrivacy
                    )
                    ActionRow(
                        position = SegmentPosition.Last,
                        title = stringResource(R.string.settings_permissions),
                        subtitle = stringResource(R.string.settings_permissions_subtitle),
                        icon = Icons.Rounded.Security,
                        onClick = onOpenPermissions
                    )
                }
            }

            // ── About ──────────────────────────────────────────────────
            Column {
                SectionHeader(stringResource(R.string.settings_section_about))
                SegmentedGroup {
                    ActionRow(
                        position = SegmentPosition.First,
                        title = stringResource(R.string.settings_about_app),
                        subtitle = versionLabel,
                        icon = Icons.AutoMirrored.Rounded.MenuBook,
                        onClick = onOpenAbout
                    )
                    ActionRow(
                        position = SegmentPosition.Middle,
                        title = stringResource(R.string.settings_acknowledgements),
                        subtitle = stringResource(R.string.settings_acknowledgements_subtitle),
                        icon = Icons.Rounded.Article,
                        onClick = onOpenAcknowledgements
                    )
                    ActionRow(
                        position = SegmentPosition.Middle,
                        title = stringResource(R.string.crash_log_title),
                        subtitle = stringResource(R.string.settings_crash_log_subtitle),
                        icon = Icons.Rounded.BugReport,
                        onClick = onOpenCrashLog
                    )
                    ExternalLinkRow(
                        position = SegmentPosition.Last,
                        label = stringResource(R.string.settings_github),
                        url = GITHUB_REPO_URL,
                        icon = Icons.Rounded.Code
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

// ── Preference controls ────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppThemeModePreferenceControl(
    selected: AppThemeModePreference,
    onSelect: (AppThemeModePreference) -> Unit
) {
    val haptics = LocalHapticFeedback.current
    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        SegmentedButton(
            shape = SegmentedButtonDefaults.itemShape(index = 0, count = 3),
            onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                onSelect(AppThemeModePreference.System)
            },
            selected = selected == AppThemeModePreference.System,
            icon = { Icon(Icons.Rounded.BrightnessAuto, contentDescription = null) }
        ) {
            Text(stringResource(R.string.theme_mode_system))
        }
        SegmentedButton(
            shape = SegmentedButtonDefaults.itemShape(index = 1, count = 3),
            onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                onSelect(AppThemeModePreference.Light)
            },
            selected = selected == AppThemeModePreference.Light,
            icon = { Icon(Icons.Rounded.LightMode, contentDescription = null) }
        ) {
            Text(stringResource(R.string.theme_mode_light))
        }
        SegmentedButton(
            shape = SegmentedButtonDefaults.itemShape(index = 2, count = 3),
            onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                onSelect(AppThemeModePreference.Dark)
            },
            selected = selected == AppThemeModePreference.Dark,
            icon = { Icon(Icons.Rounded.DarkMode, contentDescription = null) }
        ) {
            Text(stringResource(R.string.theme_mode_dark))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AlignmentPreference(
    selected: TextAlignmentPreference,
    onSelect: (TextAlignmentPreference) -> Unit
) {
    val haptics = LocalHapticFeedback.current
    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        SegmentedButton(
            shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
            onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                onSelect(TextAlignmentPreference.Left)
            },
            selected = selected == TextAlignmentPreference.Left,
            icon = {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.FormatAlignLeft,
                    contentDescription = null
                )
            }
        ) {
            Text(stringResource(R.string.alignment_left))
        }
        SegmentedButton(
            shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
            onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                onSelect(TextAlignmentPreference.Justified)
            },
            selected = selected == TextAlignmentPreference.Justified,
            icon = {
                Icon(
                    imageVector = Icons.Rounded.FormatAlignJustify,
                    contentDescription = null
                )
            }
        ) {
            Text(stringResource(R.string.alignment_justified))
        }
    }
}

// ── Display label helpers ──────────────────────────────────────────────────────

/**
 * Resolves every option's label once, up front.
 *
 * [PickerSettingsRow] takes a plain `(T) -> String` rather than a composable one — it calls the
 * lambda again from inside the option sheet, where a composable label would recompose per row —
 * so [stringResource] cannot be called from the lambda itself and has to happen out here.
 */
@Composable
private fun <T> optionLabels(options: List<T>, label: (T) -> Int): (T) -> String {
    val resolved = options.map { stringResource(label(it)) }
    val byOption = options.zip(resolved).toMap()
    return { byOption.getValue(it) }
}

@StringRes
private fun ReaderThemePreference.displayLabel(): Int = when (this) {
    ReaderThemePreference.Light -> R.string.reader_theme_light
    ReaderThemePreference.Dark -> R.string.reader_theme_dark
    ReaderThemePreference.Amoled -> R.string.reader_theme_amoled
    ReaderThemePreference.Sepia -> R.string.reader_theme_sepia
}

@StringRes
private fun ReadingFontPreference.displayLabel(): Int = when (this) {
    ReadingFontPreference.LxgwWenkai -> R.string.reading_font_lxgw_wenkai
    ReadingFontPreference.HarmonyOS -> R.string.reading_font_harmonyos
    ReadingFontPreference.Custom -> R.string.reading_font_custom
}

@StringRes
private fun CodeFontPreference.displayLabel(): Int = when (this) {
    CodeFontPreference.OpenMonoMedium -> R.string.code_font_openmono_medium
    CodeFontPreference.OpenMonoKinkyMedium -> R.string.code_font_openmono_kinky_medium
    CodeFontPreference.JetBrainsMono -> R.string.code_font_jetbrains_mono
    CodeFontPreference.SystemMono -> R.string.code_font_system_mono
    CodeFontPreference.Custom -> R.string.code_font_custom
}



/**
 * The import/clear affordance for one custom font slot.
 *
 * The picker is launched by the caller, because an `ActivityResultLauncher` has to be created in
 * a composable scope and this row only knows what to do with the result. Importing selects the
 * custom option in the view model, so this row never has to decide that itself.
 */
@Composable
private fun CustomFontRow(
    position: SegmentPosition,
    icon: ImageVector,
    title: String,
    fontName: String?,
    isImporting: Boolean,
    onPick: () -> Unit,
    onClear: () -> Unit
) {
    val subtitle = if (fontName != null) {
        stringResource(R.string.settings_custom_font_current, fontName)
    } else {
        stringResource(R.string.settings_custom_font_none)
    }
    ControlSettingsRow(
        position = position,
        icon = icon,
        title = title,
        subtitle = subtitle
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(onClick = onPick, enabled = !isImporting) {
                if (isImporting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.UploadFile,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (fontName == null) {
                        stringResource(R.string.settings_custom_font_pick)
                    } else {
                        stringResource(R.string.settings_custom_font_replace)
                    }
                )
            }
            if (fontName != null) {
                TextButton(onClick = onClear, enabled = !isImporting) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.settings_custom_font_clear))
                }
            }
        }
    }
}
