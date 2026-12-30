package dev.purpose.serenade.adblock

import java.io.File
import java.util.concurrent.locks.ReentrantReadWriteLock
import kotlin.concurrent.read
import kotlin.concurrent.write

/**
 * Thread-safe snapshot preload coordinator modeled after `ClintBrowser/QuiverGuardEngine.kt`.
 * Uses `ReentrantReadWriteLock` and caches the last failed file signature (`path:length:mtime`)
 * so a corrupted `engine.dat` does not thrash disk or CPU on every network request.
 */
class AdblockSnapshotLoader(
    private val loadFn: (path: String, resourcesJson: String?) -> PreloadResult,
) {
    private val lock = ReentrantReadWriteLock()

    @Volatile
    private var loadedSignature: String? = null

    @Volatile
    private var lastFailure: Pair<String, PreloadResult>? = null

    fun ensureLoaded(snapshotFile: File, resourcesJson: String?): PreloadResult {
        if (!snapshotFile.isFile || snapshotFile.length() == 0L) {
            return PreloadResult.NO_DATABASE
        }
        val sig = "${snapshotFile.absolutePath}:${snapshotFile.length()}:${snapshotFile.lastModified()}"

        lock.read {
            if (loadedSignature == sig) return PreloadResult.LOADED
            lastFailure?.let { (failedSig, result) ->
                if (failedSig == sig) return result
            }
        }

        return lock.write {
            if (loadedSignature == sig) return@write PreloadResult.LOADED
            lastFailure?.let { (failedSig, result) ->
                if (failedSig == sig) return@write result
            }
            val result = runCatching { loadFn(snapshotFile.absolutePath, resourcesJson) }
                .getOrDefault(PreloadResult.FAILED)
            if (result == PreloadResult.LOADED) {
                loadedSignature = sig
                lastFailure = null
            } else {
                lastFailure = sig to result
            }
            result
        }
    }

    fun invalidate() {
        lock.write {
            loadedSignature = null
            lastFailure = null
        }
    }
}
