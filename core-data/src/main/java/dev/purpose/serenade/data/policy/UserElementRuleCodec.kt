package dev.purpose.serenade.data.policy

import dev.purpose.serenade.data.db.UserElementRuleEntity
import java.util.Locale

/**
 * Import/export codec for user element-hiding rules in uBlock `domain##selector` text format.
 */
object UserElementRuleCodec {

    fun export(rules: List<UserElementRuleEntity>): String = buildString {
        appendLine("! serenade user element rules")
        rules.sortedWith(compareBy({ it.host.lowercase(Locale.ROOT) }, { it.selector })).forEach { rule ->
            val h = SitePolicy.normalizeHost(rule.host)
            val s = rule.selector.trim()
            if (h.isNotEmpty() && s.isNotEmpty()) {
                append(h).append("##").appendLine(s)
            }
        }
    }

    fun import(text: String): List<Pair<String, String>> {
        val out = mutableListOf<Pair<String, String>>()
        val seen = HashSet<Pair<String, String>>()
        for (rawLine in text.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("!")) continue
            val idx = line.indexOf("##")
            if (idx <= 0 || idx + 2 >= line.length) continue
            val host = SitePolicy.normalizeHost(line.substring(0, idx))
            val selector = line.substring(idx + 2).trim()
            if (host.isEmpty() || selector.isEmpty() || selector.contains('{') || selector.contains('}')) continue
            val pair = host to selector
            if (seen.add(pair)) out.add(pair)
        }
        return out
    }
}
