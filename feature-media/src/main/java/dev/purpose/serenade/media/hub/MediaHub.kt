package dev.purpose.serenade.media.hub

import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class MediaKind {
    VIDEO,
    AUDIO,
    IMAGE,
    SUBTITLE,
}

data class MediaResource(
    val url: String,
    val kind: MediaKind,
    val mimeType: String = "",
    val title: String = "",
    val width: Int = 0,
    val height: Int = 0,
)

data class TabPlaybackState(
    val tabId: String,
    val isPlaying: Boolean = false,
    val title: String = "",
    val artist: String = "",
    val currentTimeSec: Double = 0.0,
    val durationSec: Double = 0.0,
    val playbackRate: Float = 1f,
)

/**
 * Central in-memory registry of discovered page media and active playback state per tab,
 * shared by `PipController`, `BackgroundMediaService`, and the media grabber sheet.
 */
object MediaHub {
    private val resourcesByTab = ConcurrentHashMap<String, List<MediaResource>>()
    private val _playbackByTab = MutableStateFlow<Map<String, TabPlaybackState>>(emptyMap())
    val playbackByTab: StateFlow<Map<String, TabPlaybackState>> = _playbackByTab.asStateFlow()

    fun updateResources(tabId: String, resources: List<MediaResource>) {
        if (tabId.isEmpty()) return
        resourcesByTab[tabId] = resources.distinctBy { it.url }
    }

    fun getResources(tabId: String): List<MediaResource> =
        resourcesByTab[tabId].orEmpty()

    fun updatePlayback(state: TabPlaybackState) {
        if (state.tabId.isEmpty()) return
        val next = _playbackByTab.value.toMutableMap()
        next[state.tabId] = state
        _playbackByTab.value = next
    }

    fun activePlayingTab(): TabPlaybackState? =
        _playbackByTab.value.values.firstOrNull { it.isPlaying }

    fun clearTab(tabId: String) {
        resourcesByTab.remove(tabId)
        if (_playbackByTab.value.containsKey(tabId)) {
            val next = _playbackByTab.value.toMutableMap()
            next.remove(tabId)
            _playbackByTab.value = next
        }
    }
}
