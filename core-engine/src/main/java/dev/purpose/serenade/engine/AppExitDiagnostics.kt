package dev.purpose.serenade.engine

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build

/**
 * Local, telemetry-free exit diagnostics backed by Android's `ApplicationExitInfo` (API 30+).
 * Nothing is uploaded anywhere; output is sanitized before user-initiated export/sharing.
 */
data class ExitDiagnosticRecord(
    val timestampMs: Long,
    val reason: String,
    val status: Int,
    val pssKb: Long,
    val rssKb: Long,
    val description: String,
)

object AppExitDiagnostics {
    private val URL_REGEX = Regex("""https?://[^\s"'<>)]+""", RegexOption.IGNORE_CASE)
    private val TOKEN_REGEX = Regex(
        """(?i)(authorization|cookie|token|api[_-]?key|session|bearer)[=:\s]+[^\s,;]+""",
    )

    fun readRecentExits(context: Context, maxItems: Int = 5): List<ExitDiagnosticRecord> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return emptyList()
        return runCatching {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
                ?: return emptyList()
            am.getHistoricalProcessExitReasons(context.packageName, 0, maxItems.coerceIn(1, 16))
                .map { info ->
                    ExitDiagnosticRecord(
                        timestampMs = info.timestamp,
                        reason = formatReason(info.reason),
                        status = info.status,
                        pssKb = info.pss,
                        rssKb = info.rss,
                        description = sanitizeText(info.description.orEmpty()),
                    )
                }
        }.getOrDefault(emptyList())
    }

    fun formatExportReport(records: List<ExitDiagnosticRecord>, appVersion: String): String {
        val header = "Serenade exit diagnostics (local, redacted)\napp_version=$appVersion\ncount=${records.size}\n"
        if (records.isEmpty()) return "$header\nNo recent abnormal exits recorded.\n"
        val body = records.joinToString("\n---\n") { rec ->
            buildString {
                append("timestamp_ms=").append(rec.timestampMs).append('\n')
                append("reason=").append(rec.reason).append('\n')
                append("status=").append(rec.status).append('\n')
                append("pss_kb=").append(rec.pssKb).append('\n')
                append("rss_kb=").append(rec.rssKb).append('\n')
                if (rec.description.isNotBlank()) {
                    append("description=").append(rec.description).append('\n')
                }
            }
        }
        return "$header\n$body"
    }

    fun sanitizeText(raw: String): String {
        if (raw.isEmpty()) return ""
        return raw
            .replace(URL_REGEX, "[redacted-url]")
            .replace(TOKEN_REGEX, "$1=[redacted]")
            .take(512)
    }

    private fun formatReason(reason: Int): String = when (reason) {
        ApplicationExitInfo.REASON_ANR -> "ANR"
        ApplicationExitInfo.REASON_CRASH -> "CRASH"
        ApplicationExitInfo.REASON_CRASH_NATIVE -> "CRASH_NATIVE"
        ApplicationExitInfo.REASON_LOW_MEMORY -> "LOW_MEMORY"
        ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "EXCESSIVE_RESOURCE_USAGE"
        ApplicationExitInfo.REASON_USER_REQUESTED -> "USER_REQUESTED"
        ApplicationExitInfo.REASON_USER_STOPPED -> "USER_STOPPED"
        ApplicationExitInfo.REASON_SIGNALED -> "SIGNALED"
        ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> "INITIALIZATION_FAILURE"
        ApplicationExitInfo.REASON_PERMISSION_CHANGE -> "PERMISSION_CHANGE"
        else -> "OTHER_$reason"
    }
}
