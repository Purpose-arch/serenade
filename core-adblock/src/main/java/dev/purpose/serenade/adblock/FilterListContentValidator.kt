package dev.purpose.serenade.adblock

import java.util.Locale

/**
 * Validates downloaded/imported filter list content before passing it to the Rust engine.
 * Rejects HTML error/challenge pages (404, Cloudflare, login walls) and extracts basic metadata
 * (`! Title:`, `! Version:`, `! Expires:`) from the first 200 lines.
 */
object FilterListContentValidator {

    data class ValidationResult(
        val valid: Boolean,
        val ruleCount: Int,
        val title: String? = null,
        val version: String? = null,
        val expires: String? = null,
        val rejectionReason: String? = null,
    )

    private val HTML_MARKERS = listOf(
        "<!doctype html",
        "<html",
        "<head",
        "<body",
    )

    fun validate(content: String): ValidationResult {
        val trimmed = content.trimStart('\uFEFF').trimStart()
        if (trimmed.isEmpty()) {
            return ValidationResult(valid = false, ruleCount = 0, rejectionReason = "empty content")
        }

        val probe = trimmed.take(512).lowercase(Locale.ROOT)
        if (HTML_MARKERS.any { probe.startsWith(it) || probe.contains(it) && !probe.contains("[adblock") }) {
            return ValidationResult(valid = false, ruleCount = 0, rejectionReason = "html response instead of filter list")
        }

        var title: String? = null
        var version: String? = null
        var expires: String? = null
        var ruleCount = 0
        var lineIndex = 0

        for (rawLine in trimmed.lineSequence()) {
            val line = rawLine.trim()
            if (lineIndex < 200 && line.startsWith("!")) {
                when {
                    title == null && line.startsWith("! Title:", ignoreCase = true) ->
                        title = line.substringAfter(':').trim().takeIf { it.isNotEmpty() }
                    version == null && line.startsWith("! Version:", ignoreCase = true) ->
                        version = line.substringAfter(':').trim().takeIf { it.isNotEmpty() }
                    expires == null && line.startsWith("! Expires:", ignoreCase = true) ->
                        expires = line.substringAfter(':').trim().takeIf { it.isNotEmpty() }
                }
            }
            if (line.isNotEmpty() && !line.startsWith("!") && !line.startsWith("[")) {
                ruleCount++
            }
            lineIndex++
        }

        if (ruleCount == 0) {
            return ValidationResult(
                valid = false,
                ruleCount = 0,
                title = title,
                version = version,
                expires = expires,
                rejectionReason = "no rules found",
            )
        }

        return ValidationResult(
            valid = true,
            ruleCount = ruleCount,
            title = title,
            version = version,
            expires = expires,
        )
    }
}
