package com.yansui.writer.ui.screens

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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.yansui.writer.R

private data class Acknowledgement(
    val name: String,
    val description: String,
    val license: String,
    val url: String,
)

private val acknowledgements = listOf(
    Acknowledgement(
        name = "燕随写作",
        description = "本地优先的 Markdown 阅读与写作应用",
        license = "GNU General Public License v3.0",
        url = "https://github.com/qitry/yansuixiezuo/blob/main/LICENSE",
    ),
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
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AcknowledgementsScreen(
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uriHandler = LocalUriHandler.current
    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.acknowledgements_title)) },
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
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Text(
                    text = stringResource(R.string.acknowledgements_intro),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)
                )
            }
            items(acknowledgements, key = { it.name }) { item ->
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.name,
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = item.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = item.license,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { uriHandler.openUri(item.url) }) {
                                Text(stringResource(R.string.acknowledgements_view))
                            }
                        }
                    }
                }
            }
            item {
                TextButton(
                    onClick = {
                        uriHandler.openUri(
                            "https://github.com/qitry/yansuixiezuo/blob/main/licenses/THIRD_PARTY_LICENSES.md"
                        )
                    },
                    modifier = Modifier.padding(horizontal = 4.dp)
                ) {
                    Text(stringResource(R.string.acknowledgements_full_licenses))
                }
            }
        }
    }
}
