package dev.purpose.serenade.media.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.content.FileProvider
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request

@Serializable
data class GitHubReleaseAsset(
    val name: String = "",
    @SerialName("browser_download_url") val browserDownloadUrl: String = "",
)

@Serializable
data class GitHubReleaseInfo(
    @SerialName("tag_name") val tagName: String,
    @SerialName("html_url") val htmlUrl: String,
    val name: String = "",
    val assets: List<GitHubReleaseAsset> = emptyList(),
) {
    val apkDownloadUrl: String?
        get() = assets.firstOrNull { asset ->
            asset.name.endsWith(".apk", ignoreCase = true) &&
                asset.name.contains("arm64", ignoreCase = true)
        }?.browserDownloadUrl
            ?: assets.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) }?.browserDownloadUrl
}

sealed interface UpdateCheckResult {
    data class Available(val release: GitHubReleaseInfo) : UpdateCheckResult
    data class UpToDate(val latestTag: String?) : UpdateCheckResult
    data class Error(val message: String) : UpdateCheckResult
}

/**
 * GitHub Releases auto-updater: checks latest release, downloads arm64 APK atomically, and opens installer.
 */
object GitHubUpdateChecker {
    private const val TAG = "serenade.update"
    private val json = Json { ignoreUnknownKeys = true }
    private val SAFE_TAG_REGEX = Regex("[^a-zA-Z0-9._-]")

    private val metaClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .followRedirects(true)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    private val downloadClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .followRedirects(true)
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .build()
    }

    suspend fun checkLatest(
        currentVersion: String,
        endpointUrl: String,
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        if (endpointUrl.isBlank()) {
            return@withContext UpdateCheckResult.Error("не указан репозиторий")
        }
        try {
            val req = Request.Builder()
                .url(endpointUrl)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "serenade-android/$currentVersion")
                .header("X-GitHub-Api-Version", "2022-11-28")
                .build()
            metaClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    val reason = when (resp.code) {
                        403 -> "превышен лимит запросов"
                        404 -> "релизы не найдены"
                        else -> "ошибка сервера (${resp.code})"
                    }
                    Log.w(TAG, "Update check HTTP ${resp.code}: $endpointUrl")
                    return@use UpdateCheckResult.Error(reason)
                }
                val body = resp.body?.string().orEmpty()
                if (body.isBlank()) {
                    return@use UpdateCheckResult.Error("пустой ответ сервера")
                }
                val release = json.decodeFromString<GitHubReleaseInfo>(body)
                if (isNewerVersion(release.tagName, currentVersion)) {
                    UpdateCheckResult.Available(release)
                } else {
                    UpdateCheckResult.UpToDate(release.tagName)
                }
            }
        } catch (err: Exception) {
            Log.w(TAG, "Update check failed: ${err.message}")
            UpdateCheckResult.Error("нет соединения")
        }
    }

    suspend fun downloadApk(
        context: Context,
        downloadUrl: String,
        tagName: String,
        currentVersion: String = "0.1.0",
    ): File? = withContext(Dispatchers.IO) {
        if (downloadUrl.isBlank()) return@withContext null
        runCatching {
            val dir = File(context.cacheDir, "updates").apply { mkdirs() }
            dir.listFiles()?.forEach { it.delete() }
            val safeTag = tagName.replace(SAFE_TAG_REGEX, "_")
            val tmpTarget = File(dir, "serenade-$safeTag.apk.tmp")
            val target = File(dir, "serenade-$safeTag.apk")
            val req = Request.Builder()
                .url(downloadUrl)
                .header("Accept", "application/octet-stream")
                .header("User-Agent", "serenade-android/$currentVersion")
                .build()
            downloadClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val body = resp.body ?: return@use null
                body.byteStream().use { input ->
                    tmpTarget.outputStream().use { output ->
                        input.copyTo(output, bufferSize = 64 * 1024)
                    }
                }
            }
            if (!tmpTarget.exists() || tmpTarget.length() <= 0L) {
                tmpTarget.delete()
                return@runCatching null
            }
            if (!tmpTarget.renameTo(target)) {
                target.delete()
                if (!tmpTarget.renameTo(target)) return@runCatching null
            }
            target.takeIf { it.exists() && it.length() > 0L }
        }.onFailure { err ->
            Log.w(TAG, "APK download failed: ${err.message}")
        }.getOrNull()
    }

    fun installApk(context: Context, apkFile: File): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            val settingsIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}"),
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(settingsIntent) }
            return false
        }

        return runCatching {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile,
            )
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(installIntent)
            true
        }.onFailure { err ->
            Log.w(TAG, "APK install failed: ${err.message}")
        }.getOrDefault(false)
    }

    fun isNewerVersion(remoteTag: String, currentVersion: String): Boolean {
        val remoteClean = remoteTag.trim().removePrefix("v").removePrefix("V")
        val localClean = currentVersion.trim().removePrefix("v").removePrefix("V")
        val remoteCore = remoteClean.substringBefore('-').split('.').mapNotNull { it.toIntOrNull() }
        val localCore = localClean.substringBefore('-').split('.').mapNotNull { it.toIntOrNull() }
        val len = maxOf(remoteCore.size, localCore.size)
        for (i in 0 until len) {
            val r = remoteCore.getOrElse(i) { 0 }
            val l = localCore.getOrElse(i) { 0 }
            if (r > l) return true
            if (r < l) return false
        }
        val remotePre = remoteClean.substringAfter('-', "")
        val localPre = localClean.substringAfter('-', "")
        if (remotePre.isEmpty() && localPre.isNotEmpty()) return true
        if (remotePre.isNotEmpty() && localPre.isEmpty()) return false
        val remoteBeta = remotePre.substringAfterLast('.').toIntOrNull()
        val localBeta = localPre.substringAfterLast('.').toIntOrNull()
        if (remoteBeta != null && localBeta != null && remotePre.substringBeforeLast('.') == localPre.substringBeforeLast('.')) {
            return remoteBeta > localBeta
        }
        return remotePre > localPre
    }
}
