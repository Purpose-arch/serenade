package dev.purpose.serenade.engine

import android.content.Context
import android.os.Bundle
import android.os.Parcel
import java.io.File

/**
 * Disk serializer for WebView Back/Forward history Bundles (`WebView.saveState`)
 * modeled on `.ref/einkbro/.../TabManager.kt`, plus idle hibernation timeout calculation.
 */
class TabStatePersistence(context: Context) {
    private val stateDir = File(context.applicationContext.filesDir, "tab_states").apply {
        mkdirs()
    }

    fun save(tabId: String, bundle: Bundle): Boolean {
        if (bundle.isEmpty) return false
        val target = stateFile(tabId)
        val tmp = File(stateDir, "${target.name}.tmp")
        return runCatching {
            val parcel = Parcel.obtain()
            val bytes = try {
                bundle.writeToParcel(parcel, 0)
                parcel.marshall()
            } finally {
                parcel.recycle()
            }
            tmp.outputStream().use { out ->
                out.write(bytes)
                out.fd.sync()
            }
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
            true
        }.onFailure {
            runCatching { tmp.delete() }
        }.getOrDefault(false)
    }

    fun restore(tabId: String): Bundle? {
        val file = stateFile(tabId)
        if (!file.isFile || file.length() == 0L) return null
        return runCatching {
            val bytes = file.readBytes()
            val parcel = Parcel.obtain()
            try {
                parcel.unmarshall(bytes, 0, bytes.size)
                parcel.setDataPosition(0)
                Bundle.CREATOR.createFromParcel(parcel)
            } finally {
                parcel.recycle()
            }
        }.getOrNull()
    }

    fun delete(tabId: String) {
        runCatching { stateFile(tabId).delete() }
    }

    fun pruneOrphans(activeTabIds: Set<String>) {
        val allowed = activeTabIds.map { safeName(it) + ".bin" }.toSet()
        stateDir.listFiles()?.forEach { file ->
            if (file.isFile && file.name.endsWith(".bin") && file.name !in allowed) {
                runCatching { file.delete() }
            }
        }
    }

    private fun stateFile(tabId: String): File = File(stateDir, safeName(tabId) + ".bin")

    private fun safeName(tabId: String): String =
        tabId.replace(SAFE_ID_REGEX, "_")

    companion object {
        const val DEFAULT_HIBERNATION_TIMEOUT_MS = 30L * 60L * 1000L
        private val SAFE_ID_REGEX = Regex("[^a-zA-Z0-9._-]")

        fun shouldHibernate(
            lastActiveAtMs: Long,
            nowMs: Long,
            isActive: Boolean,
            isAudioPlaying: Boolean,
            timeoutMs: Long = DEFAULT_HIBERNATION_TIMEOUT_MS,
        ): Boolean = !isActive && !isAudioPlaying && lastActiveAtMs > 0L && (nowMs - lastActiveAtMs) >= timeoutMs
    }
}
