# 燕随写作

一款本地优先的 Markdown 阅读与写作应用。基于 [MarkReader](https://github.com/usamaiqb/mark-reader) 改造，保留其渲染器和隐私设计，加入中文界面、中文写作字体和增强编辑器。

官网：<https://qitry.github.io/yansuixiezuo/>  
下载：[GitHub Releases](https://github.com/qitry/yansuixiezuo/releases)

无广告、无追踪、无账号。默认不发起网络请求；网络图片可在设置中手动开启。文件只在设备上读取。

## 功能

### 阅读

- Markdown 渲染，样式参考 VS Code Markdown 预览，支持表格、任务列表和围栏代码块
- LaTeX 数学公式（KaTeX）与 Mermaid 图表
- YAML front matter 表格展示
- 代码块与源码文件语法高亮
- 渲染视图与原文视图切换
- 全文搜索与目录跳转
- 导出 PDF / HTML，或分享源文本

### 写作

- 内置 CodeMirror 6 编辑器，支持 Markdown 语法高亮
- 围栏代码块按语言高亮（JavaScript/TypeScript、Python、Java、Kotlin、C/C++、HTML/CSS、JSON、YAML、SQL、Rust、Go、PHP、Shell、Ruby 等）
- 编辑时在图片 Markdown 原文下方直接渲染图片，原文仍可编辑
- 格式工具栏：粗体、斜体、删除线、标题、列表、引用、代码、链接、分隔线
- 保存与另存为
- 编辑 / 预览双标签页

### 字体

- 阅读字体：霞鹜文楷、鸿蒙黑体、自定义字体
- 代码字体：JetBrains Mono、系统等宽、自定义字体
- 自定义字体支持从系统文件选择器导入 TTF/OTF，导入后同时应用于阅读器、预览和编辑器

### 应用

- 从任意文件管理器打开文件，或通过分享动作导入
- 阅读主题：浅色、深色、AMOLED、护眼
- Material You 动态取色，以及浅色 / 深色 / 跟随系统主题
- 完全本地运行，文件不会离开设备

## 环境要求

- Android 7.0（Nougat）或更高版本

## 构建

需要 JDK 21 和 Android SDK（API 36）。

```bash
./gradlew assembleDebug
```

APK 输出到 `app/build/outputs/apk/debug/`。

本仓库的日常构建走 GitHub Actions：推送 `main` 或手动运行 **Build APK** workflow，构建完成后下载 `yansui-writer-debug` artifact。

## 与上游的关系

- 上游：https://github.com/usamaiqb/mark-reader
- 本仓库：https://github.com/qitry/yansuixiezuo

渲染器（`app/src/main/assets/renderer/`）来自上游桌面版 MarkReader，尽量保持原样；本项目改动集中在中文界面、字体、CodeMirror 编辑器、图片预览和包名。

## 第三方组件

- [CodeMirror](https://codemirror.net/) - 编辑器与语法高亮
- [markdown-it](https://github.com/markdown-it/markdown-it) - Markdown 渲染
- [highlight.js](https://github.com/highlightjs/highlight.js) - 语法高亮
- [KaTeX](https://github.com/KaTeX/KaTeX) - 数学公式
- [Mermaid](https://github.com/mermaid-js/mermaid) - 图表
- [DOMPurify](https://github.com/cure53/DOMPurify) - HTML 清理
- [yaml](https://github.com/eemeli/yaml) - Front matter
- [Visual Studio Code](https://github.com/microsoft/vscode) - Markdown 预览样式
- [霞鹜文楷](https://github.com/lxgw/LxgwWenKai) - 内置阅读字体
- [HarmonyOS Sans](https://developer.harmonyos.com/) - 内置阅读字体
- [JetBrains Mono](https://github.com/JetBrains/JetBrainsMono) - 内置代码字体

完整许可说明见 [licenses/THIRD_PARTY_LICENSES.md](licenses/THIRD_PARTY_LICENSES.md)。

## 许可证

[GNU General Public License v3.0](LICENSE)。隐私说明见 [PRIVACY_POLICY.md](PRIVACY_POLICY.md)。
