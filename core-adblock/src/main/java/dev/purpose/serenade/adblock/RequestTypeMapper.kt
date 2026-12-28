package dev.purpose.serenade.adblock

/**
 * Maps HTTP request headers and URLs to accurate `adblock-rust` resource types
 * to avoid false positives and missed ads under EasyList / uBO syntax.
 */
object RequestTypeMapper {
    fun resolve(
        url: String,
        isForMainFrame: Boolean,
        headers: Map<String, String> = emptyMap(),
    ): String {
        if (isForMainFrame) return "main_frame"

        val normalized = headers.entries.associate { (k, v) -> k.lowercase() to v.lowercase() }
        val fetchDest = normalized["sec-fetch-dest"]
        if (!fetchDest.isNullOrBlank()) {
            return when (fetchDest) {
                "document", "iframe", "frame", "embed", "object" -> "sub_frame"
                "script", "worker", "sharedworker", "serviceworker" -> "script"
                "style" -> "stylesheet"
                "image" -> "image"
                "font" -> "font"
                "audio", "video", "track" -> "media"
                "empty" -> "xmlhttprequest"
                else -> "other"
            }
        }

        val accept = normalized["accept"].orEmpty()
        if (accept.contains("text/html") || accept.contains("application/xhtml+xml")) return "sub_frame"
        if (accept.contains("text/css")) return "stylesheet"
        if (accept.contains("image/")) return "image"
        if (accept.contains("font/")) return "font"

        val path = url.substringBefore('?').substringBefore('#').lowercase()
        return when {
            path.endsWith(".js") || path.endsWith(".mjs") -> "script"
            path.endsWith(".css") -> "stylesheet"
            path.endsWith(".png") || path.endsWith(".jpg") || path.endsWith(".jpeg") ||
                path.endsWith(".webp") || path.endsWith(".gif") || path.endsWith(".svg") -> "image"
            path.endsWith(".woff2") || path.endsWith(".woff") || path.endsWith(".ttf") -> "font"
            path.endsWith(".mp4") || path.endsWith(".m3u8") || path.endsWith(".mpd") ||
                path.endsWith(".webm") || path.endsWith(".mp3") -> "media"
            path.endsWith(".json") || path.endsWith(".xml") -> "xmlhttprequest"
            else -> "other"
        }
    }
}
