package dev.purpose.serenade.adblock

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dev.purpose.serenade.data.repository.BrowserRepository
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Downloads enabled default & custom filter lists, compiles them atomically into
 * `engine.dat.tmp` -> `engine.dat` (preserving `resources.json` scriptlets & redirects),
 * and hot-swaps the active Rust engine.
 */
class FilterUpdateWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val repo = BrowserRepository(applicationContext)
        repo.ensureDefaultFilterLists()
        val lists = repo.getEnabledFilterLists()
        if (lists.isEmpty()) return@withContext Result.success()

        val downloaded = mutableListOf<String>()
        val pendingMeta = mutableListOf<Pair<Long, Int>>()
        var combinedChars = 0L

        for (list in lists) {
            if (isStopped) return@withContext Result.retry()
            if (!list.url.startsWith("https://", ignoreCase = true) && !list.url.startsWith("http://", ignoreCase = true)) {
                continue
            }
            if (combinedChars >= MAX_COMBINED_CHARS) {
                Log.w(TAG, "Combined filter list budget reached; skipping ${list.name}")
                break
            }
            runCatching {
                val req = Request.Builder()
                    .url(list.url)
                    .header("User-Agent", "serenade-android/filter-updater")
                    .build()
                sharedClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use
                    val responseBody = resp.body ?: return@use
                    val declaredLen = responseBody.contentLength()
                    if (declaredLen > MAX_LIST_BYTES) {
                        Log.w(TAG, "Skipping oversized filter list ${list.name}: $declaredLen bytes")
                        return@use
                    }
                    val remainingBudget = (MAX_COMBINED_CHARS - combinedChars).coerceAtMost(MAX_LIST_BYTES.toLong()).toInt()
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
                        downloaded.add(body)
                        combinedChars += body.length
                        val ruleCount = body.lineSequence().count { line ->
                            val t = line.trim()
                            t.isNotEmpty() && !t.startsWith("!") && !t.startsWith("[")
                        }
                        pendingMeta.add(list.id to ruleCount)
                    }
                }
            }.onFailure { err ->
                Log.w(TAG, "Failed downloading filter list ${list.name}: ${err.message}")
            }
        }

        if (isStopped) return@withContext Result.retry()
        if (downloaded.isEmpty()) return@withContext Result.retry()

        val snapshotDir = File(applicationContext.filesDir, "adblock").apply { mkdirs() }
        val snapshotFile = File(snapshotDir, "engine.dat")
        val staleTmp = File(snapshotDir, "engine.dat.tmp")
        if (staleTmp.exists()) runCatching { staleTmp.delete() }

        val resourcesJson = loadResourcesJson(snapshotDir)

        val hasCustomLists = lists.any { it.isCustom }
        val totalDownloadedRules = pendingMeta.sumOf { it.second }
        if (!hasCustomLists && totalDownloadedRules < MIN_REPLACE_RULES) {
            Log.i(
                TAG,
                "Keeping richer bundled engine.dat (downloaded only $totalDownloadedRules rules across ${downloaded.size} default lists)",
            )
            return@withContext Result.success()
        }

        if (AdblockNativeBridge.isLibraryLoaded) {
            val ok = AdblockNativeBridge.nativeCompileAndSave(
                rawLists = downloaded.toTypedArray(),
                resourcesJson = resourcesJson,
                outPath = snapshotFile.absolutePath,
            )
            if (!ok) {
                Log.e(TAG, "Failed compiling adblock engine snapshot")
                return@withContext Result.retry()
            }
        }

        // Persist rule counts and notify live AdblockManager instances after snapshot compilation succeeds.
        AdblockManager.notifySnapshotUpdated()
        for ((listId, ruleCount) in pendingMeta) {
            runCatching { repo.updateFilterListMeta(listId, ruleCount) }
        }
        repo.prefs.update { it.copy(lastFilterUpdateAt = System.currentTimeMillis()) }
        Result.success()
    }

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
        private const val MAX_LIST_BYTES = 20 * 1024 * 1024
        private const val MAX_COMBINED_CHARS = 50L * 1024L * 1024L
        // Bundled engine.dat ships 15 lists (~466k rules); don't downgrade it with the smaller 5-list sync.
        private const val MIN_REPLACE_RULES = 300_000

        private val sharedClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(30, TimeUnit.SECONDS)
                .build()
        }

        fun schedulePeriodic(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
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

        fun triggerNow(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val req = OneTimeWorkRequestBuilder<FilterUpdateWorker>()
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context).enqueue(req)
        }
    }
}
