package dev.purpose.serenade.media.pip

import android.app.Activity
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.Icon
import android.os.Build
import android.util.Log
import android.webkit.WebView
import androidx.annotation.RequiresApi
import java.util.concurrent.ConcurrentHashMap
import dev.purpose.serenade.engine.EngineBootstrap
import dev.purpose.serenade.engine.PipAspectRatio
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.json.JSONTokener
import kotlin.math.abs
import kotlin.math.roundToInt

@Serializable
private data class PipSourceRect(
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 1f,
    val bottom: Float = 1f,
)

@Serializable
private data class PipPrepareResult(
    val ok: Boolean = false,
    val width: Int = 16,
    val height: Int = 9,
    val playing: Boolean = true,
    val rate: Float = 1f,
    val reason: String? = null,
    val sourceRect: PipSourceRect? = null,
)

@Serializable
private data class PipPlayingResult(
    val playing: Boolean = false,
    val width: Int = 16,
    val height: Int = 9,
)

@Serializable
private data class PipControlResult(
    val ok: Boolean = false,
    val playing: Boolean = false,
    val rate: Float = 1f,
)

/**
 * Coordinates Android Picture-in-Picture with the universal `pip_hook.js`:
 * 1. Finds best `<video>` across DOM / open Shadow DOM / nested same-origin iframes and promotes it top-layer
 * 2. Computes clamped window-space `sourceRectHint` so the PiP enter animation never shifts or jumps
 * 3. Reuses `PipAspectRatio.safeRational` for safe aspect ratios + `setSeamlessResizeEnabled(true)` on API 31+
 * 4. Attaches Play/Pause and Playback Speed (`1x`..`2x`) RemoteActions inside the PiP window
 * 5. Updates params dynamically on video resize/metadata/state changes and restores DOM cleanly on exit.
 */
object PipController {
    private const val TAG = "serenade.pip"
    const val ACTION_PIP_PLAY_PAUSE = "dev.purpose.serenade.action.PIP_PLAY_PAUSE"
    const val ACTION_PIP_SPEED = "dev.purpose.serenade.action.PIP_SPEED"
    private const val REQ_PLAY_PAUSE = 401
    private const val REQ_SPEED = 402

    private val json = Json { ignoreUnknownKeys = true }
    private val speedIconCache = ConcurrentHashMap<String, Icon>()

    @Volatile
    private var lastWidth: Int = 16

    @Volatile
    private var lastHeight: Int = 9

    @Volatile
    private var lastPlaying: Boolean = true

    @Volatile
    private var lastRate: Float = 1f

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

    private val assetExecutor = java.util.concurrent.Executors.newSingleThreadExecutor { r ->
        Thread(r, "serenade-pip-asset").apply { isDaemon = true }
    }

    private fun ensurePipHookInjected(activity: Activity, webView: WebView, then: () -> Unit) {
        val appContext = activity.applicationContext
        assetExecutor.execute {
            val hookJs = EngineBootstrap.loadJsAsset(appContext, "pip_hook.js")
            webView.post {
                if (activity.isFinishing || activity.isDestroyed) return@post
                if (hookJs.isBlank()) {
                    then()
                    return@post
                }
                webView.evaluateJavascript(
                    "if(typeof window.__serenadePreparePip!=='function'){$hookJs}",
                ) {
                    then()
                }
            }
        }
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
        ensurePipHookInjected(activity, webView) {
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

                lastWidth = result.width.coerceAtLeast(1)
                lastHeight = result.height.coerceAtLeast(1)
                lastPlaying = result.playing
                lastRate = result.rate
                val hint = resolveSourceRectHint(webView, result.sourceRect)
                if (webView.isAttachedToWindow) {
                    webView.requestLayout()
                }
                enterPipWithAspect(activity, lastWidth, lastHeight, lastPlaying, lastRate, hint, webView)
            }
        }
    }

    fun enterPipIfPlaying(
        activity: Activity,
        webView: WebView,
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        if (activity.isFinishing || activity.isDestroyed) return
        ensurePipHookInjected(activity, webView) {
            if (activity.isFinishing || activity.isDestroyed) return@ensurePipHookInjected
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
    }

    fun enterPipDirect(
        activity: Activity,
        width: Int = 16,
        height: Int = 9,
        sourceRectHint: Rect? = null,
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        lastWidth = width.coerceAtLeast(1)
        lastHeight = height.coerceAtLeast(1)
        enterPipWithAspect(activity, lastWidth, lastHeight, lastPlaying, lastRate, sourceRectHint, webView = null)
    }

    fun togglePlayPause(activity: Activity, webView: WebView?) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || webView == null) return
        webView.evaluateJavascript(
            "typeof window.__serenadePipTogglePlay==='function'?window.__serenadePipTogglePlay():'{\"ok\":false}'",
        ) { raw ->
            val decoded = decodeEvaluateJson(raw)
            val result = runCatching { json.decodeFromString<PipControlResult>(decoded) }
                .getOrNull() ?: return@evaluateJavascript
            lastPlaying = result.playing
            lastRate = result.rate
            updatePipActions(activity, result.playing, result.rate)
        }
    }

    fun cycleSpeed(activity: Activity, webView: WebView?) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || webView == null) return
        webView.evaluateJavascript(
            "typeof window.__serenadePipCycleSpeed==='function'?window.__serenadePipCycleSpeed():'{\"ok\":false}'",
        ) { raw ->
            val decoded = decodeEvaluateJson(raw)
            val result = runCatching { json.decodeFromString<PipControlResult>(decoded) }
                .getOrNull() ?: return@evaluateJavascript
            lastPlaying = result.playing
            lastRate = result.rate
            updatePipActions(activity, result.playing, result.rate)
        }
    }

    fun updateFromJs(
        activity: Activity,
        width: Int,
        height: Int,
        isPlaying: Boolean,
        rate: Float,
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        if (activity.isFinishing || activity.isDestroyed) return
        if (width > 0 && height > 0) {
            lastWidth = width
            lastHeight = height
        }
        lastPlaying = isPlaying
        lastRate = rate
        if (activity.isInPictureInPictureMode) {
            updatePipActions(activity, isPlaying, rate)
        }
    }

    @RequiresApi(Build.VERSION_CODES.O)
    fun updatePipActions(
        activity: Activity,
        isPlaying: Boolean,
        rate: Float,
    ) {
        if (activity.isFinishing || activity.isDestroyed) return
        runCatching {
            val params = buildParams(activity, lastWidth, lastHeight, isPlaying, rate, sourceRectHint = null)
            activity.setPictureInPictureParams(params)
        }.onFailure { err ->
            Log.w(TAG, "setPictureInPictureParams failed: ${err.message}")
        }
    }

    private fun resolveSourceRectHint(webView: WebView, norm: PipSourceRect?): Rect? {
        if (norm == null || webView.width <= 0 || webView.height <= 0) return null
        val loc = IntArray(2)
        webView.getLocationInWindow(loc)
        val w = webView.width.toFloat()
        val h = webView.height.toFloat()
        val left = (loc[0] + norm.left.coerceIn(0f, 1f) * w).roundToInt()
        val top = (loc[1] + norm.top.coerceIn(0f, 1f) * h).roundToInt()
        val right = (loc[0] + norm.right.coerceIn(0f, 1f) * w).roundToInt()
        val bottom = (loc[1] + norm.bottom.coerceIn(0f, 1f) * h).roundToInt()
        if (right - left < 16 || bottom - top < 16) return null
        return Rect(left, top, right, bottom)
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun enterPipWithAspect(
        activity: Activity,
        width: Int,
        height: Int,
        isPlaying: Boolean,
        rate: Float,
        sourceRectHint: Rect?,
        webView: WebView?,
    ) {
        if (activity.isFinishing || activity.isDestroyed) return
        val params = buildParams(activity, width, height, isPlaying, rate, sourceRectHint)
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

    @RequiresApi(Build.VERSION_CODES.O)
    private fun buildParams(
        activity: Activity,
        width: Int,
        height: Int,
        isPlaying: Boolean,
        rate: Float,
        sourceRectHint: Rect?,
    ): PictureInPictureParams {
        val ratio = PipAspectRatio.safeRational(width, height)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

        val playPauseIntent = PendingIntent.getBroadcast(
            activity,
            REQ_PLAY_PAUSE,
            Intent(ACTION_PIP_PLAY_PAUSE).setPackage(activity.packageName),
            flags,
        )
        val playPauseIcon = Icon.createWithResource(
            activity,
            if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
        )
        val playPauseTitle = if (isPlaying) "Pause" else "Play"
        val playPauseAction = RemoteAction(playPauseIcon, playPauseTitle, playPauseTitle, playPauseIntent)

        val speedLabel = formatRate(rate)
        val speedIntent = PendingIntent.getBroadcast(
            activity,
            REQ_SPEED,
            Intent(ACTION_PIP_SPEED).setPackage(activity.packageName),
            flags,
        )
        val speedIcon = speedIconCache.computeIfAbsent(speedLabel) {
            Icon.createWithBitmap(createSpeedBadgeBitmap(it))
        }
        val speedAction = RemoteAction(speedIcon, "Speed $speedLabel", "Playback speed $speedLabel", speedIntent)

        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(ratio)
            .setActions(listOf(playPauseAction, speedAction))
        if (sourceRectHint != null && !sourceRectHint.isEmpty) {
            builder.setSourceRectHint(sourceRectHint)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setSeamlessResizeEnabled(true)
            builder.setAutoEnterEnabled(false)
        }
        return builder.build()
    }

    private fun formatRate(rate: Float): String = when {
        abs(rate - 1f) < 0.05f -> "1x"
        abs(rate - 1.25f) < 0.05f -> "1.25"
        abs(rate - 1.5f) < 0.05f -> "1.5x"
        abs(rate - 2f) < 0.05f -> "2x"
        else -> String.format(java.util.Locale.ROOT, "%.1fx", rate)
    }

    private fun createSpeedBadgeBitmap(label: String): Bitmap {
        val size = 96
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = if (label.length >= 4) 34f else 42f
        }
        val y = size / 2f - (paint.descent() + paint.ascent()) / 2f
        canvas.drawText(label, size / 2f, y, paint)
        return bmp
    }

    fun restorePip(webView: WebView?) {
        webView ?: return
        webView.evaluateJavascript(
            "if(typeof window.__serenadeRestorePip==='function'){window.__serenadeRestorePip();}",
            null,
        )
        webView.requestLayout()
    }
}
