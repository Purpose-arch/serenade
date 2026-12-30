package dev.purpose.serenade.data.policy

import java.util.concurrent.ConcurrentHashMap

enum class SitePermissionType {
    CAMERA,
    MICROPHONE,
    GEOLOCATION,
    NOTIFICATIONS,
    CLIPBOARD,
    MIDI,
    PROTECTED_MEDIA,
}

enum class SitePermissionDecision {
    ASK,
    ALLOW,
    DENY,
}

/**
 * Per-host permission store modeled after `duckduckgo-android/site-permissions/`.
 * Keeps explicit user decisions ("remember for this site") and supports instant revocation
 * from `SiteInfoSheet`.
 */
class SitePermissionStore {
    private val decisions = ConcurrentHashMap<String, SitePermissionDecision>()

    private fun key(host: String, type: SitePermissionType): String =
        "${host.lowercase().trim()}::${type.name}"

    fun get(host: String, type: SitePermissionType): SitePermissionDecision =
        decisions[key(host, type)] ?: SitePermissionDecision.ASK

    fun set(host: String, type: SitePermissionType, decision: SitePermissionDecision) {
        val k = key(host, type)
        if (decision == SitePermissionDecision.ASK) {
            decisions.remove(k)
        } else {
            decisions[k] = decision
        }
    }

    fun listForHost(host: String): Map<SitePermissionType, SitePermissionDecision> {
        val prefix = "${host.lowercase().trim()}::"
        val out = linkedMapOf<SitePermissionType, SitePermissionDecision>()
        for ((k, v) in decisions) {
            if (k.startsWith(prefix)) {
                val typeName = k.removePrefix(prefix)
                val type = runCatching { SitePermissionType.valueOf(typeName) }.getOrNull() ?: continue
                out[type] = v
            }
        }
        return out
    }

    fun revokeAllForHost(host: String) {
        val prefix = "${host.lowercase().trim()}::"
        decisions.keys.removeIf { it.startsWith(prefix) }
    }

    fun clearAll() {
        decisions.clear()
    }
}
