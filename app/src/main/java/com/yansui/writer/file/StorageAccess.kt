package com.yansui.writer.file

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.yansui.writer.data.FileAccessPreference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.TimeUnit

/**
 * The broader file-access model this app now offers.
 *
 * The app used to be strictly SAF-only. That keeps the permission surface tiny, but it makes
 * "edit the Markdown file that sits next to these images" or "open a file under /data" awkward.
 * The user can now grant one of three wider backends, in order of convenience:
 *
 *  - MANAGE_EXTERNAL_STORAGE, for ordinary shared-storage paths;
 *  - a root shell, for paths the app process cannot read;
 *  - Shizuku's shell, for the same paths without root.
 *
 * All three are optional. SAF remains the default and the fallback.
 */
@Suppress("TooManyFunctions")
object StorageAccess {

    fun hasAllFilesAccess(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            return Environment.isExternalStorageManager()
        }
        val read = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_EXTERNAL_STORAGE
        ) == PackageManager.PERMISSION_GRANTED
        val write = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.WRITE_EXTERNAL_STORAGE
        ) == PackageManager.PERMISSION_GRANTED
        return read && write
    }

    fun openAllFilesSettings(context: Context) {
        val intents = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                add(
                    Intent(
                        Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                        Uri.parse("package:${context.packageName}")
                    )
                )
                add(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
            }
            add(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:${context.packageName}")
                )
            )
        }
        for (intent in intents) {
            if (intent.resolveActivity(context.packageManager) != null) {
                runCatching { context.startActivity(intent) }
                    .onSuccess { return }
            }
        }
    }

    fun isShizukuInstalled(context: Context): Boolean = runCatching {
        context.packageManager.getPackageInfo(SHIZUKU_PACKAGE, 0)
        true
    }.getOrDefault(false)

    fun isShizukuAvailable(): Boolean = runCatching {
        Shizuku.pingBinder() && !Shizuku.isPreV11()
    }.getOrDefault(false)

    fun hasShizukuPermission(): Boolean = runCatching {
        isShizukuAvailable() &&
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    }.getOrDefault(false)

    fun requestShizukuPermission(): Boolean = runCatching {
        if (!isShizukuAvailable()) return false
        if (hasShizukuPermission()) return true
        Shizuku.requestPermission(SHIZUKU_REQUEST_CODE)
        true
    }.getOrDefault(false)

    suspend fun hasRoot(): Boolean = withContext(Dispatchers.IO) {
        withTimeoutOrNull(ROOT_PROBE_TIMEOUT_MS) {
            runCatching {
                val process = ProcessBuilder("su", "-c", "id")
                    .redirectErrorStream(true)
                    .start()
                waitFor(process, ROOT_PROBE_TIMEOUT_MS) && process.exitValue() == 0
            }.getOrDefault(false)
        } ?: false
    }

    /** A path the app can read directly, without a shell. */
    fun canReadDirectly(context: Context, path: String): Boolean {
        val file = File(path)
        if (!file.exists()) return false
        if (isUnderAppStorage(context, file)) return file.canRead()
        if (!hasAllFilesAccess(context)) return false
        return file.canRead()
    }

    fun isUnderAppStorage(context: Context, file: File): Boolean {
        val root = context.filesDir.parentFile ?: return false
        return runCatching {
            file.canonicalPath.startsWith(root.canonicalPath)
        }.getOrDefault(false)
    }

    internal suspend fun listDirect(path: String): List<PathEntry>? = withContext(Dispatchers.IO) {
        val dir = File(path)
        if (!dir.isDirectory) return@withContext null
        dir.listFiles()?.map { file ->
            PathEntry(
                name = file.name,
                path = file.absolutePath,
                isDirectory = file.isDirectory,
                size = if (file.isFile) file.length() else 0L,
                lastModified = file.lastModified(),
            )
        }?.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))
    }

    internal suspend fun readDirect(path: String): ByteArray? = withContext(Dispatchers.IO) {
        runCatching {
            File(path).inputStream().use { readBounded(it) }
        }.getOrNull()
    }

    internal suspend fun writeDirect(path: String, bytes: ByteArray): Boolean =
        withContext(Dispatchers.IO) {
            runCatching {
                File(path).parentFile?.mkdirs()
                File(path).outputStream().use { it.write(bytes) }
                true
            }.getOrDefault(false)
        }

    internal suspend fun mkdirsDirect(path: String): Boolean = withContext(Dispatchers.IO) {
        File(path).isDirectory || File(path).mkdirs()
    }

    internal suspend fun shellRead(
        path: String,
        useRoot: Boolean,
    ): ByteArray? = withContext(Dispatchers.IO) {
        runShell(useRoot, "cat -- ${shellQuote(path)}")?.stdout
    }

    internal suspend fun shellWrite(
        path: String,
        bytes: ByteArray,
        useRoot: Boolean,
    ): Boolean = withContext(Dispatchers.IO) {
        val result = runShell(
            useRoot,
            "mkdir -p -- ${shellQuote(File(path).parent.orEmpty())} && " +
                "cat > ${shellQuote(path)}",
            input = bytes
        )
        result?.exitCode == 0
    }

    internal suspend fun shellList(
        path: String,
        useRoot: Boolean,
    ): List<PathEntry>? = withContext(Dispatchers.IO) {
        val script = buildString {
            append("cd -- ")
            append(shellQuote(path))
            append(" || exit 1; for f in * .[!.]*; do [ -e \"\$f\" ] || continue; ")
            append("stat -c '%n\\t%F\\t%s\\t%Y' -- \"\$f\"; done")
        }
        val result = runShell(useRoot, script) ?: return@withContext null
        if (result.exitCode != 0) return@withContext null
        parseShellList(path, result.stdout)
    }

    internal suspend fun shellMkdirs(
        path: String,
        useRoot: Boolean,
    ): Boolean = withContext(Dispatchers.IO) {
        runShell(useRoot, "mkdir -p -- ${shellQuote(path)}")?.exitCode == 0
    }

    internal suspend fun shellRename(
        path: String,
        newPath: String,
        useRoot: Boolean,
    ): Boolean = withContext(Dispatchers.IO) {
        runShell(
            useRoot,
            "mv -f -- ${shellQuote(path)} ${shellQuote(newPath)}"
        )?.exitCode == 0
    }

    internal suspend fun shellDelete(
        path: String,
        useRoot: Boolean,
    ): Boolean = withContext(Dispatchers.IO) {
        runShell(useRoot, "rm -f -- ${shellQuote(path)}")?.exitCode == 0
    }

    private fun parseShellList(parent: String, bytes: ByteArray): List<PathEntry> =
        String(bytes, Charsets.UTF_8)
            .lineSequence()
            .mapNotNull { line ->
                val parts = line.split('\t')
                if (parts.size < SHELL_LIST_COLUMNS) return@mapNotNull null
                val name = parts[SHELL_LIST_NAME]
                val type = parts[SHELL_LIST_TYPE]
                val size = parts[SHELL_LIST_SIZE].toLongOrNull() ?: 0L
                val modified = parts[SHELL_LIST_MODIFIED].toLongOrNull()
                    ?.times(MILLIS_PER_SECOND) ?: 0L
                PathEntry(
                    name = name,
                    path = File(parent, name).absolutePath,
                    isDirectory = type.contains("directory", ignoreCase = true),
                    size = size,
                    lastModified = modified,
                )
            }
            .sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))
            .toList()

    private suspend fun runShell(
        useRoot: Boolean,
        command: String,
        input: ByteArray? = null,
    ): ShellResult? = withContext(Dispatchers.IO) {
        runCatching {
            val process = if (useRoot) {
                ProcessBuilder("su", "-c", command).start()
            } else {
                if (!hasShizukuPermission()) return@runCatching null
                newShizukuProcess(command) ?: return@runCatching null
            }
            if (input != null) {
                process.outputStream.use { it.write(input) }
            } else {
                process.outputStream.close()
            }
            val stdout = process.inputStream.use { readBoundedOrNull(it) } ?: ByteArray(0)
            val exit = waitFor(process, SHELL_TIMEOUT_MS)
            if (!exit) {
                process.destroy()
                null
            } else {
                ShellResult(stdout, process.exitValue())
            }
        }.getOrNull()
    }

    /**
     * Shizuku exposes `newProcess` only to its own package (the Kotlin signature is private),
     * but the implementation is present in the API artifact and is the documented shell entry
     * point. Reflection keeps the dependency on the public artifact without copying AIDL.
     */
    @Suppress("SwallowedException", "TooGenericExceptionCaught")
    private fun newShizukuProcess(command: String): Process? = runCatching {
        val method = Shizuku::class.java.getDeclaredMethod(
            "newProcess",
            Array<String>::class.java,
            Array<String>::class.java,
            String::class.java
        )
        method.isAccessible = true
        method.invoke(null, arrayOf("sh", "-c", command), null, null) as? Process
    }.getOrNull()

    private fun waitFor(process: Process, timeoutMs: Long): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            process.waitFor(timeoutMs, TimeUnit.MILLISECONDS)
        } else {
            process.waitFor()
            true
        }

    private fun readBoundedOrNull(stream: InputStream): ByteArray? = runCatching {
        readBounded(stream)
    }.getOrNull()

    private fun readBounded(stream: InputStream): ByteArray {
        val buffer = ByteArray(BUFFER_BYTES)
        val out = ByteArrayOutputStream()
        while (true) {
            val read = stream.read(buffer)
            if (read == -1) break
            out.write(buffer, 0, read)
            if (out.size() > MAX_SHELL_BYTES) throw IOException("shell output too large")
        }
        return out.toByteArray()
    }

    internal fun shellQuote(value: String): String = "'" + value.replace("'", "'\\''") + "'"

    private data class ShellResult(val stdout: ByteArray, val exitCode: Int)

    private const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
    private const val SHIZUKU_REQUEST_CODE = 2401
    private const val ROOT_PROBE_TIMEOUT_MS = 5_000L
    private const val SHELL_TIMEOUT_MS = 15_000L
    private const val BUFFER_BYTES = 64 * 1024
    private const val MAX_SHELL_BYTES = 10 * 1024 * 1024
    private const val SHELL_LIST_COLUMNS = 4
    private const val SHELL_LIST_NAME = 0
    private const val SHELL_LIST_TYPE = 1
    private const val SHELL_LIST_SIZE = 2
    private const val SHELL_LIST_MODIFIED = 3
    private const val MILLIS_PER_SECOND = 1000L
}

data class PathEntry(
    val name: String,
    val path: String,
    val isDirectory: Boolean,
    val size: Long,
    val lastModified: Long,
)

/**
 * Picks the best backend for one path, falling back in the order the user configured.
 * Direct access is tried first because it is fastest; the shells are only used when it fails.
 */
@Suppress("ReturnCount", "CyclomaticComplexMethod")
object FileAccessManager {

    suspend fun list(
        context: Context,
        path: String,
        preference: FileAccessPreference,
    ): List<PathEntry>? {
        if (StorageAccess.canReadDirectly(context, path)) {
            StorageAccess.listDirect(path)?.let { return it }
        }
        if (preference == FileAccessPreference.Shizuku) {
            StorageAccess.shellList(path, useRoot = false)?.let { return it }
        }
        if (preference != FileAccessPreference.Root && StorageAccess.hasShizukuPermission()) {
            StorageAccess.shellList(path, useRoot = false)?.let { return it }
        }
        if (preference != FileAccessPreference.Shizuku && StorageAccess.hasRoot()) {
            StorageAccess.shellList(path, useRoot = true)?.let { return it }
        }
        return null
    }

    suspend fun read(
        context: Context,
        path: String,
        preference: FileAccessPreference,
    ): ByteArray? {
        if (StorageAccess.canReadDirectly(context, path)) {
            StorageAccess.readDirect(path)?.let { return it }
        }
        if (preference == FileAccessPreference.Shizuku) {
            StorageAccess.shellRead(path, useRoot = false)?.let { return it }
        }
        if (preference != FileAccessPreference.Root && StorageAccess.hasShizukuPermission()) {
            StorageAccess.shellRead(path, useRoot = false)?.let { return it }
        }
        if (preference != FileAccessPreference.Shizuku && StorageAccess.hasRoot()) {
            StorageAccess.shellRead(path, useRoot = true)?.let { return it }
        }
        return null
    }

    suspend fun write(
        context: Context,
        path: String,
        bytes: ByteArray,
        preference: FileAccessPreference,
    ): Boolean {
        val target = File(path)
        val directAllowed = StorageAccess.hasAllFilesAccess(context) ||
            StorageAccess.isUnderAppStorage(context, target) ||
            target.canWrite()
        if (directAllowed && StorageAccess.writeDirect(path, bytes)) return true
        if (preference == FileAccessPreference.Shizuku) {
            if (StorageAccess.shellWrite(path, bytes, useRoot = false)) return true
        }
        if (preference != FileAccessPreference.Root && StorageAccess.hasShizukuPermission()) {
            if (StorageAccess.shellWrite(path, bytes, useRoot = false)) return true
        }
        if (preference != FileAccessPreference.Shizuku && StorageAccess.hasRoot()) {
            if (StorageAccess.shellWrite(path, bytes, useRoot = true)) return true
        }
        return false
    }

    suspend fun rename(
        context: Context,
        path: String,
        newPath: String,
        preference: FileAccessPreference,
    ): Boolean {
        val target = File(path)
        val directAllowed = StorageAccess.hasAllFilesAccess(context) ||
            StorageAccess.isUnderAppStorage(context, target) ||
            target.canWrite()
        if (directAllowed && target.renameTo(File(newPath))) return true
        if (preference == FileAccessPreference.Shizuku) {
            if (StorageAccess.shellRename(path, newPath, useRoot = false)) return true
        }
        if (preference != FileAccessPreference.Root && StorageAccess.hasShizukuPermission()) {
            if (StorageAccess.shellRename(path, newPath, useRoot = false)) return true
        }
        if (preference != FileAccessPreference.Shizuku && StorageAccess.hasRoot()) {
            if (StorageAccess.shellRename(path, newPath, useRoot = true)) return true
        }
        return false
    }

    suspend fun delete(
        context: Context,
        path: String,
        preference: FileAccessPreference,
    ): Boolean {
        val target = File(path)
        val directAllowed = StorageAccess.hasAllFilesAccess(context) ||
            StorageAccess.isUnderAppStorage(context, target) ||
            target.canWrite()
        if (directAllowed && target.delete()) return true
        if (preference == FileAccessPreference.Shizuku) {
            if (StorageAccess.shellDelete(path, useRoot = false)) return true
        }
        if (preference != FileAccessPreference.Root && StorageAccess.hasShizukuPermission()) {
            if (StorageAccess.shellDelete(path, useRoot = false)) return true
        }
        if (preference != FileAccessPreference.Shizuku && StorageAccess.hasRoot()) {
            if (StorageAccess.shellDelete(path, useRoot = true)) return true
        }
        return false
    }

    suspend fun mkdirs(
        context: Context,
        path: String,
        preference: FileAccessPreference,
    ): Boolean {
        if (StorageAccess.hasAllFilesAccess(context) ||
            StorageAccess.isUnderAppStorage(context, File(path))
        ) {
            if (StorageAccess.mkdirsDirect(path)) return true
        }
        if (preference == FileAccessPreference.Shizuku) {
            if (StorageAccess.shellMkdirs(path, useRoot = false)) return true
        }
        if (preference != FileAccessPreference.Root && StorageAccess.hasShizukuPermission()) {
            if (StorageAccess.shellMkdirs(path, useRoot = false)) return true
        }
        if (preference != FileAccessPreference.Shizuku && StorageAccess.hasRoot()) {
            if (StorageAccess.shellMkdirs(path, useRoot = true)) return true
        }
        return false
    }
}
