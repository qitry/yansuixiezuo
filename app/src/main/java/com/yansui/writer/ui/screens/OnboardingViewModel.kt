package com.yansui.writer.ui.screens

import android.app.Application
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.yansui.writer.data.FileAccessPreference
import com.yansui.writer.data.PreferencesRepository
import com.yansui.writer.file.FileAccessManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class OnboardingUiState(
    val isSaving: Boolean = false,
    val error: Boolean = false,
)

class OnboardingViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = PreferencesRepository.getInstance(application)

    private val _state = MutableStateFlow(OnboardingUiState())
    val state: StateFlow<OnboardingUiState> = _state.asStateFlow()

    fun complete(
        treeUri: Uri,
        allowNetworkImages: Boolean,
        fileAccessPreference: FileAccessPreference,
        recoveryCode: String,
        onComplete: (String) -> Unit,
    ) {
        if (_state.value.isSaving) return
        _state.value = OnboardingUiState(isSaving = true)
        viewModelScope.launch {
            val demoUri = withContext(Dispatchers.IO) {
                createDemoDocument(treeUri, fileAccessPreference)
            }
            if (demoUri == null) {
                _state.value = OnboardingUiState(error = true)
                return@launch
            }
            repository.setWorkspaceTreeUri(treeUri.toString())
            repository.setFileAccessPreference(fileAccessPreference)
            repository.setAllowNetworkImages(allowNetworkImages)
            repository.setRecoveryCode(recoveryCode)
            repository.setOnboardingCompleted(true)
            repository.setHomeTourCompleted(false)
            repository.setEditorTourCompleted(false)
            repository.setCoachMarksCompleted(false)
            repository.setDemoDocumentUri(demoUri)
            _state.value = OnboardingUiState()
            onComplete(demoUri)
        }
    }

    private suspend fun createDemoDocument(
        treeUri: Uri,
        preference: FileAccessPreference,
    ): String? {
        val context = getApplication<Application>()
        if (treeUri.scheme == "file") {
            val folder = treeUri.path ?: return null
            val path = File(folder, DEMO_FILE_NAME).absolutePath
            val written = FileAccessManager.write(
                context,
                path,
                DEMO_MARKDOWN.toByteArray(Charsets.UTF_8),
                preference
            )
            return if (written) Uri.fromFile(File(path)).toString() else null
        }
        return runCatching {
            val resolver = context.contentResolver
            val rootId = DocumentsContract.getTreeDocumentId(treeUri)
            val root = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootId)
            val file = DocumentsContract.createDocument(
                resolver,
                root,
                "text/markdown",
                DEMO_FILE_NAME
            ) ?: return@runCatching null
            resolver.openOutputStream(file)?.use { output ->
                output.write(DEMO_MARKDOWN.toByteArray(Charsets.UTF_8))
            } ?: return@runCatching null
            file.toString()
        }.getOrNull()
    }

    companion object {
        private const val DEMO_FILE_NAME = "燕随写作演示.md"

        private const val DEMO_MARKDOWN = """# 欢迎使用燕随写作

燕随写作是一款**本地优先**的 Markdown 阅读与写作应用。它没有账号、广告和追踪，文件默认只留在你的设备上。

> 写作，是把思绪安放下来。

## 这个应用能做什么

- 阅读 Markdown、纯文本和常见源码文件
- 用内置编辑器写作，支持 Markdown 与代码高亮
- 工作区递归列出文本文件，新建文件默认保存到工作区
- 最近打开最多保留 3 篇
- 支持浅色、深色、AMOLED 与护眼阅读主题
- 可选的网络图片、所有文件访问、Root 与 Shizuku
- 文档加密：加密后的源文件无法被普通编辑器直接打开

## 界面预览

下面是官网上的两张界面截图，通过**网络图片**加载。如果图片没有显示，请确认设置中的“加载网络图片”已经开启。

![浅色编辑界面](https://qitry.github.io/yansuixiezuo/assets/editor-light.png)

![深色编辑界面](https://qitry.github.io/yansuixiezuo/assets/editor-dark.png)

![燕随写作图标](https://qitry.github.io/yansuixiezuo/assets/logo.svg)

## 开始写作

你可以使用**粗体**、*斜体*、~~删除线~~和 `行内代码`，也可以插入[链接](https://github.com/qitry/yansuixiezuo)。

1. 在首页打开文件，或新建一个 `.md` / `.txt` 文件
2. 在扩展工具栏里插入标题、列表、代码、图片
3. 点击右上角的预览按钮查看渲染效果
4. 需要查找替换时，使用扩展工具栏里的搜索按钮

## 代码块

```kotlin
fun main() {
    val greeting = "你好，燕随写作"
    println(greeting)
}
```

行内代码、围栏代码块和源码文件都会使用等宽字体。默认代码字体是 OpenMono Medium。

## 表格

| 功能 | 状态 | 说明 |
| --- | --- | --- |
| Markdown 渲染 | 已支持 | 表格、任务列表、代码块 |
| 代码高亮 | 已支持 | 阅读器、预览与编辑器 |
| 本地优先 | 始终 | 不上传文件 |
| 文档加密 | 可选 | 密码与紧急恢复码 |

## 数学公式

行内公式：${'$'}E = mc^2${'$'}

块级公式：

${'$'}${'$'}\int_{-\infty}^{\infty} e^{-x^2} dx = \sqrt{\pi}${'$'}${'$'}

## 任务列表

- [x] 打开一篇文档
- [x] 试试编辑与预览
- [ ] 写下今天的第一句话

## 隐私守护

文件只在本机处理，没有账号、广告、分析或崩溃上报。网络请求只在加载网络图片时发生，且只请求文档中出现的图片地址。

---

现在，开始写你的第一篇文档吧。
"""

        fun factory(application: Application): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    if (modelClass.isAssignableFrom(OnboardingViewModel::class.java)) {
                        @Suppress("UNCHECKED_CAST")
                        return OnboardingViewModel(application) as T
                    }
                    throw IllegalArgumentException("Unknown ViewModel class")
                }
            }
    }
}
