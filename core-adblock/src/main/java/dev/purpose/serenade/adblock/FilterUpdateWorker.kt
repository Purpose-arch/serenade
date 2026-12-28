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
 * `engine.dat.tmp` -> `engine.dat`, and hot-swaps the active Rust engine.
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

        val client = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()

        val downloaded = mutableListOf<String>()
        for (list in lists) {
            runCatching {
                val req = Request.Builder().url(list.url).build()
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val body = resp.body?.string().orEmpty()
                        if (body.isNotBlank()) {
                            downloaded.add(body)
                            val ruleCount = body.lineSequence().count { line ->
                                val t = line.trim()
                                t.isNotEmpty() && !t.startsWith("!") && !t.startsWith("[")
                            }
                            repo.updateFilterListMeta(list.id, ruleCount)
                        }
                    }
                }
            }.onFailure { err ->
                Log.w(TAG, "Failed downloading filter list ${list.name}: ${err.message}")
            }
        }

        if (downloaded.isEmpty()) return@withContext Result.retry()

        val snapshotFile = File(applicationContext.filesDir, "adblock/engine.dat")
        if (AdblockNativeBridge.isLibraryLoaded) {
            val ok = AdblockNativeBridge.nativeCompileAndSave(
                rawLists = downloaded.toTypedArray(),
                resourcesJson = null,
                outPath = snapshotFile.absolutePath,
            )
            if (!ok) {
                Log.e(TAG, "Failed compiling adblock engine snapshot")
                return@withContext Result.retry()
            }
        }

        repo.prefs.update { it.copy(lastFilterUpdateAt = System.currentTimeMillis()) }
        Result.success()
    }

    companion object {
        private const val TAG = "serenade.filters"
        private const val WORK_NAME = "serenade_filter_update"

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
