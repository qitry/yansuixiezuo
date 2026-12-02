package com.yansui.writer.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Article
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.yansui.writer.R
import com.yansui.writer.ui.expressive.ActionRow
import com.yansui.writer.ui.expressive.CollapsingLargeTopBar
import com.yansui.writer.ui.expressive.ExternalLinkRow
import com.yansui.writer.ui.expressive.SectionHeader
import com.yansui.writer.ui.expressive.SegmentPosition
import com.yansui.writer.ui.expressive.SegmentedGroup
import com.yansui.writer.ui.expressive.rememberAppVersionLabel
import com.yansui.writer.ui.expressive.rememberExpressiveScrollBehavior

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutScreen(
    onNavigateBack: () -> Unit,
    onOpenAcknowledgements: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val versionLabel = rememberAppVersionLabel(
        prefix = stringResource(R.string.settings_version_prefix),
        unknown = stringResource(R.string.settings_version_unknown)
    )
    val scrollBehavior = rememberExpressiveScrollBehavior()

    Scaffold(
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        topBar = {
            CollapsingLargeTopBar(
                title = stringResource(R.string.about_title),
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
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(96.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.MenuBook,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(44.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = versionLabel,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.about_tagline),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(28.dp))
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                Column {
                    SectionHeader(stringResource(R.string.about_links))
                    SegmentedGroup {
                        ExternalLinkRow(
                            position = SegmentPosition.First,
                            label = stringResource(R.string.settings_github),
                            url = "https://github.com/qitry/yansuixiezuo",
                            icon = Icons.Rounded.Code
                        )
                        ExternalLinkRow(
                            position = SegmentPosition.Middle,
                            label = stringResource(R.string.about_website),
                            url = "https://qitry.github.io/yansuixiezuo/",
                            icon = Icons.Rounded.Language
                        )
                        ExternalLinkRow(
                            position = SegmentPosition.Last,
                            label = stringResource(R.string.about_privacy),
                            url = "https://github.com/qitry/yansuixiezuo/blob/main/PRIVACY_POLICY.md",
                            icon = Icons.Rounded.PrivacyTip
                        )
                    }
                }

                Column {
                    SectionHeader(stringResource(R.string.about_legal))
                    SegmentedGroup {
                        ActionRow(
                            position = SegmentPosition.First,
                            title = stringResource(R.string.settings_acknowledgements),
                            subtitle = stringResource(R.string.settings_acknowledgements_subtitle),
                            icon = Icons.Rounded.Article,
                            onClick = onOpenAcknowledgements
                        )
                        ActionRow(
                            position = SegmentPosition.Last,
                            title = stringResource(R.string.about_license),
                            subtitle = stringResource(R.string.about_license_subtitle),
                            icon = Icons.Rounded.Article,
                            onClick = {
                                // The license is part of the source distribution, not a
                                // separate screen; the acknowledgements page carries the
                                // third-party notices and links back to the repository.
                                onOpenAcknowledgements()
                            }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
            Text(
                text = stringResource(R.string.about_copyright),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}
