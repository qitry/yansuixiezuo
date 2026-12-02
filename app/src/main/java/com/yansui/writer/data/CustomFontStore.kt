package com.yansui.writer.data

import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.yansui.writer.webview.FONT_PREFIX
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/** The two places a custom font can be used. */
enum class CustomFontSlot(
    internal val fileName: String,
    internal val webFileName: String,
) {
    Reading("reading.ttf", "custom_reading.ttf"),
    Code("code.ttf", "custom_code.ttf"),
}

/** What importing a font file produced. */
sealed interface CustomFontImportResult {
    data class Success(val displayName: String) : CustomFontImportResult
    data object TooLarge : CustomFontImportResult
    data object Invalid : CustomFontImportResult
    data object Failed : CustomFontImportResult
}

/**
 * The user's own font files, copied into the app's private storage.
 *
 * A SAF URI is not a stable place to keep a font: the grant can be revoked, the provider can go
 * away, and the WebView cannot read `content://` through its asset loader. Copying once means the
 * reader, the editor and the renderer all read the same bytes from a path this app owns, and the
 * original file can be moved or deleted afterwards.
 */
object CustomFontStore {

    /** Refuse anything larger; a broken or malicious "font" must not fill the data partition. */
    const val MAX_FONT_BYTES = 30L * 1024 * 1024

    private const val DIRECTORY = "custom_fonts"

    fun fontFile(context: Context, slot: CustomFontSlot): File =
        File(File(context.filesDir, DIRECTORY), slot.fileName)

    fun exists(context: Context, slot: CustomFontSlot): Boolean =
        fontFile(context, slot).let { it.isFile && it.length() > 0 }

    fun webUrl(context: Context, slot: CustomFontSlot): String? {
        val file = fontFile(context, slot)
        if (!file.isFile || file.length() <= 0) return null
        // The version suffix matters: the WebView caches a font by URL, and replacing a file
        // without changing its URL leaves the old face on screen.
        return "$FONT_PREFIX${slot.webFileName}?v=${file.lastModified()}"
    }

    fun fontFamily(context: Context, slot: CustomFontSlot): FontFamily? {
        if (!exists(context, slot)) return null
        return runCatching {
            FontFamily(Font(file = fontFile(context, slot), weight = FontWeight.Normal))
        }.getOrNull()
    }

    fun typeface(context: Context, slot: CustomFontSlot): Typeface? {
        if (!exists(context, slot)) return null
        return runCatching { Typeface.createFromFile(fontFile(context, slot)) }.getOrNull()
    }

    /**
     * Copies [uri] into [slot], replacing whatever was there only after the new bytes have been
     * validated. Runs on the caller's thread; the settings view model moves it to IO.
     */
    fun import(context: Context, slot: CustomFontSlot, uri: Uri): CustomFontImportResult {
        val resolver = context.contentResolver
        val displayName = queryDisplayName(context, uri) ?: slot.fileName
        val target = fontFile(context, slot)
        val temporary = File(target.parentFile, "${slot.fileName}.tmp")
        temporary.parentFile?.mkdirs()

        val copied = try {
            resolver.openInputStream(uri)?.use { input ->
                temporary.outputStream().use { output -> copyBounded(input, output) }
            } ?: return CustomFontImportResult.Failed
        } catch (_: IOException) {
            temporary.delete()
            return CustomFontImportResult.Failed
        } catch (_: SecurityException) {
            temporary.delete()
            return CustomFontImportResult.Failed
        }

        if (copied == null) {
            temporary.delete()
            return CustomFontImportResult.TooLarge
        }
        if (!copied) {
            temporary.delete()
            return CustomFontImportResult.Failed
        }
        if (!looksLikeFont(temporary)) {
            temporary.delete()
            return CustomFontImportResult.Invalid
        }

        if (target.exists() && !target.delete()) {
            temporary.delete()
            return CustomFontImportResult.Failed
        }
        if (!temporary.renameTo(target)) {
            val moved = runCatching { temporary.copyTo(target, overwrite = true) }.isSuccess
            temporary.delete()
            if (!moved) return CustomFontImportResult.Failed
        }
        return CustomFontImportResult.Success(displayName)
    }

    fun clear(context: Context, slot: CustomFontSlot) {
        fontFile(context, slot).delete()
    }

    /** Null when the stream exceeded [MAX_FONT_BYTES]; false when it was empty. */
    private fun copyBounded(input: InputStream, output: OutputStream): Boolean? {
        val buffer = ByteArray(64 * 1024)
        var total = 0L
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            total += read
            if (total > MAX_FONT_BYTES) return null
            output.write(buffer, 0, read)
        }
        return total > 0
    }

    private fun looksLikeFont(file: File): Boolean {
        if (!file.isFile || file.length() <= 0) return false
        val header = ByteArray(4)
        val read = runCatching {
            FileInputStream(file).use { it.read(header) }
        }.getOrDefault(0)
        if (read < 4) return false
        val magic = ((header[0].toInt() and 0xFF) shl 24) or
            ((header[1].toInt() and 0xFF) shl 16) or
            ((header[2].toInt() and 0xFF) shl 8) or
            (header[3].toInt() and 0xFF)
        // TrueType, OpenType/CFF, the older "true" tag, and a TrueType collection.
        val known = magic == 0x00010000 || magic == 0x4F54544F ||
            magic == 0x74727565 || magic == 0x74746366
        if (!known) return false
        // The magic only says the header is shaped like a font. Let the platform parse it too,
        // because a truncated table directory passes the first check and fails every glyph.
        return runCatching { Typeface.createFromFile(file) }.isSuccess
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? {
        val resolver = context.contentResolver
        return runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (!cursor.moveToFirst()) return@use null
                    cursor.getString(0)?.takeIf { it.isNotBlank() }
                }
        }.getOrNull()
    }
}
