package com.yansui.writer.ui.reader

import android.content.Context
import android.graphics.Typeface
import android.graphics.text.LineBreaker
import android.os.Build
import android.widget.TextView
import androidx.annotation.FontRes
import androidx.core.content.res.ResourcesCompat
import com.yansui.writer.R
import com.yansui.writer.data.CodeFontPreference
import com.yansui.writer.data.CustomFontSlot
import com.yansui.writer.data.CustomFontStore
import com.yansui.writer.data.ReadingFontPreference
import com.yansui.writer.data.TextAlignmentPreference

internal fun resolveTypeface(
    context: Context,
    isMonospaced: Boolean,
    readingFont: ReadingFontPreference,
    codeFont: CodeFontPreference
): Typeface = if (isMonospaced) {
    codeTypeface(context, codeFont)
} else {
    readingTypeface(context, readingFont)
}

private fun codeTypeface(context: Context, font: CodeFontPreference): Typeface = when (font) {
    CodeFontPreference.OpenMonoMedium ->
        loadFont(context, R.font.openmono_medium, Typeface.MONOSPACE)
    CodeFontPreference.OpenMonoKinkyMedium ->
        loadFont(context, R.font.openmono_kinky_medium, Typeface.MONOSPACE)
    CodeFontPreference.JetBrainsMono ->
        loadFont(context, R.font.jetbrains_mono_regular, Typeface.MONOSPACE)
    CodeFontPreference.SystemMono -> Typeface.MONOSPACE
    CodeFontPreference.Custom ->
        CustomFontStore.typeface(context, CustomFontSlot.Code) ?: Typeface.MONOSPACE
}

private fun readingTypeface(context: Context, font: ReadingFontPreference): Typeface = when (font) {
    ReadingFontPreference.LxgwWenkai ->
        loadFont(context, R.font.lxgw_wenkai_regular, Typeface.SERIF)
    ReadingFontPreference.HarmonyOS ->
        loadFont(context, R.font.harmonyos_sans_sc_regular, Typeface.SANS_SERIF)
    ReadingFontPreference.Custom ->
        CustomFontStore.typeface(context, CustomFontSlot.Reading) ?: Typeface.SERIF
}

private fun loadFont(context: Context, @FontRes id: Int, fallback: Typeface): Typeface =
    try {
        ResourcesCompat.getFont(context, id) ?: fallback
    } catch (_: Exception) {
        fallback
    }

internal fun applyStyleToTextView(
    tv: TextView,
    fontSizeSp: Float,
    lineHeight: Float,
    readingFont: ReadingFontPreference,
    codeFont: CodeFontPreference,
    isMonospaced: Boolean,
    textAlignment: TextAlignmentPreference,
    textColor: Int,
    selectionHighlightColor: Int
) {
    tv.textSize = fontSizeSp
    tv.setLineSpacing(0f, lineHeight)
    tv.setTextColor(textColor)
    tv.highlightColor = selectionHighlightColor
    tv.typeface = resolveTypeface(tv.context, isMonospaced, readingFont, codeFont)
    // See createStyledTextView: content-derived direction, set outside the
    // justification branch because it applies either way.
    tv.textDirection = TextView.TEXT_DIRECTION_FIRST_STRONG
    if (textAlignment == TextAlignmentPreference.Justified &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
    ) {
        tv.justificationMode = LineBreaker.JUSTIFICATION_MODE_INTER_WORD
    } else {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            tv.justificationMode = LineBreaker.JUSTIFICATION_MODE_NONE
        }
        tv.textAlignment = TextView.TEXT_ALIGNMENT_VIEW_START
    }
}
