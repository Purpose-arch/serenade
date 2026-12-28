package dev.purpose.serenade.media.audio

import android.content.Intent
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.Player
import androidx.media3.common.SimpleBasePlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import android.os.Looper

/**
 * Media3 foreground `MediaSessionService` keeping WebView audio (YouTube / Rutube) alive
 * in background on Android 14–17+ with clean play/pause/stop callbacks.
 */
class BackgroundMediaService : MediaSessionService() {
    private var mediaSession: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        val bridgePlayer = BridgeMediaPlayer(Looper.getMainLooper())
        mediaSession = MediaSession.Builder(this, bridgePlayer).build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? =
        mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        mediaSession?.player?.pause()
        stopSelf()
    }

    override fun onDestroy() {
        mediaSession?.run {
            player.release()
            release()
        }
        mediaSession = null
        super.onDestroy()
    }

    private class BridgeMediaPlayer(looper: Looper) : SimpleBasePlayer(looper) {
        private var playing: Boolean = false
        private var title: String = "serenade"

        override fun getState(): State = State.Builder()
            .setAvailableCommands(
                Player.Commands.Builder()
                    .add(Player.COMMAND_PLAY_PAUSE)
                    .add(Player.COMMAND_STOP)
                    .build(),
            )
            .setPlayWhenReady(playing, Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)
            .setPlaybackState(if (playing) Player.STATE_READY else Player.STATE_IDLE)
            .build()

        override fun handleSetPlayWhenReady(playWhenReady: Boolean): ListenableFuture<*> {
            playing = playWhenReady
            onPlayStateChanged?.invoke(playWhenReady)
            invalidateState()
            return Futures.immediateVoidFuture()
        }

        override fun handleStop(): ListenableFuture<*> {
            playing = false
            onPlayStateChanged?.invoke(false)
            invalidateState()
            return Futures.immediateVoidFuture()
        }

        fun updateTitle(next: String) {
            title = next.ifBlank { "serenade" }
            invalidateState()
        }
    }

    companion object {
        @Volatile
        var onPlayStateChanged: ((isPlaying: Boolean) -> Unit)? = null
    }
}
