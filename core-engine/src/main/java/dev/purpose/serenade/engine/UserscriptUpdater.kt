package dev.purpose.serenade.engine

import java.security.MessageDigest

/**
 * Descriptor and integrity helper for userscript `@require` / `@resource` caching
 * and `@updateURL` / `@downloadURL` version comparison.
 */
object UserscriptUpdater {
    fun sha256Hex(content: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(content.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun isNewerVersion(current: String, candidate: String): Boolean {
        val cur = parseParts(current)
        val next = parseParts(candidate)
        val max = maxOf(cur.size, next.size)
        for (i in 0 until max) {
            val a = cur.getOrElse(i) { 0 }
            val b = next.getOrElse(i) { 0 }
            if (b != a) return b > a
        }
        return false
    }

    private fun parseParts(version: String): List<Int> =
        version.trim().split('.', '-', '_').map { part ->
            part.takeWhile { it.isDigit() }.toIntOrNull() ?: 0
        }
}
