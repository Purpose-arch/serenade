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

/**
 * Media3 foreground `MediaSessionService` keeping WebView audio alive in the background
 * with `AudioFocus` handling and synced title/domain metadata from `MediaHub`.
 */
class BackgroundMediaService : MediaSessionService() {
    private var mediaSession: MediaSession? = null
    private var audioManager: AudioManager? = null
    private var focusRequest: AudioFocusRequest? = null

    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT,
            -> {
                mediaSession?.player?.pause()
                onPlayStateChanged?.invoke(false)
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                mediaSession?.player?.play()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val bridgePlayer = BridgeMediaPlayer(
            looper = Looper.getMainLooper(),
            onRequestFocus = { requestAudioFocus() },
            onAbandonFocus = { abandonAudioFocus() },
        )
        mediaSession = MediaSession.Builder(this, bridgePlayer).build()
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
        mediaSession?.player?.pause()
        abandonAudioFocus()
        stopSelf()
    }

    override fun onDestroy() {
        abandonAudioFocus()
        mediaSession?.run {
            player.release()
            release()
        }
        mediaSession = null
        super.onDestroy()
    }

    private class BridgeMediaPlayer(
        looper: Looper,
        private val onRequestFocus: () -> Boolean,
        private val onAbandonFocus: () -> Unit,
    ) : SimpleBasePlayer(looper) {
        private var playing: Boolean = false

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
            if (!playWhenReady) {
                onAbandonFocus()
            }
            playing = playWhenReady
            onPlayStateChanged?.invoke(playWhenReady)
            invalidateState()
            return Futures.immediateVoidFuture()
        }

        override fun handleStop(): ListenableFuture<*> {
            playing = false
            onAbandonFocus()
            onPlayStateChanged?.invoke(false)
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
        var onPlayStateChanged: ((isPlaying: Boolean) -> Unit)? = null

        @Volatile
        var currentMetadata: ActiveMediaMetadata? = null
    }
}
