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

这是一篇内置演示文档，用来展示 Markdown 的渲染效果。

## 开始写作

你可以使用**粗体**、*斜体*、~~删除线~~和 `行内代码`，也可以插入[链接](https://github.com/qitry/yansuixiezuo)。

- 左侧是工作区
- 最近打开最多保留 3 篇
- 新建文件默认保存到工作区

> 写作，是把思绪安放下来。

## 代码

```kotlin
fun main() {
    println("你好，燕随写作")
}
```

## 表格

| 功能 | 状态 |
| --- | --- |
| Markdown 渲染 | 已支持 |
| 代码高亮 | 已支持 |
| 本地优先 | 始终 |

## 图片

在扩展工具栏中点击图片按钮，可以插入网络图片或本地图片。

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
