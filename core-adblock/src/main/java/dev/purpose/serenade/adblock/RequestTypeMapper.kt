package dev.purpose.serenade.adblock

import java.util.Locale

/**
 * Maps HTTP request headers and URLs to accurate `adblock-rust` resource types
 * using zero-allocation header scanning to minimize `shouldInterceptRequest` overhead.
 */
object RequestTypeMapper {
    fun resolve(
        url: String,
        isForMainFrame: Boolean,
        headers: Map<String, String> = emptyMap(),
    ): String {
        if (isForMainFrame) return "main_frame"

        if (headers.isNotEmpty()) {
            var fetchDest: String? = null
            var accept: String? = null
            for ((k, v) in headers) {
                if (fetchDest == null && k.equals("sec-fetch-dest", ignoreCase = true)) {
                    fetchDest = v
                } else if (accept == null && k.equals("accept", ignoreCase = true)) {
                    accept = v
                }
                if (fetchDest != null && accept != null) break
            }

            if (!fetchDest.isNullOrBlank()) {
                return when (fetchDest.trim().lowercase(Locale.ROOT)) {
                    "document", "iframe", "frame" -> "sub_frame"
                    "embed", "object" -> "object"
                    "script", "worker", "sharedworker", "serviceworker" -> "script"
                    "style" -> "stylesheet"
                    "image" -> "image"
                    "font" -> "font"
                    "audio", "video", "track" -> "media"
                    "empty" -> "xmlhttprequest"
                    else -> "other"
                }
            }

            if (!accept.isNullOrBlank()) {
                val acc = accept.lowercase(Locale.ROOT)
                if (acc.contains("text/html") || acc.contains("application/xhtml+xml")) return "sub_frame"
                if (acc.contains("text/css")) return "stylesheet"
                if (acc.contains("image/")) return "image"
                if (acc.contains("font/")) return "font"
            }
        }

        val endIdx = findPathEnd(url)
        val dotIdx = url.lastIndexOf('.', startIndex = (endIdx - 1).coerceAtLeast(0))
        val slashIdx = url.lastIndexOf('/', startIndex = (endIdx - 1).coerceAtLeast(0))
        if (dotIdx <= slashIdx || dotIdx < 0) return "other"

        val extLen = endIdx - dotIdx - 1
        if (extLen <= 0 || extLen > 8) return "other"
        return when (url.substring(dotIdx + 1, endIdx).lowercase(Locale.ROOT)) {
            "js", "mjs", "cjs" -> "script"
            "css" -> "stylesheet"
            "png", "jpg", "jpeg", "webp", "gif", "svg", "avif", "ico" -> "image"
            "woff2", "woff", "ttf", "otf" -> "font"
            "mp4", "m3u8", "mpd", "webm", "mp3", "m4a", "ogg", "wav" -> "media"
            "json", "xml", "wasm" -> "xmlhttprequest"
            else -> "other"
        }
    }

    private fun findPathEnd(url: String): Int {
        val q = url.indexOf('?')
        val h = url.indexOf('#')
        return when {
            q >= 0 && h >= 0 -> minOf(q, h)
            q >= 0 -> q
            h >= 0 -> h
            else -> url.length
        }
    }
}
