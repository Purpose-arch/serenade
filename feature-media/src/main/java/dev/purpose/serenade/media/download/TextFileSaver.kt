package dev.purpose.serenade.media.download

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class SavedTextFile(
    val uri: String,
    val byteCount: Long,
    val fileName: String,
)

/**
 * Saves extracted page text blocks to a standalone UTF-8 `.txt` file inside Downloads.
 */
object TextFileSaver {
    private const val TAG = "serenade.textsaver"
    private val UNSAFE_CHARS = Regex("[^\\p{L}\\p{N}._-]+")

    fun saveText(
        context: Context,
        titleOrDomain: String,
        content: String,
    ): SavedTextFile? {
        if (content.isBlank()) return null
        val bytes = content.toByteArray(Charsets.UTF_8)
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val base = titleOrDomain
            .trim()
            .replace(UNSAFE_CHARS, "_")
            .trim('_')
            .take(40)
            .ifBlank { "page" }
        val fileName = "${base}_$stamp.txt"

        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                    put(MediaStore.Downloads.MIME_TYPE, "text/plain")
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: return@runCatching null
                try {
                    val out = resolver.openOutputStream(uri)
                        ?: throw IllegalStateException("Cannot open MediaStore output stream")
                    out.use { it.write(bytes) }
                    resolver.update(
                        uri,
                        ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) },
                        null,
                        null,
                    )
                    SavedTextFile(uri.toString(), bytes.size.toLong(), fileName)
                } catch (err: Exception) {
                    runCatching { resolver.delete(uri, null, null) }
                    throw err
                }
            } else {
                val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                dir.mkdirs()
                var file = File(dir, fileName)
                var idx = 1
                while (file.exists() && idx < 100) {
                    file = File(dir, "${base}_${stamp}_$idx.txt")
                    idx++
                }
                FileOutputStream(file).use { it.write(bytes) }
                SavedTextFile(file.toURI().toString(), bytes.size.toLong(), file.name)
            }
        }.onFailure { err ->
            Log.e(TAG, "Failed saving text file: ${err.message}")
        }.getOrNull()
    }
}
