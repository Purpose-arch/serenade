package dev.purpose.serenade.media.download

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Base64
import android.util.Log
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import java.io.File
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Fetches an image (HTTP/HTTPS or data: URI) into `cacheDir/shared_images/` and
 * exposes clean Share / Copy helpers backed by FileProvider.
 */
object ImageActionHelper {
    enum class CopyImageResult {
        IMAGE,
        URL,
        FAILED,
    }

    private const val TAG = "serenade.image"
    private const val MAX_IMAGE_BYTES = 25L * 1024L * 1024L
    private const val CACHE_DIR_NAME = "shared_images"

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .followRedirects(false)
            .followSslRedirects(false)
            .addInterceptor(DownloadRedirectInterceptor())
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    suspend fun shareImage(
        context: Context,
        imageUrl: String,
        userAgent: String? = null,
    ): Boolean {
        val fetched = fetchToCache(context, imageUrl, userAgent)
        return withContext(Dispatchers.Main) {
            if (fetched != null) {
                val (file, mime) = fetched
                val uri = runCatching {
                    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                }.getOrNull() ?: return@withContext false
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = mime
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                val chooser = Intent.createChooser(intent, "share").apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                runCatching { context.startActivity(chooser) }.isSuccess
            } else if (imageUrl.startsWith("http://", true) || imageUrl.startsWith("https://", true)) {
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, imageUrl)
                }
                val chooser = Intent.createChooser(intent, "share").apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                runCatching { context.startActivity(chooser) }.isSuccess
            } else {
                false
            }
        }
    }

    suspend fun copyImage(
        context: Context,
        imageUrl: String,
        userAgent: String? = null,
    ): CopyImageResult {
        val fetched = fetchToCache(context, imageUrl, userAgent)
        return withContext(Dispatchers.Main) {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                ?: return@withContext CopyImageResult.FAILED
            if (fetched != null) {
                val (file, _) = fetched
                val uri = runCatching {
                    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                }.getOrNull() ?: return@withContext CopyImageResult.FAILED
                cm.setPrimaryClip(ClipData.newUri(context.contentResolver, "image", uri))
                CopyImageResult.IMAGE
            } else if (imageUrl.startsWith("http://", true) || imageUrl.startsWith("https://", true)) {
                cm.setPrimaryClip(ClipData.newPlainText("image_url", imageUrl))
                CopyImageResult.URL
            } else {
                CopyImageResult.FAILED
            }
        }
    }

    fun guessImageFileName(imageUrl: String, mimeType: String? = null): String {
        val extFromMime = mimeType?.let {
            MimeTypeMap.getSingleton().getExtensionFromMimeType(it.substringBefore(';').trim())
        }
        if (imageUrl.startsWith("data:", ignoreCase = true)) {
            val ext = extFromMime ?: "png"
            return "image_${System.currentTimeMillis()}.$ext"
        }
        val path = runCatching { Uri.parse(imageUrl).lastPathSegment }.getOrNull().orEmpty()
        val sanitized = path.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(80)
        return when {
            sanitized.contains('.') && sanitized.length > 3 -> sanitized
            sanitized.isNotBlank() && extFromMime != null -> "$sanitized.$extFromMime"
            else -> "image_${System.currentTimeMillis()}.${extFromMime ?: "jpg"}"
        }
    }

    private suspend fun fetchToCache(
        context: Context,
        imageUrl: String,
        userAgent: String?,
    ): Pair<File, String>? = withContext(Dispatchers.IO) {
        if (imageUrl.isBlank()) return@withContext null
        val dir = File(context.cacheDir, CACHE_DIR_NAME).apply { mkdirs() }
        cleanupOldFiles(dir)

        if (imageUrl.startsWith("data:", ignoreCase = true)) {
            return@withContext runCatching {
                val meta = imageUrl.substringAfter("data:").substringBefore(",")
                val mime = meta.substringBefore(";").ifBlank { "image/png" }
                val raw = imageUrl.substringAfter(",", "")
                val bytes = if (meta.contains(";base64", ignoreCase = true)) {
                    Base64.decode(raw, Base64.DEFAULT)
                } else {
                    Uri.decode(raw).toByteArray(Charsets.UTF_8)
                }
                if (bytes.isEmpty() || bytes.size > MAX_IMAGE_BYTES) return@runCatching null
                val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime) ?: "png"
                val file = File(dir, "img_${System.currentTimeMillis()}.$ext")
                file.writeBytes(bytes)
                file to mime
            }.getOrNull()
        }

        if (!imageUrl.startsWith("http://", true) && !imageUrl.startsWith("https://", true)) {
            return@withContext null
        }

        runCatching {
            val reqBuilder = Request.Builder().url(imageUrl)
            if (!userAgent.isNullOrBlank()) reqBuilder.header("User-Agent", userAgent)
            client.newCall(reqBuilder.build()).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val body = resp.body ?: return@use null
                val contentLength = body.contentLength()
                if (contentLength > MAX_IMAGE_BYTES) return@use null
                val rawMime = body.contentType()?.let { "${it.type}/${it.subtype}" }
                    ?.takeIf { it.startsWith("image/") }
                    ?: guessMimeFromUrl(imageUrl)
                    ?: "image/jpeg"
                val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(rawMime) ?: "jpg"
                val file = File(dir, "img_${System.currentTimeMillis()}.$ext")
                var written = 0L
                body.byteStream().use { input ->
                    file.outputStream().use { output ->
                        val buf = ByteArray(16 * 1024)
                        while (true) {
                            val n = input.read(buf)
                            if (n <= 0) break
                            written += n
                            if (written > MAX_IMAGE_BYTES) {
                                runCatching { file.delete() }
                                return@use null
                            }
                            output.write(buf, 0, n)
                        }
                    }
                }
                if (!file.exists() || written <= 0L) null else file to rawMime
            }
        }.onFailure { err ->
            Log.w(TAG, "Failed fetching image: ${err.message}")
        }.getOrNull()
    }

    private fun guessMimeFromUrl(url: String): String? {
        val ext = url.substringBefore('?').substringBefore('#')
            .substringAfterLast('.', "")
            .lowercase(Locale.ROOT)
        return when (ext) {
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "webp" -> "image/webp"
            "gif" -> "image/gif"
            "bmp" -> "image/bmp"
            "avif" -> "image/avif"
            else -> null
        }
    }

    private fun cleanupOldFiles(dir: File) {
        val cutoff = System.currentTimeMillis() - 60L * 60L * 1000L
        dir.listFiles()?.forEach { file ->
            if (file.lastModified() < cutoff) runCatching { file.delete() }
        }
    }
}
