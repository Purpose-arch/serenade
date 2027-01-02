package dev.purpose.serenade.data.rules

import java.util.Locale

/**
 * Full management layer for user element-hiding rules (`domain##selector`),
 * supporting search, domain grouping, enable/disable toggle, selector editing,
 * deletion, and uBlock-compatible text import/export.
 */
data class ManagedElementRule(
    val id: Long,
    val domain: String,
    val selector: String,
    val enabled: Boolean = true,
) {
    fun toCosmeticLine(): String = "${domain.trim().lowercase(Locale.ROOT)}##${selector.trim()}"
}

class ElementRuleManager {
    private var nextId = 1L
    private val rules = mutableListOf<ManagedElementRule>()

    @Synchronized
    fun add(domain: String, selector: String, enabled: Boolean = true): ManagedElementRule? {
        val d = domain.trim().lowercase(Locale.ROOT)
        val s = selector.trim()
        if (d.isEmpty() || s.isEmpty() || s.contains('{') || s.contains('}')) return null
        val existing = rules.firstOrNull { it.domain == d && it.selector == s }
        if (existing != null) return existing
        val created = ManagedElementRule(id = nextId++, domain = d, selector = s, enabled = enabled)
        rules.add(created)
        return created
    }

    @Synchronized
    fun updateSelector(id: Long, newSelector: String): Boolean {
        val clean = newSelector.trim()
        if (clean.isEmpty() || clean.contains('{') || clean.contains('}')) return false
        val idx = rules.indexOfFirst { it.id == id }
        if (idx < 0) return false
        rules[idx] = rules[idx].copy(selector = clean)
        return true
    }

    @Synchronized
    fun setEnabled(id: Long, enabled: Boolean): Boolean {
        val idx = rules.indexOfFirst { it.id == id }
        if (idx < 0) return false
        rules[idx] = rules[idx].copy(enabled = enabled)
        return true
    }

    @Synchronized
    fun remove(id: Long): Boolean = rules.removeAll { it.id == id }

    @Synchronized
    fun list(query: String = ""): List<ManagedElementRule> {
        val q = query.trim().lowercase(Locale.ROOT)
        if (q.isEmpty()) return rules.toList()
        return rules.filter { it.domain.contains(q) || it.selector.lowercase(Locale.ROOT).contains(q) }
    }

    @Synchronized
    fun groupedByDomain(): Map<String, List<ManagedElementRule>> =
        rules.groupBy { it.domain }.toSortedMap()

    @Synchronized
    fun exportText(): String =
        rules.filter { it.enabled }.joinToString("\n") { it.toCosmeticLine() }

    @Synchronized
    fun importText(raw: String): Int {
        var added = 0
        for (line in raw.lineSequence()) {
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith('!') || trimmed.startsWith('#')) continue
            val sep = trimmed.indexOf("##")
            if (sep <= 0 || sep + 2 >= trimmed.length) continue
            val domain = trimmed.substring(0, sep)
            val selector = trimmed.substring(sep + 2)
            if (add(domain, selector) != null) added++
        }
        return added
    }
}
