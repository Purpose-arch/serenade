package dev.purpose.serenade.data.policy

import java.io.File
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import org.json.JSONObject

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
 * from `SiteInfoSheet`. Pass [storageFile] to persist decisions atomically to disk.
 */
class SitePermissionStore(
    private val storageFile: File? = null,
) {
    private val decisions = ConcurrentHashMap<String, SitePermissionDecision>()
    private val ioLock = Any()

    init {
        loadFromDisk()
    }

    private fun key(host: String, type: SitePermissionType): String =
        "${host.lowercase(Locale.ROOT).trim()}::${type.name}"

    fun get(host: String, type: SitePermissionType): SitePermissionDecision =
        decisions[key(host, type)] ?: SitePermissionDecision.ASK

    fun set(host: String, type: SitePermissionType, decision: SitePermissionDecision) {
        val k = key(host, type)
        if (decision == SitePermissionDecision.ASK) {
            decisions.remove(k)
        } else {
            decisions[k] = decision
        }
        persistToDisk()
    }

    fun listForHost(host: String): Map<SitePermissionType, SitePermissionDecision> {
        val prefix = "${host.lowercase(Locale.ROOT).trim()}::"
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
        val prefix = "${host.lowercase(Locale.ROOT).trim()}::"
        decisions.keys.removeIf { it.startsWith(prefix) }
        persistToDisk()
    }

    fun clearAll() {
        decisions.clear()
        persistToDisk()
    }

    private fun loadFromDisk() {
        val file = storageFile ?: return
        if (!file.exists()) return
        runCatching {
            val raw = file.readText(Charsets.UTF_8)
            val json = JSONObject(raw)
            val keys = json.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val valName = json.optString(k, "")
                val decision = runCatching { SitePermissionDecision.valueOf(valName) }.getOrNull() ?: continue
                if (decision != SitePermissionDecision.ASK) {
                    decisions[k] = decision
                }
            }
        }
    }

    private fun persistToDisk() {
        val file = storageFile ?: return
        synchronized(ioLock) {
            runCatching {
                file.parentFile?.mkdirs()
                val json = JSONObject()
                for ((k, v) in decisions) {
                    if (v != SitePermissionDecision.ASK) {
                        json.put(k, v.name)
                    }
                }
                val tmp = File(file.parentFile, "${file.name}.tmp")
                tmp.writeText(json.toString(), Charsets.UTF_8)
                if (!tmp.renameTo(file)) {
                    file.writeText(json.toString(), Charsets.UTF_8)
                    tmp.delete()
                }
            }
        }
    }
}
