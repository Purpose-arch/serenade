package dev.purpose.serenade.media.update

import android.util.Log
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request

@Serializable
data class GitHubReleaseInfo(
    @SerialName("tag_name") val tagName: String,
    @SerialName("html_url") val htmlUrl: String,
    val name: String = "",
)

/**
 * Quiet GitHub Releases update checker (manual or max once per 24h).
 * Pass the configured release API endpoint from app settings / BuildConfig.
 */
object GitHubUpdateChecker {
    private const val TAG = "serenade.update"
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun checkLatest(
        currentVersion: String,
        endpointUrl: String,
    ): GitHubReleaseInfo? = withContext(Dispatchers.IO) {
        if (endpointUrl.isBlank()) return@withContext null
        val client = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .build()

        runCatching {
            val req = Request.Builder()
                .url(endpointUrl)
                .header("Accept", "application/vnd.github+json")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val body = resp.body?.string().orEmpty()
                val release = json.decodeFromString<GitHubReleaseInfo>(body)
                if (isNewerVersion(release.tagName, currentVersion)) release else null
            }
        }.onFailure { err ->
            Log.d(TAG, "Update check skipped: ${err.message}")
        }.getOrNull()
    }

    fun isNewerVersion(remoteTag: String, currentVersion: String): Boolean {
        val remote = remoteTag.removePrefix("v").substringBefore('-').split('.').mapNotNull { it.toIntOrNull() }
        val local = currentVersion.removePrefix("v").substringBefore('-').split('.').mapNotNull { it.toIntOrNull() }
        val len = maxOf(remote.size, local.size)
        for (i in 0 until len) {
            val r = remote.getOrElse(i) { 0 }
            val l = local.getOrElse(i) { 0 }
            if (r > l) return true
            if (r < l) return false
        }
        return false
    }
}
