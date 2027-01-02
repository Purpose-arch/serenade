package dev.purpose.serenade.media.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import androidx.core.content.FileProvider
import java.io.File
import java.security.MessageDigest
import java.util.Locale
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
    val size: Long = -1L,
    val digest: String? = null,
)

@Serializable
data class GitHubReleaseInfo(
    @SerialName("tag_name") val tagName: String,
    @SerialName("html_url") val htmlUrl: String,
    val name: String = "",
    val body: String = "",
    val prerelease: Boolean = false,
    val draft: Boolean = false,
    val assets: List<GitHubReleaseAsset> = emptyList(),
) {
    val preferredApkAsset: GitHubReleaseAsset?
        get() = assets.firstOrNull { asset ->
            asset.name.endsWith(".apk", ignoreCase = true) &&
                asset.name.contains("arm64", ignoreCase = true)
        } ?: assets.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) }

    val apkDownloadUrl: String?
        get() = preferredApkAsset?.browserDownloadUrl
}

sealed interface UpdateCheckResult {
    data class Available(val release: GitHubReleaseInfo) : UpdateCheckResult
    data class UpToDate(val latestTag: String?) : UpdateCheckResult
    data class Error(val message: String) : UpdateCheckResult
}

/**
 * GitHub Releases in-app updater supporting both stable and beta (prerelease) builds.
 * Queries `/releases?per_page=30` with ETag (`If-None-Match`) caching, enforces HTTPS without
 * SSL downgrade redirects, uses SHA-256 cache keys, and verifies APK signing certificate
 * parity with the currently installed app before launching the package installer.
 */
object GitHubUpdateChecker {
    private const val TAG = "serenade.update"
    private const val PREFS_NAME = "serenade_update_cache"
    private val json = Json { ignoreUnknownKeys = true }
    private val SAFE_TAG_REGEX = Regex("[^a-zA-Z0-9._-]")
    private val PRE_STAGE_REGEX = Regex("^([a-zA-Z]+)[.-]?(\\d+)?$")

    private val metaClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .followRedirects(true)
            .followSslRedirects(false)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    private val downloadClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .followRedirects(true)
            .followSslRedirects(false)
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(90, TimeUnit.SECONDS)
            .build()
    }

    private fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(Locale.ROOT, it) }
    }

    suspend fun checkLatest(
        currentVersion: String,
        repoSlugOrUrl: String,
        includeBetas: Boolean = true,
        context: Context? = null,
        forceRefresh: Boolean = false,
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        val trimmed = repoSlugOrUrl.trim()
        if (trimmed.isBlank()) {
            return@withContext UpdateCheckResult.Error("repository is not set")
        }
        val endpointUrl = if (trimmed.startsWith("https://", ignoreCase = true)) {
            trimmed
        } else if (trimmed.startsWith("http://", ignoreCase = true)) {
            return@withContext UpdateCheckResult.Error("insecure update url rejected")
        } else {
            "https://api.github.com/repos/${trimmed.trim('/')}/releases?per_page=30"
        }

        val prefs = context?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val cacheKey = sha256Hex(endpointUrl).take(24)
        val cachedEtag = prefs?.getString("etag_$cacheKey", null)
        val cachedBody = prefs?.getString("body_$cacheKey", null)

        try {
            val reqBuilder = Request.Builder()
                .url(endpointUrl)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "serenade-android/$currentVersion")
                .header("X-GitHub-Api-Version", "2022-11-28")
            if (forceRefresh) {
                reqBuilder.header("Cache-Control", "no-cache")
            } else if (!cachedEtag.isNullOrBlank() && !cachedBody.isNullOrBlank()) {
                reqBuilder.header("If-None-Match", cachedEtag)
            }
            metaClient.newCall(reqBuilder.build()).execute().use { resp ->
                if (resp.code == 304 && !cachedBody.isNullOrBlank()) {
                    return@use evaluateJsonBody(cachedBody, currentVersion, includeBetas)
                }
                if (resp.code == 403 || resp.code == 429) {
                    Log.w(TAG, "Update check rate limited (${resp.code}): $endpointUrl")
                    if (!cachedBody.isNullOrBlank()) {
                        val cachedResult = evaluateJsonBody(cachedBody, currentVersion, includeBetas)
                        if (cachedResult !is UpdateCheckResult.Error) return@use cachedResult
                    }
                    val resetEpochSec = resp.header("X-RateLimit-Reset")?.toLongOrNull()
                    val mins = resetEpochSec?.let {
                        ((it * 1000L - System.currentTimeMillis()) / 60_000L).coerceAtLeast(1L)
                    }
                    val msg = if (mins != null) "rate limit, retry in ${mins}m" else "github rate limit exceeded"
                    return@use UpdateCheckResult.Error(msg)
                }
                if (!resp.isSuccessful) {
                    val reason = when (resp.code) {
                        404 -> "releases not found"
                        else -> "server error (${resp.code})"
                    }
                    Log.w(TAG, "Update check HTTP ${resp.code}: $endpointUrl")
                    return@use UpdateCheckResult.Error(reason)
                }
                val body = resp.body?.string().orEmpty().trim()
                if (body.isBlank()) {
                    return@use UpdateCheckResult.Error("empty server response")
                }
                val newEtag = resp.header("ETag")
                if (prefs != null) {
                    val editor = prefs.edit().putString("body_$cacheKey", body)
                    if (!newEtag.isNullOrBlank()) editor.putString("etag_$cacheKey", newEtag)
                    editor.apply()
                }
                evaluateJsonBody(body, currentVersion, includeBetas)
            }
        } catch (err: Exception) {
            Log.w(TAG, "Update check failed: ${err.message}")
            if (!cachedBody.isNullOrBlank()) {
                val cachedResult = evaluateJsonBody(cachedBody, currentVersion, includeBetas)
                if (cachedResult !is UpdateCheckResult.Error) return@withContext cachedResult
            }
            UpdateCheckResult.Error("no connection")
        }
    }

    private fun evaluateJsonBody(
        body: String,
        currentVersion: String,
        includeBetas: Boolean,
    ): UpdateCheckResult = runCatching {
        val candidates = if (body.startsWith("[")) {
            json.decodeFromString<List<GitHubReleaseInfo>>(body)
        } else {
            listOf(json.decodeFromString<GitHubReleaseInfo>(body))
        }

        val published = candidates
            .filter { !it.draft }
            .filter { it.apkDownloadUrl != null || it.htmlUrl.isNotBlank() }
        val eligible = published.filter { includeBetas || !it.prerelease }

        val latest = eligible.maxWithOrNull { a, b -> compareVersions(a.tagName, b.tagName) }
            ?: return@runCatching if (!includeBetas && published.any { it.prerelease }) {
                UpdateCheckResult.Error("no stable release yet (enable beta updates)")
            } else {
                UpdateCheckResult.UpToDate(null)
            }

        if (isNewerVersion(latest.tagName, currentVersion)) {
            UpdateCheckResult.Available(latest)
        } else {
            UpdateCheckResult.UpToDate(latest.tagName)
        }
    }.getOrElse {
        UpdateCheckResult.Error("invalid update data")
    }

    suspend fun downloadApk(
        context: Context,
        downloadUrl: String,
        tagName: String,
        currentVersion: String = "0.1.0",
        expectedSha256: String? = null,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit = { _, _ -> },
    ): File? = withContext(Dispatchers.IO) {
        if (!downloadUrl.startsWith("https://", ignoreCase = true)) {
            Log.w(TAG, "Rejected non-HTTPS APK download URL")
            return@withContext null
        }
        runCatching {
            val dir = File(context.cacheDir, "updates").apply { mkdirs() }
            dir.listFiles()?.forEach { it.delete() }
            val safeTag = tagName.replace(SAFE_TAG_REGEX, "_")
            val tmpTarget = File(dir, "serenade-$safeTag.apk.tmp")
            val target = File(dir, "serenade-$safeTag.apk")
            val digest = MessageDigest.getInstance("SHA-256")
            val req = Request.Builder()
                .url(downloadUrl)
                .header("Accept", "application/octet-stream")
                .header("User-Agent", "serenade-android/$currentVersion")
                .build()
            downloadClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val body = resp.body ?: return@use null
                val totalBytes = body.contentLength()
                var downloaded = 0L
                var lastEmitMs = SystemClock.elapsedRealtime()
                onProgress(0L, totalBytes)
                body.byteStream().use { input ->
                    tmpTarget.outputStream().use { output ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            val read = input.read(buf)
                            if (read <= 0) break
                            digest.update(buf, 0, read)
                            output.write(buf, 0, read)
                            downloaded += read
                            val now = SystemClock.elapsedRealtime()
                            if (now - lastEmitMs >= 100L) {
                                lastEmitMs = now
                                onProgress(downloaded, totalBytes)
                            }
                        }
                    }
                }
                onProgress(downloaded, if (totalBytes > 0) totalBytes else downloaded)
            }
            if (!tmpTarget.exists() || tmpTarget.length() <= 0L) {
                tmpTarget.delete()
                return@runCatching null
            }
            val expectedHex = expectedSha256
                ?.removePrefix("sha256:")
                ?.trim()
                ?.lowercase(Locale.ROOT)
                ?.takeIf { it.length == 64 }
            if (expectedHex != null) {
                val actualHex = digest.digest().joinToString("") { "%02x".format(Locale.ROOT, it) }
                if (actualHex != expectedHex) {
                    Log.e(TAG, "APK SHA-256 mismatch: expected=$expectedHex actual=$actualHex")
                    tmpTarget.delete()
                    return@runCatching null
                }
            }
            if (!verifyApkSignatureMatchesInstalled(context, tmpTarget)) {
                Log.e(TAG, "APK signing certificate does not match installed app")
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

    @Suppress("DEPRECATION")
    private fun verifyApkSignatureMatchesInstalled(context: Context, apkFile: File): Boolean = runCatching {
        val pm = context.packageManager
        val installedSigs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
                .signingInfo
                ?.apkContentsSigners
                ?.map { it.toByteArray() }
        } else {
            pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)
                .signatures
                ?.map { it.toByteArray() }
        }.orEmpty()
        if (installedSigs.isEmpty()) return@runCatching false

        val archiveInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.GET_SIGNING_CERTIFICATES)
        } else {
            pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.GET_SIGNATURES)
        } ?: return@runCatching false

        if (archiveInfo.packageName != context.packageName) return@runCatching false

        val archiveSigs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            archiveInfo.signingInfo?.apkContentsSigners?.map { it.toByteArray() }
        } else {
            archiveInfo.signatures?.map { it.toByteArray() }
        }.orEmpty()
        if (archiveSigs.isEmpty()) return@runCatching false

        val installedHashes = installedSigs.map { MessageDigest.getInstance("SHA-256").digest(it).contentToString() }.toSet()
        val archiveHashes = archiveSigs.map { MessageDigest.getInstance("SHA-256").digest(it).contentToString() }.toSet()
        installedHashes == archiveHashes
    }.onFailure { err ->
        Log.w(TAG, "APK signature verification error: ${err.message}")
    }.getOrDefault(false)

    fun installApk(context: Context, apkFile: File): Boolean {
        if (!verifyApkSignatureMatchesInstalled(context, apkFile)) {
            Log.e(TAG, "Refusing to install APK with unverified or mismatched signature")
            return false
        }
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

    fun isNewerVersion(remoteTag: String, currentVersion: String): Boolean =
        compareVersions(remoteTag, currentVersion) > 0

    fun compareVersions(a: String, b: String): Int {
        val cleanA = a.trim().removePrefix("v").removePrefix("V").substringBefore('+')
        val cleanB = b.trim().removePrefix("v").removePrefix("V").substringBefore('+')
        val coreA = cleanA.substringBefore('-').split('.').mapNotNull { it.toIntOrNull() }
        val coreB = cleanB.substringBefore('-').split('.').mapNotNull { it.toIntOrNull() }
        val len = maxOf(coreA.size, coreB.size)
        for (i in 0 until len) {
            val va = coreA.getOrElse(i) { 0 }
            val vb = coreB.getOrElse(i) { 0 }
            if (va != vb) return va.compareTo(vb)
        }
        val preA = cleanA.substringAfter('-', "")
        val preB = cleanB.substringAfter('-', "")
        if (preA.isEmpty() && preB.isEmpty()) return 0
        if (preA.isEmpty()) return 1 // stable > prerelease
        if (preB.isEmpty()) return -1

        val matchA = PRE_STAGE_REGEX.matchEntire(preA)
        val matchB = PRE_STAGE_REGEX.matchEntire(preB)
        if (matchA != null && matchB != null) {
            val stageRank = { s: String ->
                when (s.lowercase(Locale.ROOT)) {
                    "alpha", "a" -> 1
                    "beta", "b" -> 2
                    "rc" -> 3
                    else -> 0
                }
            }
            val rA = stageRank(matchA.groupValues[1])
            val rB = stageRank(matchB.groupValues[1])
            if (rA != rB) return rA.compareTo(rB)
            val nA = matchA.groupValues[2].toIntOrNull() ?: 0
            val nB = matchB.groupValues[2].toIntOrNull() ?: 0
            if (nA != nB) return nA.compareTo(nB)
        }
        return preA.compareTo(preB)
    }
}
