package com.yansui.writer.format.html

import com.yansui.writer.R
import com.yansui.writer.format.DocumentFormat
import com.yansui.writer.format.FormatCapabilities
import com.yansui.writer.format.ReaderContent

/**
 * HTML, previewed as a web page and edited as source.
 *
 * The preview is deliberately a separate surface from the Markdown renderer. HTML is not
 * Markdown with a different grammar: it has its own document model, its own styling, and its
 * own reasons to be sandboxed. Rendering it through the Markdown page would at best show a
 * fenced code block, which is what "HTML cannot be previewed" used to mean here.
 */
object HtmlFormat : DocumentFormat {

    override val capabilities = FormatCapabilities(
        hasHeadings = false,
        hasRawView = true,
        isMonospaced = false,
        hasEditorPreview = true,
        hasFormattingToolbar = false
    )

    override val nameRes = R.string.viewer_subtitle_html

    override val editorPlaceholderRes = R.string.editor_placeholder_html

    override val creationMimeType = "text/html"

    override val editorLanguage = "html"

    /** Handing HTML to the preview cannot fail; a malformed page renders what it can. */
    override val renderFailureWarningRes: Int? = null

    override suspend fun load(text: String): ReaderContent = ReaderContent.Html(text)
}
