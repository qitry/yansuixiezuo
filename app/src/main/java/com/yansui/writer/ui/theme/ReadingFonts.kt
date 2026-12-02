package com.yansui.writer.ui.theme

import android.content.Context
import androidx.compose.ui.text.font.FontFamily
import com.yansui.writer.data.CodeFontPreference
import com.yansui.writer.data.CustomFontSlot
import com.yansui.writer.data.CustomFontStore
import com.yansui.writer.data.ReadingFontPreference

/**
 * The reading font as Compose sees it.
 *
 * The reader and the editor page each have their own route to this setting — a `Typeface` and a
 * CSS stack — but the rest of the app draws with Material typography. This is the one place that
 * turns the stored preference into a [FontFamily] for those surfaces, so switching the setting
 * changes the whole app rather than only the page that happens to be open.
 */
fun resolveReadingFontFamily(
    context: Context,
    font: ReadingFontPreference,
): FontFamily = when (font) {
    ReadingFontPreference.LxgwWenkai -> ReadingFontFamily
    ReadingFontPreference.HarmonyOS -> HarmonyOSFontFamily
    ReadingFontPreference.Custom ->
        CustomFontStore.fontFamily(context, CustomFontSlot.Reading) ?: FontFamily.Serif
}

fun resolveCodeFontFamily(
    context: Context,
    font: CodeFontPreference,
): FontFamily = when (font) {
    CodeFontPreference.OpenMonoMedium -> OpenMonoFontFamily
    CodeFontPreference.OpenMonoKinkyMedium -> OpenMonoKinkyFontFamily
    CodeFontPreference.JetBrainsMono -> CodeFontFamily
    CodeFontPreference.SystemMono -> FontFamily.Monospace
    CodeFontPreference.Custom ->
        CustomFontStore.fontFamily(context, CustomFontSlot.Code) ?: FontFamily.Monospace
}
