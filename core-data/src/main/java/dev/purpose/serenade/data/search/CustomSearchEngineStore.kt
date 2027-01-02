package dev.purpose.serenade.data.search

import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * User-configurable search engine templates and custom `!bang` shortcuts.
 * Keeps no hardcoded external URLs; users supply templates containing `%s`.
 */
data class CustomSearchEngine(
    val id: String,
    val name: String,
    val urlTemplate: String,
) {
    fun formatUrl(encodedQuery: String): String =
        urlTemplate.replace("%s", encodedQuery)
}

class CustomSearchEngineStore {
    private val engines = ConcurrentHashMap<String, CustomSearchEngine>()
    private val bangs = ConcurrentHashMap<String, String>()

    @Volatile
    var activeEngineId: String? = null

    fun addOrUpdateEngine(engine: CustomSearchEngine): Boolean {
        val cleanTemplate = engine.urlTemplate.trim()
        if (engine.id.isBlank() || engine.name.isBlank() || !cleanTemplate.contains("%s")) return false
        if (!isAllowedTemplateScheme(cleanTemplate)) return false
        val normalizedId = engine.id.lowercase(Locale.ROOT)
        engines[normalizedId] = engine.copy(id = normalizedId, urlTemplate = cleanTemplate)
        return true
    }

    fun removeEngine(id: String) {
        engines.remove(id.lowercase(Locale.ROOT))
        if (activeEngineId.equals(id, ignoreCase = true)) activeEngineId = null
    }

    fun listEngines(): List<CustomSearchEngine> = engines.values.sortedBy { it.name.lowercase(Locale.ROOT) }

    fun activeEngine(): CustomSearchEngine? = activeEngineId?.lowercase(Locale.ROOT)?.let { engines[it] }

    fun setBang(bang: String, urlTemplate: String): Boolean {
        val key = bang.trim().lowercase(Locale.ROOT).let { if (it.startsWith("!")) it else "!$it" }
        val cleanTemplate = urlTemplate.trim()
        if (key.length < 2 || !cleanTemplate.contains("%s")) return false
        if (!isAllowedTemplateScheme(cleanTemplate)) return false
        bangs[key] = cleanTemplate
        return true
    }

    fun removeBang(bang: String) {
        val key = bang.trim().lowercase(Locale.ROOT).let { if (it.startsWith("!")) it else "!$it" }
        bangs.remove(key)
    }

    fun resolveBang(rawInput: String, encode: (String) -> String): String? {
        val trimmed = rawInput.trim()
        if (!trimmed.startsWith("!")) return null
        val spaceIdx = trimmed.indexOf(' ')
        if (spaceIdx <= 1) return null
        val bang = trimmed.substring(0, spaceIdx).lowercase(Locale.ROOT)
        val query = trimmed.substring(spaceIdx + 1).trim()
        if (query.isEmpty()) return null
        val template = bangs[bang] ?: return null
        return template.replace("%s", encode(query))
    }

    private fun isAllowedTemplateScheme(template: String): Boolean =
        template.startsWith("https://", ignoreCase = true) ||
            template.startsWith("http://", ignoreCase = true)
}
