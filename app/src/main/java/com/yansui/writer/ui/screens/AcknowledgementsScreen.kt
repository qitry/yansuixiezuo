package com.yansui.writer.ui.screens

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.yansui.writer.R
import com.yansui.writer.ui.expressive.CollapsingLargeTopBar
import com.yansui.writer.ui.expressive.ExternalLinkRow
import com.yansui.writer.ui.expressive.SectionHeader
import com.yansui.writer.ui.expressive.SegmentPosition
import com.yansui.writer.ui.expressive.SegmentedGroup
import com.yansui.writer.ui.expressive.rememberExpressiveScrollBehavior

private data class Acknowledgement(
    val name: String,
    val description: String,
    val license: String,
    val url: String,
)

private val ownProject = Acknowledgement(
    name = "燕随写作（本应用）",
    description = "本地优先的 Markdown 阅读与写作应用。源码、构建脚本与完整许可见仓库。",
    license = "GNU General Public License v3.0",
    url = "https://github.com/qitry/yansuixiezuo",
)

private val acknowledgements = listOf(
    Acknowledgement(
        name = "MarkReader",
        description = "燕随写作的上游项目与渲染器来源",
        license = "GPL-3.0",
        url = "https://github.com/usamaiqb/mark-reader",
    ),
    Acknowledgement(
        name = "霞鹜文楷 / LXGW WenKai",
        description = "内置中文阅读字体",
        license = "SIL Open Font License 1.1",
        url = "https://github.com/lxgw/LxgwWenKai",
    ),
    Acknowledgement(
        name = "HarmonyOS Sans SC",
        description = "内置中文阅读字体",
        license = "HarmonyOS Sans Fonts License",
        url = "https://developer.harmonyos.com/",
    ),
    Acknowledgement(
        name = "OpenMono",
        description = "内置代码字体（OpenMono Medium / OpenMonoKinky Medium）",
        license = "SIL Open Font License 1.1",
        url = "https://github.com/anomalyco/openmono",
    ),
    Acknowledgement(
        name = "JetBrains Mono",
        description = "内置代码字体",
        license = "SIL Open Font License 1.1",
        url = "https://github.com/JetBrains/JetBrainsMono",
    ),
    Acknowledgement(
        name = "CodeMirror",
        description = "编辑器、Markdown 高亮与代码块高亮",
        license = "MIT",
        url = "https://codemirror.net/",
    ),
    Acknowledgement(
        name = "markdown-it",
        description = "Markdown 渲染",
        license = "MIT",
        url = "https://github.com/markdown-it/markdown-it",
    ),
    Acknowledgement(
        name = "highlight.js",
        description = "代码语法高亮",
        license = "BSD-3-Clause",
        url = "https://github.com/highlightjs/highlight.js",
    ),
    Acknowledgement(
        name = "KaTeX",
        description = "数学公式渲染",
        license = "MIT",
        url = "https://github.com/KaTeX/KaTeX",
    ),
    Acknowledgement(
        name = "Mermaid",
        description = "图表渲染",
        license = "MIT",
        url = "https://github.com/mermaid-js/mermaid",
    ),
    Acknowledgement(
        name = "DOMPurify",
        description = "HTML 清理",
        license = "Apache-2.0 / MPL-2.0",
        url = "https://github.com/cure53/DOMPurify",
    ),
    Acknowledgement(
        name = "yaml",
        description = "YAML front matter 解析",
        license = "ISC",
        url = "https://github.com/eemeli/yaml",
    ),
    Acknowledgement(
        name = "Visual Studio Code",
        description = "Markdown 预览样式与渲染器来源",
        license = "MIT",
        url = "https://github.com/microsoft/vscode",
    ),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AcknowledgementsScreen(
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scrollBehavior = rememberExpressiveScrollBehavior()
    Scaffold(
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        topBar = {
            CollapsingLargeTopBar(
                title = stringResource(R.string.acknowledgements_title),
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
                    text = stringResource(R.string.acknowledgements_intro),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)
                )
            }
            item {
                SectionHeader(
                    title = stringResource(R.string.acknowledgements_own_section),
                    modifier = Modifier.padding(top = 12.dp)
                )
                SegmentedGroup {
                    ExternalLinkRow(
                        position = SegmentPosition.Single,
                        label = ownProject.name,
                        url = ownProject.url,
                        icon = Icons.AutoMirrored.Rounded.MenuBook,
                        subtitle = "${ownProject.license} · ${ownProject.description}"
                    )
                }
            }
            item {
                SectionHeader(
                    title = stringResource(R.string.acknowledgements_third_party_section),
                    modifier = Modifier.padding(top = 20.dp)
                )
                SegmentedGroup {
                    acknowledgements.forEachIndexed { index, item ->
                        ExternalLinkRow(
                            position = when {
                                acknowledgements.size == 1 -> SegmentPosition.Single
                                index == 0 -> SegmentPosition.First
                                index == acknowledgements.lastIndex -> SegmentPosition.Last
                                else -> SegmentPosition.Middle
                            },
                            label = item.name,
                            url = item.url,
                            icon = Icons.Rounded.Code,
                            subtitle = "${item.license} · ${item.description}"
                        )
                    }
                }
            }
            item {
                SectionHeader(
                    title = stringResource(R.string.acknowledgements_licenses_section),
                    modifier = Modifier.padding(top = 20.dp)
                )
                SegmentedGroup {
                    ExternalLinkRow(
                        position = SegmentPosition.Single,
                        label = stringResource(R.string.acknowledgements_full_licenses),
                        url = "https://github.com/qitry/yansuixiezuo/blob/main/licenses/THIRD_PARTY_LICENSES.md",
                        icon = Icons.Rounded.Code,
                        subtitle = stringResource(R.string.acknowledgements_full_licenses_subtitle)
                    )
                }
            }
        }
    }
}
