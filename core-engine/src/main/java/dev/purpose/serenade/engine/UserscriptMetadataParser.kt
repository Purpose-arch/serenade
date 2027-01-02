package dev.purpose.serenade.engine

import java.util.Locale

/**
 * Parses Tampermonkey/GreasyFork `==UserScript==` metadata blocks.
 */
data class UserscriptMetadata(
    val name: String = "unnamed script",
    val version: String = "1.0",
    val description: String = "",
    val runAt: String = "document-end",
    val matches: List<String> = emptyList(),
    val includes: List<String> = emptyList(),
    val excludes: List<String> = emptyList(),
    val grants: List<String> = emptyList(),
    val requires: List<String> = emptyList(),
    val connects: List<String> = emptyList(),
    val updateUrl: String? = null,
    val downloadUrl: String? = null,
)

object UserscriptMetadataParser {
    private val META_START = Regex("^\\s*//\\s*==UserScript==")
    private val META_END = Regex("^\\s*//\\s*==/UserScript==")
    private val DIRECTIVE = Regex("^\\s*//\\s*@([a-zA-Z0-9_-]+)\\s+(.+?)\\s*$")

    fun parse(source: String): UserscriptMetadata {
        var inBlock = false
        var name: String? = null
        var version: String? = null
        var description = ""
        var runAt = "document-end"
        val matches = mutableListOf<String>()
        val includes = mutableListOf<String>()
        val excludes = mutableListOf<String>()
        val grants = mutableListOf<String>()
        val requires = mutableListOf<String>()
        val connects = mutableListOf<String>()
        var updateUrl: String? = null
        var downloadUrl: String? = null

        for (line in source.lineSequence()) {
            if (!inBlock) {
                if (META_START.containsMatchIn(line)) inBlock = true
                continue
            }
            if (META_END.containsMatchIn(line)) break
            val m = DIRECTIVE.matchEntire(line) ?: continue
            val key = m.groupValues[1].lowercase(Locale.ROOT)
            val value = m.groupValues[2].trim()
            if (value.isEmpty()) continue
            when (key) {
                "name" -> if (name == null) name = value
                "version" -> if (version == null) version = value
                "description" -> if (description.isEmpty()) description = value
                "run-at" -> runAt = value.lowercase(Locale.ROOT)
                "match" -> matches.add(value)
                "include" -> includes.add(value)
                "exclude" -> excludes.add(value)
                "grant" -> grants.add(value)
                "require" -> requires.add(value)
                "connect" -> connects.add(value)
                "updateurl" -> if (updateUrl == null) updateUrl = value
                "downloadurl" -> if (downloadUrl == null) downloadUrl = value
            }
        }

        return UserscriptMetadata(
            name = name ?: "unnamed script",
            version = version ?: "1.0",
            description = description,
            runAt = if (runAt in VALID_RUN_AT) runAt else "document-end",
            matches = matches,
            includes = includes,
            excludes = excludes,
            grants = grants,
            requires = requires,
            connects = connects,
            updateUrl = updateUrl,
            downloadUrl = downloadUrl,
        )
    }

    private val VALID_RUN_AT = setOf("document-start", "document-end", "document-idle")
}
