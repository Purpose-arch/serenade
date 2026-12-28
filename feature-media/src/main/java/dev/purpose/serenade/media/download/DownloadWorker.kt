package dev.purpose.serenade.media.download

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dev.purpose.serenade.data.repository.BrowserRepository
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Custom OkHttp + WorkManager background downloader persisting files into Downloads/MediaStore
 * and updating progress inside Room 3.0.
 */
class DownloadWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val url = inputData.getString(KEY_URL) ?: return@withContext Result.failure()
        val rawName = inputData.getString(KEY_FILE_NAME) ?: "download.bin"
        val fileName = sanitizeFileName(rawName)
        val mimeType = inputData.getString(KEY_MIME_TYPE)?.ifBlank { null } ?: "application/octet-stream"
        val downloadId = inputData.getLong(KEY_DOWNLOAD_ID, -1L)
        val userAgent = inputData.getString(KEY_USER_AGENT)

        val repo = BrowserRepository(applicationContext)
        val reqBuilder = Request.Builder().url(url)
        if (!userAgent.isNullOrBlank()) reqBuilder.header("User-Agent", userAgent)

        return@withContext runCatching {
            sharedClient.newCall(reqBuilder.build()).execute().use { response ->
                if (!response.isSuccessful) {
                    if (downloadId >= 0) repo.updateDownload(downloadId, 0, -1, "failed")
                    return@use Result.failure()
                }
                val body = response.body ?: return@use Result.failure()
                val total = body.contentLength()
                val (savedUri, downloadedBytes) = saveStream(fileName, mimeType, body.byteStream()) { bytes ->
                    if (downloadId >= 0) {
                        repo.updateDownload(downloadId, bytes, total, "downloading")
                    }
                }
                if (isStopped) {
                    if (downloadId >= 0) repo.updateDownload(downloadId, downloadedBytes, total, "cancelled")
                    return@use Result.failure()
                }
                if (savedUri == null) {
                    if (downloadId >= 0) repo.updateDownload(downloadId, 0, -1, "failed")
                    return@use Result.failure()
                }
                if (downloadId >= 0) {
                    val finalTotal = if (total > 0) total else downloadedBytes
                    repo.updateDownload(downloadId, downloadedBytes, finalTotal, "completed", savedUri)
                }
                Result.success()
            }
        }.onFailure { err ->
            Log.e(TAG, "Download failed for $url: ${err.message}")
            if (downloadId >= 0) repo.updateDownload(downloadId, 0, -1, "failed")
        }.getOrDefault(Result.failure())
    }

    private suspend fun saveStream(
        fileName: String,
        mimeType: String,
        input: java.io.InputStream,
        onProgress: suspend (Long) -> Unit,
    ): Pair<String?, Long> {
        val buffer = ByteArray(16 * 1024)
        var totalRead = 0L
        var lastEmit = 0L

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
                out.use { stream ->
                    while (true) {
                        if (isStopped) {
                            runCatching { resolver.delete(uri, null, null) }
                            return null to totalRead
                        }
                        val read = input.read(buffer)
                        if (read <= 0) break
                        stream.write(buffer, 0, read)
                        totalRead += read
                        if (totalRead - lastEmit > 128 * 1024L) {
                            lastEmit = totalRead
                            onProgress(totalRead)
                        }
                    }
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
            val file = File(dir, fileName)
            return try {
                FileOutputStream(file).use { out ->
                    while (true) {
                        if (isStopped) {
                            runCatching { file.delete() }
                            return null to totalRead
                        }
                        val read = input.read(buffer)
                        if (read <= 0) break
                        out.write(buffer, 0, read)
                        totalRead += read
                        if (totalRead - lastEmit > 128 * 1024L) {
                            lastEmit = totalRead
                            onProgress(totalRead)
                        }
                    }
                }
                file.toURI().toString() to totalRead
            } catch (err: Exception) {
                runCatching { file.delete() }
                throw err
            }
        }
    }

    private fun sanitizeFileName(raw: String): String =
        raw.replace(Regex("[/\\\\:*?\"<>|\\u0000]"), "_").replace("..", "_").trim().ifBlank { "download.bin" }

    companion object {
        private const val TAG = "serenade.download"
        const val KEY_URL = "url"
        const val KEY_FILE_NAME = "file_name"
        const val KEY_MIME_TYPE = "mime_type"
        const val KEY_DOWNLOAD_ID = "download_id"
        const val KEY_USER_AGENT = "user_agent"

        private val sharedClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(20, TimeUnit.SECONDS)
                .readTimeout(60, TimeUnit.SECONDS)
                .followRedirects(true)
                .build()
        }

        fun enqueue(
            context: Context,
            downloadId: Long,
            url: String,
            fileName: String,
            mimeType: String,
            userAgent: String? = null,
        ) {
            val data = Data.Builder()
                .putLong(KEY_DOWNLOAD_ID, downloadId)
                .putString(KEY_URL, url)
                .putString(KEY_FILE_NAME, fileName)
                .putString(KEY_MIME_TYPE, mimeType)
                .putString(KEY_USER_AGENT, userAgent)
                .build()
            val req = OneTimeWorkRequestBuilder<DownloadWorker>()
                .setInputData(data)
                .build()
            WorkManager.getInstance(context).enqueue(req)
        }
    }
}
