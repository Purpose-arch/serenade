package dev.purpose.serenade.media.hub

import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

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
        _playbackByTab.update { current ->
            current + (state.tabId to state)
        }
    }

    fun activePlayingTab(): TabPlaybackState? =
        _playbackByTab.value.values.firstOrNull { it.isPlaying }

    fun clearTab(tabId: String) {
        resourcesByTab.remove(tabId)
        _playbackByTab.update { current ->
            if (current.containsKey(tabId)) current - tabId else current
        }
    }
}
