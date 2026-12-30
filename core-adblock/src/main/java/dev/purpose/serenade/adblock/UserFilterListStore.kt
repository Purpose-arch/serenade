package dev.purpose.serenade.adblock

/**
 * Import/export codec for user-owned custom ABP/uBO `.txt` filter lists.
 * Custom user lists are always marked `trusted = false` so they cannot inject scriptlets.
 */
data class CustomFilterList(
    val name: String,
    val rules: List<String>,
    val trusted: Boolean = false,
)

object UserFilterListStore {
    fun parse(name: String, rawText: String): CustomFilterList {
        val rules = rawText.lineSequence()
            .map { it.trim() }
            .filter { line ->
                line.isNotEmpty() &&
                    !line.startsWith("!") &&
                    !line.startsWith("[Adblock", ignoreCase = true)
            }
            .distinct()
            .toList()
        return CustomFilterList(
            name = name.trim().ifEmpty { "custom" },
            rules = rules,
            trusted = false,
        )
    }

    fun export(list: CustomFilterList): String = buildString {
        appendLine("! Title: ${list.name}")
        list.rules.forEach { appendLine(it) }
    }
}
