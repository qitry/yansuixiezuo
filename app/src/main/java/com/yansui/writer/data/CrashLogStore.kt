package com.yansui.writer.data

import android.content.Context
import android.os.Build
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class CrashLog(
    val id: String,
    val timestamp: Long,
    val content: String,
)

/**
 * Writes uncaught exceptions to app-private files and remembers that a crash happened, so the
 * next launch can open the crash log instead of dropping the user back into the same failure.
 */
object CrashLogStore {

    private const val DIRECTORY = "crash_logs"
    private const val PENDING = "pending_crash"
    private const val MAX_LOGS = 10
    private const val CRASH_EXIT_CODE = 10

    fun install(context: Context) {
        val appContext = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching { write(appContext, thread, throwable) }
            previous?.uncaughtException(thread, throwable)
                ?: run {
                    android.os.Process.killProcess(android.os.Process.myPid())
                    kotlin.system.exitProcess(CRASH_EXIT_CODE)
                }
        }
    }

    fun takePendingCrash(context: Context): Boolean {
        val pending = File(context.filesDir, PENDING)
        if (!pending.exists()) return false
        pending.delete()
        return true
    }

    fun list(context: Context): List<CrashLog> {
        val dir = File(context.filesDir, DIRECTORY)
        return dir.listFiles()
            .orEmpty()
            .filter { it.isFile && it.name.endsWith(".txt") }
            .sortedByDescending { it.lastModified() }
            .mapNotNull { file ->
                runCatching {
                    CrashLog(
                        id = file.name,
                        timestamp = file.lastModified(),
                        content = file.readText(),
                    )
                }.getOrNull()
            }
    }

    fun clear(context: Context) {
        File(context.filesDir, DIRECTORY).listFiles()?.forEach { it.delete() }
    }

    private fun write(context: Context, thread: Thread, throwable: Throwable) {
        val dir = File(context.filesDir, DIRECTORY)
        dir.mkdirs()
        val now = System.currentTimeMillis()
        val file = File(dir, "crash-${now}.txt")
        file.writeText(buildString {
            appendLine("燕随写作崩溃日志")
            appendLine("时间: ${formatTime(now)}")
            appendLine("版本: ${appVersion(context)}")
            appendLine("设备: ${Build.MANUFACTURER} ${Build.MODEL}")
            appendLine("Android: ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
            appendLine("线程: ${thread.name}")
            appendLine()
            appendLine(throwable.toString())
            appendLine()
            appendLine(stackTrace(throwable))
        })
        dir.listFiles()
            ?.filter { it.isFile && it.name.endsWith(".txt") }
            ?.sortedByDescending { it.lastModified() }
            ?.drop(MAX_LOGS)
            ?.forEach { it.delete() }
        File(context.filesDir, PENDING).writeText(now.toString())
    }

    private fun stackTrace(throwable: Throwable): String {
        val writer = StringWriter()
        PrintWriter(writer).use { throwable.printStackTrace(it) }
        return writer.toString()
    }

    private fun appVersion(context: Context): String = runCatching {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            info.versionCode.toLong()
        }
        "${info.versionName} ($code)"
    }.getOrDefault("unknown")

    private fun formatTime(timestamp: Long): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date(timestamp))
}
