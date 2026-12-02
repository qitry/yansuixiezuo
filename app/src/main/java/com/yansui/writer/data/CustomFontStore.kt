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
    private const val COPY_BUFFER_BYTES = 64 * 1024
    private const val HEADER_BYTES = 4
    private const val MAGIC_TRUETYPE = 0x00010000
    private const val MAGIC_OPENTYPE = 0x4F54544F
    private const val MAGIC_TRUETYPE_LEGACY = 0x74727565
    private const val MAGIC_COLLECTION = 0x74746366

    private enum class CopyOutcome { Copied, TooLarge, Failed }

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
        val displayName = (queryDisplayName(context, uri) ?: slot.fileName)
            .substringBeforeLast('.')
            .ifBlank { slot.fileName }
        val target = fontFile(context, slot)
        val temporary = File(target.parentFile, "${slot.fileName}.tmp")
        temporary.parentFile?.mkdirs()

        val outcome = copyFrom(context, uri, temporary)
        if (outcome != CopyOutcome.Copied) {
            temporary.delete()
            return if (outcome == CopyOutcome.TooLarge) {
                CustomFontImportResult.TooLarge
            } else {
                CustomFontImportResult.Failed
            }
        }
        if (!looksLikeFont(temporary)) {
            temporary.delete()
            return CustomFontImportResult.Invalid
        }
        return install(temporary, target, displayName)
    }

    fun clear(context: Context, slot: CustomFontSlot) {
        fontFile(context, slot).delete()
    }

    private fun copyFrom(context: Context, uri: Uri, target: File): CopyOutcome {
        val source = try {
            context.contentResolver.openInputStream(uri)
        } catch (_: IOException) {
            null
        } catch (_: SecurityException) {
            null
        } ?: return CopyOutcome.Failed

        return source.use { input ->
            try {
                target.outputStream().use { output -> copyBounded(input, output) }
            } catch (_: IOException) {
                CopyOutcome.Failed
            }
        }
    }

    private fun copyBounded(input: InputStream, output: OutputStream): CopyOutcome {
        val buffer = ByteArray(COPY_BUFFER_BYTES)
        var total = 0L
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            total += read
            if (total > MAX_FONT_BYTES) return CopyOutcome.TooLarge
            output.write(buffer, 0, read)
        }
        return if (total > 0) CopyOutcome.Copied else CopyOutcome.Failed
    }

    private fun install(
        temporary: File,
        target: File,
        displayName: String,
    ): CustomFontImportResult {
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

    private fun looksLikeFont(file: File): Boolean {
        if (!file.isFile || file.length() <= 0) return false
        val header = ByteArray(HEADER_BYTES)
        val read = runCatching {
            FileInputStream(file).use { it.read(header) }
        }.getOrDefault(0)
        if (read < HEADER_BYTES) return false
        val magic = java.nio.ByteBuffer.wrap(header).int
        // TrueType, OpenType/CFF, the older "true" tag, and a TrueType collection.
        val known = magic == MAGIC_TRUETYPE || magic == MAGIC_OPENTYPE ||
            magic == MAGIC_TRUETYPE_LEGACY || magic == MAGIC_COLLECTION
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
