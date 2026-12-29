package dev.purpose.serenade.media.pip

import android.app.Activity
import android.app.PictureInPictureParams
import android.os.Build
import android.util.Log
import android.util.Rational
import android.webkit.WebView
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
private data class PipPrepareResult(
    val ok: Boolean = false,
    val width: Int = 16,
    val height: Int = 9,
    val reason: String? = null,
)

/**
 * Coordinates Android Picture-in-Picture with `rutube_pip_hook.js`:
 * 1. Invokes `__serenadePreparePip()` (strips `disablePictureInPicture`, promotes `<video>` top-layer)
 * 2. Clamps aspect ratio to Android's strict `[1:2.39 .. 2.39:1]` range
 * 3. Enters PiP mode (guarding against finishing/destroyed Activity)
 * 4. Calls `__serenadeRestorePip()` on exit so DOM returns cleanly to original state.
 */
object PipController {
    private const val TAG = "serenade.pip"
    private val json = Json { ignoreUnknownKeys = true }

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
            "typeof window.__serenadePreparePip==='function'?window.__serenadePreparePip():'{\"ok\":false}'",
        ) { raw ->
            if (activity.isFinishing || activity.isDestroyed) return@evaluateJavascript
            val unescaped = raw
                ?.trim()
                ?.removeSurrounding("\"")
                ?.replace("\\\"", "\"")
                ?.replace("\\\\", "\\")
                .orEmpty()
            val result = runCatching { json.decodeFromString<PipPrepareResult>(unescaped) }
                .getOrDefault(PipPrepareResult(ok = false))

            if (!result.ok) {
                Log.i(TAG, "PiP aborted: ${result.reason}")
                onNoVideo()
                return@evaluateJavascript
            }

            val ratio = clampAspectRatio(result.width, result.height)
            val params = PictureInPictureParams.Builder()
                .setAspectRatio(ratio)
                .build()
            runCatching {
                activity.enterPictureInPictureMode(params)
            }.onFailure { err ->
                Log.w(TAG, "enterPictureInPictureMode failed: ${err.message}")
                restorePip(webView)
            }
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
