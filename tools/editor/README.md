# 编辑器页面构建

`app/src/main/assets/editor/` 是构建产物。修改 `src/editor.js`、`editor.css` 或 `index.html` 后，在本目录运行：

```bash
./build.sh
```

需要 Node.js 和 npm。脚本会把打包结果写回 `app/src/main/assets/editor/`。

编辑器使用 CodeMirror 6；Markdown 高亮、代码块语言高亮、图片 widget 和 Kotlin bridge 都在 `src/editor.js`。
