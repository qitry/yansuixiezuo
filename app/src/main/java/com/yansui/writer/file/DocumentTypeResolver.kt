package com.yansui.writer.file

/**
 * The single place that decides what a document is.
 *
 * Two tiers, cheapest first. The display name and the provider's MIME type place almost
 * every file without looking at a byte; content is consulted only to overrule them, when
 * what arrived is not text at all.
 *
 * The name beats the MIME type where both speak, because storage providers routinely
 * report `text/plain` or `application/octet-stream` for everything they are handed.
 */
object DocumentTypeResolver {

    /**
     * Type from the hints alone. Never returns [DocumentType.Binary] — whether the bytes
     * are text is not a question a file name can answer. Callers holding the content
     * should use [resolve] instead.
     */
    fun resolveFromHints(fileName: String, mimeType: String? = null): DocumentType =
        recognize(fileName, mimeType) ?: DocumentType.PlainText

    /**
     * As [resolveFromHints], but **null when neither hint places the file** rather than falling
     * back to [DocumentType.PlainText].
     *
     * The difference matters to callers that must not treat "unknown" as text. A reader can open
     * an unrecognised file as plain text and be right most of the time; something deciding
     * whether to decode bytes or stream them cannot, because the unrecognised case there is a
     * PNG, not a README.
     */
    fun recognize(fileName: String, mimeType: String? = null): DocumentType? {
        val name = fileName.substringAfterLast('/').lowercase()
        val extension = name.substringAfterLast('.', "")
        val byName = when {
            // `.env`, `.env.local`, `.env.production` — the family is one kind of file even
            // though only the first has a useful extension.
            name.startsWith(".env") -> DocumentType.SourceCode("properties")
            extension.isEmpty() -> EXTENSIONLESS_NAMES[name]
            else -> byExtension(extension)
        }
        return byName ?: byMimeType(mimeType)
    }

    /**
     * Type from the hints, with [content] overruling them when it does not look like text.
     * A `.md` file full of NUL bytes is binary whatever its name claims.
     */
    fun resolve(fileName: String, mimeType: String?, content: String): DocumentType =
        if (isProbablyBinary(content)) {
            DocumentType.Binary
        } else {
            resolveFromHints(fileName, mimeType)
        }

    /**
     * The blob tier. NUL anywhere, or more than 5% unprintable characters in the opening
     * sample, and the file is not something to render as text.
     */
    fun isProbablyBinary(text: String): Boolean {
        if (text.contains('\u0000')) return true
        val sample = text.take(BINARY_SAMPLE_CHARS)
        if (sample.isEmpty()) return false
        val nonPrintable = sample.count { it < ' ' && it != '\n' && it != '\r' && it != '\t' }
        return nonPrintable > sample.length / BINARY_UNPRINTABLE_RATIO
    }

    /** Backs [OPENABLE_MIME_TYPES]; see there for what the three groups are for. */
    internal fun openableMimeTypes(): Array<String> = (
        listOf("text/*") +
            MIME_TYPES.keys.filterNot { it.startsWith("text/") } +
            "application/octet-stream"
        ).toTypedArray()

    private fun byExtension(extension: String): DocumentType? = when (extension) {
        in MARKDOWN_EXTENSIONS -> DocumentType.Markdown
        in HTML_EXTENSIONS -> DocumentType.Html
        in CSV_EXTENSIONS -> DocumentType.Csv
        in PLAIN_TEXT_EXTENSIONS -> DocumentType.PlainText
        in PROPERTIES_EXTENSIONS -> DocumentType.SourceCode("properties")
        in SHELL_CONFIG_EXTENSIONS -> DocumentType.SourceCode("shell")
        else -> SOURCE_CODE_EXTENSIONS[extension]?.let { DocumentType.SourceCode(it) }
    }

    private fun byMimeType(mimeType: String?): DocumentType? {
        val bare = mimeType?.substringBefore(';')?.trim()?.lowercase() ?: return null
        return MIME_TYPES[bare]
    }

    private const val BINARY_SAMPLE_CHARS = 2000
    private const val BINARY_UNPRINTABLE_RATIO = 20

    private val MARKDOWN_EXTENSIONS = setOf(
        "md", "markdown", "mdown", "mkd", "mkdn", "mdwn", "mdtxt", "mdtext", "workbook"
    )

    private val HTML_EXTENSIONS = setOf("html", "htm", "xhtml")

    private val CSV_EXTENSIONS = setOf("csv")

    private val PLAIN_TEXT_EXTENSIONS = setOf("txt", "text", "log", "lock")

    /**
     * Key/value configuration files. They use `#` (or `;`) for comments, which is exactly why
     * they must not be parsed as Markdown: a comment at the start of a line is a heading there.
     */
    private val PROPERTIES_EXTENSIONS = setOf(
        "ini", "conf", "cfg", "properties", "prefs", "env", "editorconfig",
        "npmrc", "yarnrc", "babelrc", "eslintrc", "prettierrc", "stylelintrc",
        "htaccess", "htpasswd", "desktop", "service", "rules", "reg"
    )

    /** Hash-comment pattern files; shell highlighting is the closest useful grammar. */
    private val SHELL_CONFIG_EXTENSIONS = setOf("gitignore", "gitattributes", "dockerignore")

    private val SOURCE_CODE_EXTENSIONS = mapOf(
        "java" to "java",
        "kt" to "kotlin",
        "kts" to "kotlin",
        "py" to "python",
        "js" to "javascript",
        "mjs" to "javascript",
        "cjs" to "javascript",
        "ts" to "typescript",
        "tsx" to "typescript",
        "jsx" to "javascript",
        "c" to "c",
        "h" to "c",
        "cpp" to "cpp",
        "cc" to "cpp",
        "cxx" to "cpp",
        "hpp" to "cpp",
        "cs" to "csharp",
        "swift" to "swift",
        "go" to "go",
        "rs" to "rust",
        "rb" to "ruby",
        "scala" to "scala",
        "groovy" to "groovy",
        "gradle" to "groovy",
        "dart" to "dart",
        "json" to "json",
        "map" to "json",
        "yaml" to "yaml",
        "yml" to "yaml",
        "toml" to "toml",
        "vue" to "html",
        "svelte" to "html",
        "astro" to "html",
        "xml" to "xml",
        "svg" to "xml",
        "css" to "css",
        "scss" to "css",
        "less" to "css",
        "sql" to "sql",
        "sh" to "bash",
        "bash" to "bash",
        "zsh" to "bash",
        "ps1" to "powershell",
        "bat" to "batch",
        "cmd" to "batch",
        "mk" to "makefile",
        "cmake" to "cmake",
        "tex" to "latex",
        "latex" to "latex",
        "diff" to "diff",
        "patch" to "diff",
        "graphql" to "graphql",
        "gql" to "graphql",
        "proto" to "protobuf",
        "http" to "http",
        "rest" to "http"
    )

    private val EXTENSIONLESS_NAMES = mapOf(
        "makefile" to DocumentType.SourceCode("makefile"),
        "gnumakefile" to DocumentType.SourceCode("makefile"),
        "dockerfile" to DocumentType.SourceCode("dockerfile"),
        "containerfile" to DocumentType.SourceCode("dockerfile"),
        "license" to DocumentType.PlainText,
        "readme" to DocumentType.PlainText
    )

    private val MIME_TYPES = mapOf(
        "text/markdown" to DocumentType.Markdown,
        "text/x-markdown" to DocumentType.Markdown,
        "text/csv" to DocumentType.Csv,
        "text/comma-separated-values" to DocumentType.Csv,
        "text/html" to DocumentType.Html,
        "application/xhtml+xml" to DocumentType.Html,
        "text/css" to DocumentType.SourceCode("css"),
        "text/javascript" to DocumentType.SourceCode("javascript"),
        "text/xml" to DocumentType.SourceCode("xml"),
        "text/x-java-source" to DocumentType.SourceCode("java"),
        "text/x-python" to DocumentType.SourceCode("python"),
        "text/x-yaml" to DocumentType.SourceCode("yaml"),
        "text/x-ini" to DocumentType.SourceCode("properties"),
        "text/x-conf" to DocumentType.SourceCode("properties"),
        "application/x-properties" to DocumentType.SourceCode("properties"),
        "application/json" to DocumentType.SourceCode("json"),
        "application/xml" to DocumentType.SourceCode("xml"),
        "application/javascript" to DocumentType.SourceCode("javascript"),
        "application/x-yaml" to DocumentType.SourceCode("yaml"),
        "application/x-sh" to DocumentType.SourceCode("bash"),
        "application/x-bat" to DocumentType.SourceCode("batch")
    )
}

/**
 * The picker's filter, derived from the resolver's own MIME table so the two cannot drift.
 *
 * The `text/` wildcard subsumes every `text/` entry in one line. `application/octet-stream`
 * is the escape hatch for providers that type nothing at all — the resolver's blob tier is
 * what catches the genuinely binary files it lets through.
 */
val OPENABLE_MIME_TYPES: Array<String> = DocumentTypeResolver.openableMimeTypes()
