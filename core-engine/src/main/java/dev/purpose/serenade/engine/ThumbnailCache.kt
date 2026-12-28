package dev.purpose.serenade.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.os.Build
import android.util.LruCache
import android.view.View
import android.webkit.WebView
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.Executors

/**
 * Capped thumbnail cache for `DepthStackTabSwitcher`.
 * - In-memory LRU (`RGB_565`, maxWidth = 720px)
 * - Disk WebP cache (quality 75) on a single background executor so 25+ tabs never OOM or spawn thread storms.
 */
class ThumbnailCache(context: Context) {
    private val diskDir = File(context.applicationContext.cacheDir, "tab_thumbs").apply {
        mkdirs()
    }
    private val diskExecutor = Executors.newSingleThreadExecutor()

    private val maxKb = (Runtime.getRuntime().maxMemory() / 1024L / 10L).toInt().coerceIn(4096, 24576)
    private val memoryCache = object : LruCache<String, Bitmap>(maxKb) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
    }

    fun get(tabId: String): Bitmap? {
        memoryCache.get(tabId)?.let { return it }
        val file = thumbFile(tabId)
        if (!file.exists()) return null
        return runCatching {
            val opts = BitmapFactory.Options().apply {
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            BitmapFactory.decodeFile(file.absolutePath, opts)?.also {
                memoryCache.put(tabId, it)
            }
        }.getOrNull()
    }

    fun captureFromWebView(tabId: String, webView: WebView): Bitmap? {
        val w = webView.width
        val h = webView.height
        if (w <= 0 || h <= 0 || webView.visibility != View.VISIBLE) return null
        return runCatching {
            val scale = (MAX_WIDTH_PX.toFloat() / w.toFloat()).coerceAtMost(1f)
            val tw = (w * scale).toInt().coerceAtLeast(1)
            val th = (h * scale).toInt().coerceAtLeast(1)
            val bitmap = Bitmap.createBitmap(tw, th, Bitmap.Config.RGB_565)
            val canvas = Canvas(bitmap)
            canvas.scale(scale, scale)
            webView.draw(canvas)
            memoryCache.put(tabId, bitmap)
            saveToDiskAsync(tabId, bitmap)
            bitmap
        }.getOrNull()
    }

    fun remove(tabId: String) {
        memoryCache.remove(tabId)
        val file = thumbFile(tabId)
        if (!diskExecutor.isShutdown) {
            diskExecutor.execute {
                runCatching { file.delete() }
            }
        }
    }

    fun shutdown() {
        diskExecutor.shutdown()
    }

    private fun thumbFile(tabId: String): File {
        val safeKey = tabId.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        return File(diskDir, "$safeKey.webp")
    }

    private fun saveToDiskAsync(tabId: String, bitmap: Bitmap) {
        val file = thumbFile(tabId)
        if (diskExecutor.isShutdown) return
        diskExecutor.execute {
            runCatching {
                FileOutputStream(file).use { out ->
                    val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        Bitmap.CompressFormat.WEBP_LOSSY
                    } else {
                        @Suppress("DEPRECATION")
                        Bitmap.CompressFormat.WEBP
                    }
                    bitmap.compress(format, 75, out)
                }
            }
        }
    }

    companion object {
        private const val MAX_WIDTH_PX = 720
    }
}
