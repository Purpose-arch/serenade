package dev.purpose.serenade.media.pip

import android.app.Activity
import android.app.PictureInPictureParams
import android.os.Build
import android.util.Log
import android.util.Rational
import android.webkit.WebView
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.json.JSONTokener

@Serializable
private data class PipPrepareResult(
    val ok: Boolean = false,
    val width: Int = 16,
    val height: Int = 9,
    val reason: String? = null,
)

@Serializable
private data class PipPlayingResult(
    val playing: Boolean = false,
    val width: Int = 16,
    val height: Int = 9,
)

/**
 * Coordinates Android Picture-in-Picture with the universal `pip_hook.js`:
 * 1. Invokes `__serenadePreparePip()` (finds best `<video>` across DOM / open Shadow DOM /
 *    same-origin iframes, strips `disablePictureInPicture`, promotes video & ancestors top-layer)
 * 2. Clamps aspect ratio to Android's strict `[1:2.39 .. 2.39:1]` range
 * 3. Enters PiP mode (guarding against finishing/destroyed Activity)
 * 4. Calls `__serenadeRestorePip()` on exit so DOM returns cleanly to original state.
 */
object PipController {
    private const val TAG = "serenade.pip"
    private val json = Json { ignoreUnknownKeys = true }

    private fun decodeEvaluateJson(raw: String?): String {
        if (raw.isNullOrBlank() || raw == "null") return ""
        return runCatching {
            if (raw.startsWith("\"") && raw.endsWith("\"")) {
                JSONTokener(raw).nextValue()?.toString().orEmpty()
            } else {
                raw
            }
        }.getOrDefault("")
    }

    fun enterPip(
        activity: Activity,
        webView: WebView,
        onNoVideo: () -> Unit,
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            onNoVideo()
            return
        }
        webView.evaluateJavascript(
            "typeof window.__serenadePreparePip==='function'?window.__serenadePreparePip():'{\"ok\":false,\"reason\":\"hook_missing\"}'",
        ) { raw ->
            if (activity.isFinishing || activity.isDestroyed) return@evaluateJavascript
            val decoded = decodeEvaluateJson(raw)
            val result = runCatching { json.decodeFromString<PipPrepareResult>(decoded) }
                .getOrDefault(PipPrepareResult(ok = false, reason = "parse_error"))

            if (!result.ok) {
                Log.i(TAG, "PiP aborted: ${result.reason}")
                onNoVideo()
                return@evaluateJavascript
            }

            enterPipWithAspect(activity, result.width, result.height, webView)
        }
    }

    /**
     * Used by `MainActivity.onUserLeaveHint()` to automatically enter PiP when a video
     * is actively playing and the user leaves the app.
     */
    fun enterPipIfPlaying(
        activity: Activity,
        webView: WebView,
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        if (activity.isFinishing || activity.isDestroyed) return
        webView.evaluateJavascript(
            "typeof window.__serenadeHasPlayingVideo==='function'?window.__serenadeHasPlayingVideo():'{\"playing\":false}'",
        ) { raw ->
            if (activity.isFinishing || activity.isDestroyed) return@evaluateJavascript
            val decoded = decodeEvaluateJson(raw)
            val status = runCatching { json.decodeFromString<PipPlayingResult>(decoded) }
                .getOrDefault(PipPlayingResult(playing = false))
            if (!status.playing) return@evaluateJavascript
            enterPip(activity, webView) {}
        }
    }

    /**
     * Enters PiP directly (e.g. while a WebView fullscreen custom video view is already active).
     */
    fun enterPipDirect(
        activity: Activity,
        width: Int = 16,
        height: Int = 9,
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        enterPipWithAspect(activity, width, height, webView = null)
    }

    private fun enterPipWithAspect(
        activity: Activity,
        width: Int,
        height: Int,
        webView: WebView?,
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        if (activity.isFinishing || activity.isDestroyed) return
        val ratio = clampAspectRatio(width, height)
        val params = PictureInPictureParams.Builder()
            .setAspectRatio(ratio)
            .build()
        runCatching {
            val entered = activity.enterPictureInPictureMode(params)
            if (!entered) {
                Log.w(TAG, "enterPictureInPictureMode returned false")
                restorePip(webView)
            }
        }.onFailure { err ->
            Log.w(TAG, "enterPictureInPictureMode failed: ${err.message}")
            restorePip(webView)
        }
    }

    fun restorePip(webView: WebView?) {
        webView?.evaluateJavascript(
            "if(typeof window.__serenadeRestorePip==='function'){window.__serenadeRestorePip();}",
            null,
        )
    }

    private fun clampAspectRatio(width: Int, height: Int): Rational {
        val w = width.coerceAtLeast(1)
        val h = height.coerceAtLeast(1)
        val ratio = w.toFloat() / h.toFloat()
        return when {
            ratio > 2.38f -> Rational(238, 100)
            ratio < 0.42f -> Rational(100, 238)
            else -> Rational(w, h)
        }
    }
}
