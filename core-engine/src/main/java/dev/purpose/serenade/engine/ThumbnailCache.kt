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
 * - Atomic disk WebP cache (quality 75) on a single background executor using an independent
 *   bitmap copy so LRU eviction or UI reads never race with disk compression.
 */
class ThumbnailCache(context: Context) {
    private val diskDir = File(context.applicationContext.cacheDir, "tab_thumbs").apply {
        mkdirs()
    }
    private val diskExecutor = Executors.newSingleThreadExecutor()

    private val maxKb = (Runtime.getRuntime().maxMemory() / 1024L / 10L).toInt().coerceIn(4096, 24576)
    private val memoryCache = object : LruCache<String, Bitmap>(maxKb) {
        override fun sizeOf(key: String, value: Bitmap): Int =
            if (value.isRecycled) 0 else value.byteCount / 1024
    }

    fun get(tabId: String): Bitmap? {
        memoryCache.get(tabId)?.let { cached ->
            if (!cached.isRecycled) return cached
            memoryCache.remove(tabId)
        }
        val file = thumbFile(tabId)
        if (!file.exists() || file.length() == 0L) return null
        return runCatching {
            val opts = BitmapFactory.Options().apply {
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            val decoded = BitmapFactory.decodeFile(file.absolutePath, opts)
            if (decoded == null) {
                runCatching { file.delete() }
                null
            } else {
                memoryCache.put(tabId, decoded)
                decoded
            }
        }.onFailure {
            runCatching { file.delete() }
        }.getOrNull()
    }

    fun captureFromWebView(tabId: String, webView: WebView, persistToDisk: Boolean = true): Bitmap? {
        val w = webView.width
        val h = webView.height
        if (w <= 0 || h <= 0 || webView.visibility != View.VISIBLE || !webView.isAttachedToWindow) return null
        return runCatching {
            val scale = (MAX_WIDTH_PX.toFloat() / w.toFloat()).coerceAtMost(1f)
            val tw = (w * scale).toInt().coerceIn(1, MAX_WIDTH_PX)
            val th = (h * scale).toInt().coerceIn(1, MAX_HEIGHT_PX)
            val bitmap = Bitmap.createBitmap(tw, th, Bitmap.Config.RGB_565)
            val canvas = Canvas(bitmap)
            canvas.scale(scale, scale)
            webView.draw(canvas)
            if (isMostlyBlank(bitmap)) {
                bitmap.recycle()
                return null
            }
            memoryCache.put(tabId, bitmap)
            if (persistToDisk) {
                val copy = bitmap.copy(Bitmap.Config.RGB_565, false)
                if (copy != null) saveToDiskAsync(tabId, copy)
            }
            bitmap
        }.getOrNull()
    }

    /**
     * Deletes orphaned `.webp` thumbnails on disk whose tab IDs are no longer open.
     */
    fun pruneOrphans(activeTabIds: Set<String>) {
        if (diskExecutor.isShutdown) return
        val allowedNames = activeTabIds.map { id ->
            val safeKey = id.replace(SAFE_KEY_REGEX, "_")
            "$safeKey.webp"
        }.toSet()
        diskExecutor.execute {
            runCatching {
                diskDir.listFiles()?.forEach { file ->
                    if (file.isFile && file.name.endsWith(".webp") && file.name !in allowedNames) {
                        file.delete()
                    }
                }
            }
        }
    }

    private fun isMostlyBlank(bitmap: Bitmap): Boolean {
        val w = bitmap.width
        val h = bitmap.height
        if (w < 8 || h < 8) return true
        val sampleX = intArrayOf(w / 6, w / 2, (w * 5) / 6)
        val sampleY = intArrayOf(h / 6, h / 2, (h * 5) / 6)
        val first = bitmap.getPixel(sampleX[0], sampleY[0])
        for (x in sampleX) {
            for (y in sampleY) {
                if (bitmap.getPixel(x, y) != first) return false
            }
        }
        return true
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
        val safeKey = tabId.replace(SAFE_KEY_REGEX, "_")
        return File(diskDir, "$safeKey.webp")
    }

    private fun saveToDiskAsync(tabId: String, bitmapCopy: Bitmap) {
        val target = thumbFile(tabId)
        val tmp = File(diskDir, "${target.name}.tmp")
        if (diskExecutor.isShutdown) {
            bitmapCopy.recycle()
            return
        }
        diskExecutor.execute {
            try {
                if (bitmapCopy.isRecycled) return@execute
                runCatching {
                    FileOutputStream(tmp).use { out ->
                        val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                            Bitmap.CompressFormat.WEBP_LOSSY
                        } else {
                            @Suppress("DEPRECATION")
                            Bitmap.CompressFormat.WEBP
                        }
                        bitmapCopy.compress(format, 75, out)
                        out.flush()
                    }
                    if (!tmp.renameTo(target)) {
                        target.delete()
                        tmp.renameTo(target)
                    }
                }.onFailure {
                    runCatching { tmp.delete() }
                }
            } finally {
                if (!bitmapCopy.isRecycled) bitmapCopy.recycle()
            }
        }
    }

    companion object {
        private const val MAX_WIDTH_PX = 720
        private const val MAX_HEIGHT_PX = 1600
        private val SAFE_KEY_REGEX = Regex("[^a-zA-Z0-9._-]")
    }
}
