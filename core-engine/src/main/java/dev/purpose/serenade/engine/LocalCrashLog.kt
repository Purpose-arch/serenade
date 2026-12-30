package dev.purpose.serenade.engine

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Local-only ring-buffer crash & diagnostic log stored in `filesDir/logs/`.
 * Zero telemetry — stays strictly on the device until the user inspects or clears it.
 */
class LocalCrashLog(context: Context) {
    private val logDir = File(context.applicationContext.filesDir, "logs")
    private val logFile = File(logDir, "serenade_diag.log")
    private val dateFmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)

    @Synchronized
    fun append(tag: String, message: String) {
        runCatching {
            logDir.mkdirs()
            val line = "${dateFmt.format(Date())} [$tag] $message\n"
            if (logFile.exists() && logFile.length() > MAX_LOG_BYTES) {
                val tail = logFile.readText(Charsets.UTF_8).takeLast(KEEP_TAIL_CHARS)
                logFile.writeText(tail + line, Charsets.UTF_8)
            } else {
                logFile.appendText(line, Charsets.UTF_8)
            }
        }
    }

    @Synchronized
    fun recordThrowable(tag: String, throwable: Throwable) {
        val stack = throwable.stackTraceToString().take(4_000)
        append(tag, stack)
    }

    @Synchronized
    fun readAll(): String {
        if (!logFile.isFile) return ""
        return runCatching { logFile.readText(Charsets.UTF_8) }.getOrDefault("")
    }

    @Synchronized
    fun clear() {
        runCatching { if (logFile.exists()) logFile.delete() }
    }

    companion object {
        private const val MAX_LOG_BYTES = 256 * 1024L
        private const val KEEP_TAIL_CHARS = 128 * 1024
    }
}
