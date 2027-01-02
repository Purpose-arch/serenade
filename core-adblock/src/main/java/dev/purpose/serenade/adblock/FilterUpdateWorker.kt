package dev.purpose.serenade.adblock

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import dev.purpose.serenade.data.repository.BrowserRepository
import java.io.File
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Downloads enabled default & custom filter lists, compiles them atomically into
 * `engine.dat.tmp` -> `engine.dat` (preserving `resources.json` scriptlets & redirects),
 * updates list metadata in Room, and hot-swaps the active Rust engine.
 */
class FilterUpdateWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val repo = BrowserRepository(applicationContext)
        repo.ensureDefaultFilterLists()
        val lists = repo.getEnabledFilterLists()
        if (lists.isEmpty()) {
            return@withContext Result.success(
                workDataOf(
                    KEY_RESULT_LISTS to 0,
                    KEY_RESULT_RULES to 0,
                    KEY_KEPT_BUNDLED to false,
                ),
            )
        }

        val downloaded = mutableListOf<String>()
        val downloadedTrustFlags = mutableListOf<Boolean>()
        val pendingMeta = mutableListOf<Pair<Long, Int>>()
        var combinedChars = 0L

        for (list in lists) {
            if (isStopped) return@withContext Result.retry()
            if (!list.url.startsWith("https://", ignoreCase = true)) {
                Log.w(TAG, "Skipping non-HTTPS filter list ${list.name}: ${list.url}")
                continue
            }
            if (combinedChars >= MAX_COMBINED_CHARS) {
                Log.w(TAG, "Combined filter list budget reached; skipping ${list.name}")
                break
            }
            runCatching {
                val req = Request.Builder()
                    .url(list.url)
                    .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) Serenade/filter-updater")
                    .header("Accept", "text/plain, */*")
                    .build()
                sharedClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        Log.w(TAG, "HTTP ${resp.code} for filter list ${list.name} (${list.url})")
                        return@use
                    }
                    val responseBody = resp.body ?: return@use
                    val declaredLen = responseBody.contentLength()
                    if (declaredLen > MAX_LIST_BYTES) {
                        Log.w(TAG, "Skipping oversized filter list ${list.name}: $declaredLen bytes")
                        return@use
                    }
                    val remainingBudget = (MAX_COMBINED_CHARS - combinedChars)
                        .coerceAtMost(MAX_LIST_BYTES.toLong())
                        .toInt()
                    val body: String? = responseBody.byteStream().bufferedReader(Charsets.UTF_8).use { reader ->
                        val sb = StringBuilder()
                        val buf = CharArray(8192)
                        while (true) {
                            if (isStopped) return@use null
                            val n = reader.read(buf)
                            if (n <= 0) break
                            if (sb.length + n > remainingBudget) {
                                Log.w(TAG, "Skipping oversized streamed filter list ${list.name}")
                                return@use null
                            }
                            sb.append(buf, 0, n)
                        }
                        sb.toString()
                    }
                    if (!body.isNullOrBlank()) {
                        val validation = FilterListContentValidator.validate(body)
                        if (!validation.valid) {
                            Log.w(TAG, "Rejected filter list ${list.name}: ${validation.rejectionReason}")
                            return@use
                        }
                        downloaded.add(body)
                        downloadedTrustFlags.add(!list.isCustom)
                        combinedChars += body.length
                        pendingMeta.add(list.id to validation.ruleCount)
                    }
                }
            }.onFailure { err ->
                Log.w(TAG, "Failed downloading filter list ${list.name}: ${err.message}")
            }
        }

        if (isStopped) return@withContext Result.retry()
        if (downloaded.isEmpty()) {
            return@withContext Result.failure(
                workDataOf(KEY_RESULT_ERROR to "failed to download filter lists"),
            )
        }

        // Always persist per-list metadata & last update timestamp so the UI reflects real sync state.
        for ((listId, ruleCount) in pendingMeta) {
            runCatching { repo.updateFilterListMeta(listId, ruleCount) }
        }
        repo.prefs.update { it.copy(lastFilterUpdateAt = System.currentTimeMillis()) }

        val snapshotDir = File(applicationContext.filesDir, "adblock").apply { mkdirs() }
        val snapshotFile = File(snapshotDir, "engine.dat")
        val staleTmp = File(snapshotDir, "engine.dat.tmp")
        if (staleTmp.exists()) runCatching { staleTmp.delete() }

        val resourcesJson = loadResourcesJson(snapshotDir)
        val hasCustomLists = lists.any { it.isCustom }
        val totalDownloadedRules = pendingMeta.sumOf { it.second }

        if (!hasCustomLists && totalDownloadedRules < MIN_REPLACE_RULES && snapshotFile.exists() && snapshotFile.length() > 0L) {
            Log.i(
                TAG,
                "Synced ${pendingMeta.size} lists ($totalDownloadedRules rules); keeping richer bundled engine.dat",
            )
            return@withContext Result.success(
                workDataOf(
                    KEY_RESULT_LISTS to pendingMeta.size,
                    KEY_RESULT_RULES to totalDownloadedRules,
                    KEY_KEPT_BUNDLED to true,
                ),
            )
        }

        if (AdblockNativeBridge.isLibraryLoaded) {
            val ok = AdblockNativeBridge.nativeCompileAndSaveWithTrust(
                rawLists = downloaded.toTypedArray(),
                trustedFlags = downloadedTrustFlags.toBooleanArray(),
                resourcesJson = resourcesJson,
                outPath = snapshotFile.absolutePath,
            )
            if (!ok) {
                Log.e(TAG, "Failed compiling adblock engine snapshot")
                return@withContext Result.failure(
                    workDataOf(KEY_RESULT_ERROR to "failed to compile filters"),
                )
            }
        }

        val snapshotDigest = sha256FileHex(snapshotFile)
        if (snapshotDigest.isNotEmpty()) {
            runCatching {
                File(snapshotDir, "engine.dat.sha256").writeText(snapshotDigest, Charsets.UTF_8)
            }
        }
        runCatching {
            val digestLines = downloaded.indices.joinToString("\n") { i ->
                val listId = pendingMeta.getOrNull(i)?.first ?: i.toLong()
                "$listId:${sha256StringHex(downloaded[i])}"
            }
            File(snapshotDir, "list_digests.txt").writeText(digestLines, Charsets.UTF_8)
        }

        AdblockManager.notifySnapshotUpdated()
        Result.success(
            workDataOf(
                KEY_RESULT_LISTS to pendingMeta.size,
                KEY_RESULT_RULES to totalDownloadedRules,
                KEY_KEPT_BUNDLED to false,
            ),
        )
    }

    private fun sha256StringHex(text: String): String {
        val md = java.security.MessageDigest.getInstance("SHA-256")
        val bytes = md.digest(text.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun sha256FileHex(file: File): String = runCatching {
        if (!file.isFile) return@runCatching ""
        val md = java.security.MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(16 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                md.update(buf, 0, n)
            }
        }
        md.digest().joinToString("") { "%02x".format(it) }
    }.getOrDefault("")

    private fun loadResourcesJson(snapshotDir: File): String? {
        val localFile = File(snapshotDir, "resources.json")
        AdblockManager.readResourcesJsonFromDisk(localFile)?.let { return it }
        return runCatching {
            applicationContext.assets.open(AdblockManager.BUNDLED_RESOURCES_ASSET)
                .bufferedReader(Charsets.UTF_8)
                .use { it.readText() }
        }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    companion object {
        private const val TAG = "serenade.filters"
        private const val WORK_NAME = "serenade_filter_update"
        private const val MANUAL_WORK_NAME = "serenade_filter_update_manual"
        private const val MAX_LIST_BYTES = 20 * 1024 * 1024
        private const val MAX_COMBINED_CHARS = 50L * 1024L * 1024L
        private const val MIN_REPLACE_RULES = 300_000

        const val KEY_RESULT_LISTS = "result_lists"
        const val KEY_RESULT_RULES = "result_rules"
        const val KEY_KEPT_BUNDLED = "kept_bundled"
        const val KEY_RESULT_ERROR = "result_error"

        private val sharedClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .followRedirects(true)
                .followSslRedirects(false)
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(30, TimeUnit.SECONDS)
                .build()
        }

        fun schedulePeriodic(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .setRequiresBatteryNotLow(true)
                .build()
            val req = PeriodicWorkRequestBuilder<FilterUpdateWorker>(24, TimeUnit.HOURS)
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                req,
            )
        }

        fun triggerNow(context: Context): UUID {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val req = OneTimeWorkRequestBuilder<FilterUpdateWorker>()
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                MANUAL_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                req,
            )
            return req.id
        }
    }
}
