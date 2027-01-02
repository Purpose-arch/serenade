package dev.purpose.serenade.media.audio

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Looper
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.SimpleBasePlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import java.lang.ref.WeakReference

/**
 * Media3 foreground `MediaSessionService` keeping WebView audio alive in the background
 * with proper `AudioFocus` transient-loss tracking and synced metadata from `MediaHub`.
 */
class BackgroundMediaService : MediaSessionService() {
    private var mediaSession: MediaSession? = null
    private var bridgePlayer: BridgeMediaPlayer? = null
    private var audioManager: AudioManager? = null
    private var focusRequest: AudioFocusRequest? = null
    private var pausedByTransientLoss: Boolean = false

    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        val player = bridgePlayer ?: return@OnAudioFocusChangeListener
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS -> {
                pausedByTransientLoss = false
                if (player.playWhenReady) {
                    player.pause()
                }
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                if (player.playWhenReady) {
                    pausedByTransientLoss = true
                    player.pause()
                }
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                // Keep playback running without pausing; WebView manages system audio ducking.
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                if (pausedByTransientLoss) {
                    pausedByTransientLoss = false
                    player.play()
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        activeInstance = WeakReference(this)
        audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val player = BridgeMediaPlayer(
            looper = Looper.getMainLooper(),
            onRequestFocus = { requestAudioFocus() },
            onAbandonFocus = { abandonAudioFocus() },
        )
        bridgePlayer = player
        mediaSession = MediaSession.Builder(this, player).build()
    }

    private fun refreshMetadata() {
        bridgePlayer?.refresh()
    }

    private fun requestAudioFocus(): Boolean {
        val manager = audioManager ?: return true
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val req = focusRequest ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build(),
                )
                .setOnAudioFocusChangeListener(focusListener)
                .build()
                .also { focusRequest = it }
            manager.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        } else {
            @Suppress("DEPRECATION")
            manager.requestAudioFocus(
                focusListener,
                AudioManager.STREAM_MUSIC,
                AudioManager.AUDIOFOCUS_GAIN,
            ) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        }
    }

    private fun abandonAudioFocus() {
        val manager = audioManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            focusRequest?.let { manager.abandonAudioFocusRequest(it) }
        } else {
            @Suppress("DEPRECATION")
            manager.abandonAudioFocus(focusListener)
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? =
        mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        pausedByTransientLoss = false
        mediaSession?.player?.pause()
        abandonAudioFocus()
        stopSelf()
    }

    override fun onDestroy() {
        if (activeInstance?.get() === this) {
            activeInstance = null
        }
        pausedByTransientLoss = false
        abandonAudioFocus()
        mediaSession?.run {
            player.release()
            release()
        }
        mediaSession = null
        bridgePlayer = null
        super.onDestroy()
    }

    private class BridgeMediaPlayer(
        looper: Looper,
        private val onRequestFocus: () -> Boolean,
        private val onAbandonFocus: () -> Unit,
    ) : SimpleBasePlayer(looper) {
        private var playing: Boolean = false

        fun refresh() {
            invalidateState()
        }

        override fun getState(): State {
            val meta = currentMetadata
            val playlist = if (meta != null) {
                listOf(
                    MediaItemData.Builder("serenade_media")
                        .setMediaItem(
                            MediaItem.Builder()
                                .setMediaId("serenade_media")
                                .setMediaMetadata(
                                    MediaMetadata.Builder()
                                        .setTitle(meta.title)
                                        .setArtist(meta.domain)
                                        .build(),
                                )
                                .build(),
                        )
                        .build(),
                )
            } else {
                emptyList()
            }
            return State.Builder()
                .setAvailableCommands(
                    Player.Commands.Builder()
                        .add(Player.COMMAND_PLAY_PAUSE)
                        .add(Player.COMMAND_STOP)
                        .add(Player.COMMAND_GET_CURRENT_MEDIA_ITEM)
                        .build(),
                )
                .setPlaylist(playlist)
                .setPlayWhenReady(playing, Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)
                .setPlaybackState(if (playing) Player.STATE_READY else Player.STATE_IDLE)
                .build()
        }

        override fun handleSetPlayWhenReady(playWhenReady: Boolean): ListenableFuture<*> {
            if (playWhenReady && !onRequestFocus()) {
                return Futures.immediateVoidFuture()
            }
            val changed = playing != playWhenReady
            if (!playWhenReady) {
                onAbandonFocus()
            }
            playing = playWhenReady
            if (changed) {
                onPlayStateChanged?.invoke(playWhenReady)
            }
            invalidateState()
            return Futures.immediateVoidFuture()
        }

        override fun handleStop(): ListenableFuture<*> {
            val wasPlaying = playing
            playing = false
            onAbandonFocus()
            if (wasPlaying) {
                onPlayStateChanged?.invoke(false)
            }
            invalidateState()
            return Futures.immediateVoidFuture()
        }
    }

    data class ActiveMediaMetadata(
        val title: String,
        val domain: String,
    )

    companion object {
        @Volatile
        private var activeInstance: WeakReference<BackgroundMediaService>? = null

        @Volatile
        var onPlayStateChanged: ((isPlaying: Boolean) -> Unit)? = null

        @Volatile
        var currentMetadata: ActiveMediaMetadata? = null
            set(value) {
                field = value
                activeInstance?.get()?.refreshMetadata()
            }

        fun clearPlayStateListener() {
            onPlayStateChanged = null
        }
    }
}
