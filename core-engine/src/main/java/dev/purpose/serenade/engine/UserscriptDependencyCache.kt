package dev.purpose.serenade.engine

import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

/**
 * Local in-memory cache + SHA-256 integrity verifier for userscript `@require`
 * and `@resource` dependencies. Enforces HTTPS-only URLs and rejects tampered payloads.
 */
data class CachedDependency(
    val url: String,
    val content: String,
    val sha256Hex: String,
    val fetchedAtMs: Long,
)

class UserscriptDependencyCache(
    private val maxAgeMs: Long = DEFAULT_MAX_AGE_MS,
) {
    private val entries = ConcurrentHashMap<String, CachedDependency>()

    fun putIfValid(
        url: String,
        content: String,
        expectedSha256Hex: String? = null,
        nowMs: Long = System.currentTimeMillis(),
    ): Boolean {
        val cleanUrl = url.trim()
        if (!cleanUrl.startsWith("https://", ignoreCase = true)) return false
        val actualHash = sha256Hex(content)
        if (!expectedSha256Hex.isNullOrBlank() && !actualHash.equals(expectedSha256Hex.trim(), ignoreCase = true)) {
            return false
        }
        if (entries.size >= MAX_ENTRIES && !entries.containsKey(cleanUrl)) {
            pruneExpired(nowMs)
            if (entries.size >= MAX_ENTRIES) {
                entries.entries.minByOrNull { it.value.fetchedAtMs }?.key?.let { entries.remove(it) }
            }
        }
        entries[cleanUrl] = CachedDependency(cleanUrl, content, actualHash, nowMs)
        return true
    }

    fun getFresh(url: String, nowMs: Long = System.currentTimeMillis()): CachedDependency? {
        val cleanUrl = url.trim()
        val dep = entries[cleanUrl] ?: return null
        if (nowMs - dep.fetchedAtMs > maxAgeMs) {
            entries.remove(cleanUrl)
            return null
        }
        return dep
    }

    private fun pruneExpired(nowMs: Long) {
        entries.entries.removeIf { (_, dep) -> nowMs - dep.fetchedAtMs > maxAgeMs }
    }

    fun clear() {
        entries.clear()
    }

    companion object {
        const val DEFAULT_MAX_AGE_MS = 7L * 24L * 60L * 60L * 1000L
        private const val MAX_ENTRIES = 128

        fun sha256Hex(text: String): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
            val sb = StringBuilder(digest.size * 2)
            for (b in digest) {
                val hex = (b.toInt() and 0xFF).toString(16)
                if (hex.length == 1) sb.append('0')
                sb.append(hex)
            }
            return sb.toString()
        }
    }
}
