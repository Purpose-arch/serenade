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
    fun saveDataUrl(
        context: Context,
        fileName: String,
        mimeType: String,
        dataUrl: String,
    ): String? {
        val base64Part = dataUrl.substringAfter("base64,", "")
        if (base64Part.isBlank()) return null
        val bytes = runCatching { Base64.decode(base64Part, Base64.DEFAULT) }.getOrNull() ?: return null
        val safeName = fileName
            .replace(Regex("[/\\\\:*?\"<>|\\u0000]"), "_")
            .replace("..", "_")
            .trim()
            .ifBlank { "download.bin" }
        val safeMime = mimeType.ifBlank { "application/octet-stream" }

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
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
                val file = File(dir, safeName)
                FileOutputStream(file).use { it.write(bytes) }
                file.toURI().toString()
            }.getOrNull()
        }
    }
}
