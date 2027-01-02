package dev.purpose.serenade.adblock

import java.util.Locale

/**
 * In-memory phishing/malware host cache populated from downloaded threat-intelligence
 * lists (replaces hardcoded 2-domain stub in `AdblockManager`).
 */
class PhishingDomainCache {
    @Volatile
    private var domains: Set<String> = DEFAULT_TEST_DOMAINS

    fun replaceAll(newDomains: Collection<String>) {
        val normalized = HashSet<String>(newDomains.size + DEFAULT_TEST_DOMAINS.size)
        normalized.addAll(DEFAULT_TEST_DOMAINS)
        for (raw in newDomains) {
            val host = raw.trim().lowercase(Locale.ROOT).removePrefix("||").substringBefore('^').substringBefore('/')
            if (host.isNotEmpty() && '.' in host && !host.startsWith('!') && !host.startsWith('#')) {
                normalized.add(host)
            }
        }
        domains = normalized
    }

    fun isBlocked(host: String?): Boolean {
        if (host.isNullOrBlank()) return false
        var candidate = host.lowercase(Locale.ROOT).trim()
        while (candidate.isNotEmpty()) {
            if (candidate in domains) return true
            val dot = candidate.indexOf('.')
            if (dot < 0 || dot == candidate.lastIndex) break
            candidate = candidate.substring(dot + 1)
        }
        return false
    }

    fun size(): Int = domains.size

    companion object {
        private val DEFAULT_TEST_DOMAINS = setOf(
            "phishing-check.invalid",
            "malware-test.invalid",
        )
    }
}
