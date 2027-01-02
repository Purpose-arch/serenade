package dev.purpose.serenade.media.download

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ContentValues
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Environment
import android.os.SystemClock
import android.provider.MediaStore
import android.util.Log
import android.webkit.CookieManager
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ForegroundInfo
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dev.purpose.serenade.data.repository.BrowserRepository
import java.io.File
import java.io.FileOutputStream
import java.net.URLDecoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Custom OkHttp + WorkManager background downloader persisting files into Downloads/MediaStore
 * with:
 * - In-memory transient Cookie / Referer / User-Agent forwarding (never persisted in WorkManager SQLite)
 * - RFC 5987 `filename*=UTF-8''...` Content-Disposition decoding (preserving literal `+`)
 * - 64KB streaming buffer, foreground progress notification, and throttled Room 3.0 progress updates
 */
class DownloadWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val url = inputData.getString(KEY_URL) ?: return@withContext Result.failure()
        val downloadId = inputData.getLong(KEY_DOWNLOAD_ID, -1L)
        val repo = BrowserRepository(applicationContext)

        if (!url.startsWith("https://", ignoreCase = true) && !url.startsWith("http://", ignoreCase = true)) {
            if (downloadId >= 0) pendingHeaders.remove(downloadId)
            if (downloadId >= 0) runCatching { repo.updateDownload(downloadId, 0, -1, "failed") }
            return@withContext Result.failure()
        }

        val rawName = inputData.getString(KEY_FILE_NAME) ?: "download.bin"
        val fileName = sanitizeFileName(rawName)
        val mimeType = inputData.getString(KEY_MIME_TYPE)?.ifBlank { null } ?: "application/octet-stream"
        val transientHeaders = if (downloadId >= 0) pendingHeaders.remove(downloadId) else null
        val userAgent = transientHeaders?.userAgent
        val cookie = transientHeaders?.cookie?.takeIf { it.isNotBlank() }
            ?: runCatching { CookieManager.getInstance().getCookie(url) }.getOrNull()
        val referer = transientHeaders?.referer

        val reqBuilder = Request.Builder().url(url)
        if (!userAgent.isNullOrBlank()) reqBuilder.header("User-Agent", userAgent)
        if (!cookie.isNullOrBlank()) reqBuilder.header("Cookie", cookie)
        if (!referer.isNullOrBlank()) reqBuilder.header("Referer", referer)

        return@withContext runCatching {
            sharedClient.newCall(reqBuilder.build()).execute().use { response ->
                if (!response.isSuccessful) {
                    if (downloadId >= 0) runCatching { repo.updateDownload(downloadId, 0, -1, "failed") }
                    return@use Result.failure()
                }
                val body = response.body ?: return@use Result.failure()
                val headerFileName = parseContentDispositionFilename(response.header("Content-Disposition"))
                val effectiveName = if (!headerFileName.isNullOrBlank()) sanitizeFileName(headerFileName) else fileName
                val total = body.contentLength()
                if (downloadId >= 0) {
                    runCatching { repo.updateDownload(downloadId, 0L, total, "downloading") }
                }
                runCatching { setForeground(createForegroundInfo(downloadId, effectiveName, 0L, total)) }
                val (savedUri, downloadedBytes) = saveStream(effectiveName, mimeType, body.byteStream()) { bytes ->
                    if (downloadId >= 0) {
                        runCatching { repo.updateDownload(downloadId, bytes, total, "downloading") }
                    }
                    runCatching { setForeground(createForegroundInfo(downloadId, effectiveName, bytes, total)) }
                }
                if (isStopped) {
                    if (downloadId >= 0) runCatching { repo.updateDownload(downloadId, downloadedBytes, total, "cancelled") }
                    return@use Result.failure()
                }
                if (savedUri == null) {
                    if (downloadId >= 0) runCatching { repo.updateDownload(downloadId, 0, -1, "failed") }
                    return@use Result.failure()
                }
                if (downloadId >= 0) {
                    val finalTotal = if (total > 0) total else downloadedBytes
                    runCatching { repo.updateDownload(downloadId, downloadedBytes, finalTotal, "completed", savedUri) }
                }
                Result.success()
            }
        }.onFailure { err ->
            Log.e(TAG, "Download failed for $url: ${err.message}")
            if (downloadId >= 0) runCatching { repo.updateDownload(downloadId, 0, -1, "failed") }
        }.getOrDefault(Result.failure())
    }

    private fun createForegroundInfo(
        downloadId: Long,
        fileName: String,
        downloadedBytes: Long,
        totalBytes: Long,
    ): ForegroundInfo {
        val mgr = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && mgr?.getNotificationChannel(NOTIFICATION_CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                NOTIFICATION_CHANNEL_ID,
                "downloads",
                NotificationManager.IMPORTANCE_LOW,
            )
            mgr?.createNotificationChannel(channel)
        }
        val max = if (totalBytes > 0L) 100 else 0
        val progress = if (totalBytes > 0L) ((downloadedBytes * 100L) / totalBytes).toInt().coerceIn(0, 100) else 0
        val notification = NotificationCompat.Builder(applicationContext, NOTIFICATION_CHANNEL_ID)
            .setContentTitle(fileName)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(max, progress, totalBytes <= 0L)
            .build()
        val notificationId = if (downloadId >= 0L) (NOTIFICATION_BASE_ID + (downloadId % 1000L).toInt()) else NOTIFICATION_BASE_ID
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(notificationId, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(notificationId, notification)
        }
    }

    private suspend fun saveStream(
        fileName: String,
        mimeType: String,
        input: java.io.InputStream,
        onProgress: suspend (Long) -> Unit,
    ): Pair<String?, Long> {
        val buffer = ByteArray(STREAM_BUFFER_BYTES)
        var totalRead = 0L
        var lastEmitBytes = 0L
        var lastEmitTimeMs = SystemClock.elapsedRealtime()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, mimeType)
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = applicationContext.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return null to 0L
            return try {
                val out = resolver.openOutputStream(uri)
                    ?: throw IllegalStateException("Cannot open MediaStore output stream")
                var cancelled = false
                out.use { stream ->
                    while (true) {
                        if (isStopped) {
                            cancelled = true
                            break
                        }
                        val read = input.read(buffer)
                        if (read <= 0) break
                        stream.write(buffer, 0, read)
                        totalRead += read
                        val now = SystemClock.elapsedRealtime()
                        if (totalRead - lastEmitBytes >= PROGRESS_STEP_BYTES && now - lastEmitTimeMs >= PROGRESS_STEP_MS) {
                            lastEmitBytes = totalRead
                            lastEmitTimeMs = now
                            onProgress(totalRead)
                        }
                    }
                }
                if (cancelled) {
                    runCatching { resolver.delete(uri, null, null) }
                    return null to totalRead
                }
                val doneValues = ContentValues().apply {
                    put(MediaStore.Downloads.IS_PENDING, 0)
                }
                resolver.update(uri, doneValues, null, null)
                uri.toString() to totalRead
            } catch (err: Exception) {
                runCatching { resolver.delete(uri, null, null) }
                throw err
            }
        } else {
            val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            dir.mkdirs()
            val file = uniqueLegacyFile(dir, fileName)
            return try {
                var cancelled = false
                FileOutputStream(file).use { out ->
                    while (true) {
                        if (isStopped) {
                            cancelled = true
                            break
                        }
                        val read = input.read(buffer)
                        if (read <= 0) break
                        out.write(buffer, 0, read)
                        totalRead += read
                        val now = SystemClock.elapsedRealtime()
                        if (totalRead - lastEmitBytes >= PROGRESS_STEP_BYTES && now - lastEmitTimeMs >= PROGRESS_STEP_MS) {
                            lastEmitBytes = totalRead
                            lastEmitTimeMs = now
                            onProgress(totalRead)
                        }
                    }
                }
                if (cancelled) {
                    runCatching { file.delete() }
                    return null to totalRead
                }
                file.toURI().toString() to totalRead
            } catch (err: Exception) {
                runCatching { file.delete() }
                throw err
            }
        }
    }

    private fun uniqueLegacyFile(dir: File, fileName: String): File {
        var candidate = File(dir, fileName)
        if (!candidate.exists()) return candidate
        val base = fileName.substringBeforeLast('.')
        val ext = if (fileName.contains('.')) "." + fileName.substringAfterLast('.') else ""
        var index = 1
        while (candidate.exists()) {
            candidate = File(dir, "$base ($index)$ext")
            index++
        }
        return candidate
    }

    private fun sanitizeFileName(raw: String): String {
        val cleaned = raw
            .replace(INVALID_FILE_CHARS_REGEX, "_")
            .replace("..", "_")
            .trim()
            .trimStart('.')
            .trimEnd('.', ' ')
        if (cleaned.isBlank()) return "download.bin"
        if (cleaned.length <= MAX_FILE_NAME_LENGTH) return cleaned
        val ext = if (cleaned.contains('.')) "." + cleaned.substringAfterLast('.').take(16) else ""
        val baseMax = (MAX_FILE_NAME_LENGTH - ext.length).coerceAtLeast(1)
        return cleaned.substringBeforeLast('.').take(baseMax).trimEnd('.', ' ') + ext
    }

    private data class RequestHeaders(
        val userAgent: String?,
        val cookie: String?,
        val referer: String?,
    )

    companion object {
        private const val TAG = "serenade.download"
        private const val NOTIFICATION_CHANNEL_ID = "serenade_downloads"
        private const val NOTIFICATION_BASE_ID = 42_000
        private const val STREAM_BUFFER_BYTES = 64 * 1024
        private const val PROGRESS_STEP_BYTES = 32L * 1024L
        private const val PROGRESS_STEP_MS = 180L
        private const val MAX_FILE_NAME_LENGTH = 120
        private val INVALID_FILE_CHARS_REGEX = Regex("[/\\\\:*?\"<>|\\u0000]")
        private val RFC5987_REGEX = Regex("""filename\*\s*=\s*(?:UTF-8|utf-8)''([^;\r\n]+)""")
        private val PLAIN_FILENAME_REGEX = Regex("""filename\s*=\s*"?([^";\r\n]+)"?""", RegexOption.IGNORE_CASE)
        private val pendingHeaders = ConcurrentHashMap<Long, RequestHeaders>()

        const val KEY_URL = "url"
        const val KEY_FILE_NAME = "file_name"
        const val KEY_MIME_TYPE = "mime_type"
        const val KEY_DOWNLOAD_ID = "download_id"

        fun parseContentDispositionFilename(header: String?): String? {
            if (header.isNullOrBlank()) return null
            RFC5987_REGEX.find(header)?.groupValues?.getOrNull(1)?.let { encoded ->
                val normalized = encoded.trim().replace("+", "%2B")
                val decoded = runCatching { URLDecoder.decode(normalized, "UTF-8") }.getOrNull()
                if (!decoded.isNullOrBlank()) return decoded
            }
            return PLAIN_FILENAME_REGEX.find(header)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }
        }

        private val sharedClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(20, TimeUnit.SECONDS)
                .readTimeout(60, TimeUnit.SECONDS)
                .followRedirects(false)
                .followSslRedirects(false)
                .addInterceptor(DownloadRedirectInterceptor())
                .build()
        }

        fun enqueue(
            context: Context,
            downloadId: Long,
            url: String,
            fileName: String,
            mimeType: String,
            userAgent: String? = null,
            cookie: String? = null,
            referer: String? = null,
        ) {
            if (downloadId >= 0 && (!userAgent.isNullOrBlank() || !cookie.isNullOrBlank() || !referer.isNullOrBlank())) {
                pendingHeaders[downloadId] = RequestHeaders(userAgent, cookie, referer)
            }
            val data = Data.Builder()
                .putLong(KEY_DOWNLOAD_ID, downloadId)
                .putString(KEY_URL, url)
                .putString(KEY_FILE_NAME, fileName)
                .putString(KEY_MIME_TYPE, mimeType)
                .build()
            val req = OneTimeWorkRequestBuilder<DownloadWorker>()
                .setInputData(data)
                .build()
            WorkManager.getInstance(context).enqueue(req)
        }
    }
}
