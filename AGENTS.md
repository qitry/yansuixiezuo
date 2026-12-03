# 燕随写作（YanSui Writer）项目上下文

本仓库 fork 自 [usamaiqb/mark-reader](https://github.com/usamaiqb/mark-reader)，在原 MarkReader 的阅读器基础上加入中文写作与编辑器增强。应用显示名为“燕随写作”，包名为 `com.yansui.writer`。

- 仓库：<https://github.com/qitry/yansuixiezuo>
- 官网：<https://qitry.github.io/yansuixiezuo/>
- 官网源码：`site/`（GitHub Pages，由 `.github/workflows/pages.yml` 部署）

## 技术栈

- Kotlin + Jetpack Compose（Material 3），AGP 9.2.0 / Kotlin 2.0.21 / Gradle 9.5.1
- minSdk 24，compileSdk / targetSdk 36
- 阅读与预览：本地 WebView + `assets/renderer/`（markdown-it、highlight.js、KaTeX、Mermaid、DOMPurify）
- 编辑器：本地 WebView + `assets/editor/`（CodeMirror 6，esbuild 打包）
- 偏好存储：DataStore（`yansui_writer_preferences`）
- 网络图片默认开启，可在设置中关闭；关闭后不主动发起网络请求；所有内置资源本地加载
- 应用配色固定为 Monochrome（浅色/深色同一灰阶），不再从壁纸取色；首次引导与漫游引导期间强制浅色
- 未捕获异常写入 `filesDir/crash_logs`，下次启动优先打开崩溃日志页；崩溃日志可在设置中查看/分享/清空
- 工作区支持长按多选、置顶、批量删除/加密，单文件支持重命名、分享、加密/解密
- 文档加密格式：`YSEC1` 魔数 + PBKDF2-HMAC-SHA1 派生密钥 + AES-256-GCM；密码与紧急恢复码分别包裹数据密钥
- 紧急恢复码保存在 DataStore（仅本机），首次引导第四页与“设置 → 隐私守护”可查看/复制/重新生成
- 编辑器搜索为 Compose 原生栏，通过 `setSearch`/`searchNext`/`replaceAll` 等命令驱动 CodeMirror
- 编辑器 WebView 由 `EditorHostHolder` 持有并在首页空闲时预热，离开编辑器只释放监听、不销毁页面
- 编辑器按 `DocumentFormat.editorLanguage` 切换 CodeMirror 语言模式；Markdown 模式才有标题/图片装饰，代码与配置文件不会被当成 Markdown
- 大文档不再通过 `evaluateJavascript` 传全文：`DocumentTextHandler` 在 `/__mdr_text/<token>` 提供文本，页面用 `fetch` 拉取；编辑器保存/预览用 `getTextChunk` 分块读回
- `.html` 归为 `DocumentType.Html`，阅读器与编辑器预览使用沙箱 WebView（禁用 JS、文件访问与网络）；配置文件（`.conf`/`.ini`/`.properties`/`.env` 等）归为 `properties` 语言
- 编辑器在文档超过 512K 字符时只上报 `onDirty`，不再每个防抖周期回传全文
- 文件访问可选 SAF、所有文件访问（MANAGE_EXTERNAL_STORAGE）、Root（`su`）或 Shizuku；默认仍为 SAF
- 首次三页引导 + 首页/编辑器高亮式漫游引导；完成标记分别持久化（`onboarding_completed`、`home_tour_completed`、`editor_tour_completed`）

## 关键目录

- `app/src/main/java/com/yansui/writer/ui/screens/EditorScreen.kt`：编辑器页面、格式工具栏、键盘 inset
- `app/src/main/java/com/yansui/writer/ui/screens/EditorViewModel.kt`：文档加载、保存、预览状态
- `app/src/main/java/com/yansui/writer/webview/EditorWebViewHost.kt`：编辑器 WebView、JS bridge、资源加载
- `app/src/main/java/com/yansui/writer/webview/WebViewDocumentHost.kt`：阅读器/预览共用的渲染 WebView
- `app/src/main/java/com/yansui/writer/data/CustomFontStore.kt`：自定义字体导入、校验、Compose/TextView/WebView 加载
- `app/src/main/java/com/yansui/writer/data/DocumentFolderGrants.kt`：文档与图片文件夹（SAF tree）授权映射
- `app/src/main/java/com/yansui/writer/file/StorageAccess.kt`：所有文件访问、Root/Shizuku shell、路径文件读写
- `app/src/main/java/com/yansui/writer/data/WorkspaceRepository.kt`：SAF tree 与 `file://` 路径两种工作区扫描
- `app/src/main/java/com/yansui/writer/ui/screens/CoachTourDialog.kt`：压暗 + 高亮挖孔的漫游引导
- `app/src/main/java/com/yansui/writer/ui/screens/PathPickerDialog.kt`：所有文件访问/Root/Shizuku 的路径选择器
- `app/src/main/assets/editor/`：CodeMirror 编辑器页面（`index.html`、`editor.css`、`editor.js`）
- `tools/editor/`：编辑器源码与构建脚本（`./build.sh` 重新生成 `assets/editor/`）
- `app/src/main/assets/renderer/`：阅读器渲染器（上游 vendored，修改需注意 `MANIFEST.md`）
- `app/src/main/res/font/`：内置字体（霞鹜文楷 Lite、鸿蒙 Sans SC、JetBrains Mono）

## 字体约定

- 阅读字体：鸿蒙黑体（默认）、霞鹜文楷、自定义；默认字号 14sp、行高 1.2×
- 代码字体：OpenMono Medium（默认）、OpenMonoKinky Medium、JetBrains Mono、系统等宽、自定义
- 自定义字体复制到 `filesDir/custom_fonts/{reading,code}.ttf`，不依赖 SAF 长期权限
- WebView 通过 `/__mdr_fonts/` 提供字体；自定义字体 URL 带 `?v=<lastModified>` 规避缓存
- 内置字体声明在 `android-host.html` 的 `@font-face`，与 `FontResourceHandler.BUNDLED_FONTS`、`ReaderRendererSettings` 的字体栈必须保持一致（`BundledFontsTest` 检查）

## 图片访问约定

- 相对图片：`ACTION_OPEN_DOCUMENT` 只授权单个文件，必须由用户通过“允许访问图片文件夹”授权所在目录；`DocumentFolderGrants` 持久化文档 URI -> tree URI 映射，`SafPathSpace.adoptDocument` 会先验证 tree 下能读到该文档
- 网络图片：`INTERNET` 权限用于“加载网络图片”开关，默认开启；`WebViewDocumentHost` / `EditorWebViewHost` 在开关关闭时拦截 http(s) 子资源
- `data:image/...` 始终可用；`content://` 绝对图片地址仍需对应 URI 权限；`file://` 图片经 `/__mdr_image/` 代理，仅允许应用缓存目录
- 路径工作区：`WorkspaceRepository` 用 `FileAccessManager` 递归扫描；图片可复制到文档 `assets/`，无写权限时缓存到 `cacheDir` 并由图片代理提供

## 编辑器约定

- 编辑器页面与阅读器同源（`WebViewAssetLoader`），图片走 `/__mdr/saf/<token>/...`
- Kotlin 是文件、保存状态和工具栏的权威；页面是文本、选区、撤销历史的权威
- 文本变化通过 `__yansuiBridge.onChange` 防抖回传；保存前用 `requestText` 拉取最新文本
- Markdown 高亮、代码块高亮、图片 widget 均在 `assets/editor/editor.js` 内实现
- 图片 widget 显示在图片语法行下方，源码保持可编辑

## 构建与发布

本机为 aarch64，官方 Android build-tools 无 Linux ARM64 版本，因此**不要在本机跑 Gradle**。构建统一走 GitHub Actions：

- `.github/workflows/build-apk.yml`：手动触发或 push 到 main，构建 debug APK 并上传 artifact
- `.github/workflows/release.yml`：push `v*` tag 时构建**发行签名**的 release APK，并创建 GitHub Release
- 发行签名使用 GitHub Secrets：`KEYSTORE_FILE`（base64 PKCS12）、`KEYSTORE_PASSWORD`、`KEY_ALIAS`、`KEY_PASSWORD`；工作流设置 `KEYSTORE_TYPE=PKCS12`
- 签名文件本地备份在 `/home/YanSui/Project/.yansuixiezuo-signing/`，**不要提交到仓库或外传**
- 下载 artifact：先 `gh api repos/qitry/yansuixiezuo/actions/runs/<run-id>/artifacts` 取 `archive_download_url`，
  再 `gh api <archive_download_url> > artifact.zip`（当前 gh 版本的 `gh run download` 可能报 path traversal）

## 上游关系

- `origin`：`git@github.com:qitry/yansuixiezuo.git`
- `upstream`：`git@github.com:usamaiqb/mark-reader.git`
- 上游渲染器代码尽量少改；本项目改动集中在字体、编辑器、汉化和包名。
