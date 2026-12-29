package dev.purpose.serenade.media.download

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import java.io.File
import java.io.FileOutputStream

/**
 * Persists base64 `blob:` and `data:` downloads forwarded from `blob_download_hook.js`.
 */
object BlobDownloadSaver {
    private const val MAX_BASE64_CHARS = 68 * 1024 * 1024
    private const val MAX_FILE_NAME_LENGTH = 120
    private val INVALID_FILE_CHARS_REGEX = Regex("[/\\\\:*?\"<>|\\u0000]")

    fun saveDataUrl(
        context: Context,
        fileName: String,
        mimeType: String,
        dataUrl: String,
    ): Pair<String, Long>? {
        val base64Part = dataUrl.substringAfter("base64,", "")
        if (base64Part.isBlank() || base64Part.length > MAX_BASE64_CHARS) return null
        val bytes = runCatching { Base64.decode(base64Part, Base64.DEFAULT) }.getOrNull() ?: return null
        val safeName = sanitizeFileName(fileName)
        val safeMime = mimeType.ifBlank { "application/octet-stream" }

        val uriStr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, safeName)
                put(MediaStore.Downloads.MIME_TYPE, safeMime)
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return null
            runCatching {
                val out = resolver.openOutputStream(uri)
                    ?: throw IllegalStateException("Cannot open MediaStore output stream")
                out.use { it.write(bytes) }
                resolver.update(
                    uri,
                    ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) },
                    null,
                    null,
                )
                uri.toString()
            }.onFailure {
                runCatching { resolver.delete(uri, null, null) }
            }.getOrNull()
        } else {
            runCatching {
                val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                dir.mkdirs()
                val file = uniqueLegacyFile(dir, safeName)
                FileOutputStream(file).use { it.write(bytes) }
                file.toURI().toString()
            }.getOrNull()
        } ?: return null

        return uriStr to bytes.size.toLong()
    }

    private fun sanitizeFileName(raw: String): String {
        val cleaned = raw.replace(INVALID_FILE_CHARS_REGEX, "_").replace("..", "_").trim()
        if (cleaned.isBlank()) return "download.bin"
        if (cleaned.length <= MAX_FILE_NAME_LENGTH) return cleaned
        val ext = if (cleaned.contains('.')) "." + cleaned.substringAfterLast('.').take(16) else ""
        val baseMax = (MAX_FILE_NAME_LENGTH - ext.length).coerceAtLeast(1)
        return cleaned.substringBeforeLast('.').take(baseMax) + ext
    }

    private fun uniqueLegacyFile(dir: File, fileName: String): File {
        var candidate = File(dir, fileName)
        if (!candidate.exists()) return candidate
        val base = fileName.substringBeforeLast('.')
        val ext = if (fileName.contains('.')) "." + fileName.substringAfterLast('.') else ""
        var index = 1
        while (candidate.exists() && index < 1000) {
            candidate = File(dir, "$base ($index)$ext")
            index++
        }
        return candidate
    }
}
