package dev.purpose.serenade.adblock

import android.webkit.WebResourceResponse

/**
 * Typed synthetic `200 OK` responses for blocked subresources (ported from ClintBrowser).
 * Returning a valid empty JS/CSS/JSON or a 1×1 transparent GIF avoids broken-image icons
 * and suppresses `onerror`-based anti-adblock probes without network traffic.
 */
object BlockedResponse {

    private val TRANSPARENT_GIF: ByteArray = byteArrayOf(
        0x47, 0x49, 0x46, 0x38, 0x39, 0x61,
        0x01, 0x00, 0x01, 0x00,
        0x80.toByte(), 0x00, 0x00,
        0x00, 0x00, 0x00,
        0xff.toByte(), 0xff.toByte(), 0xff.toByte(),
        0x21, 0xf9.toByte(), 0x04, 0x01, 0x00, 0x00, 0x00, 0x00,
        0x2c,
        0x00, 0x00, 0x00, 0x00,
        0x01, 0x00, 0x01, 0x00,
        0x00,
        0x02, 0x02, 0x44, 0x01, 0x00,
        0x3b,
    )

    private val EMPTY_BYTES = ByteArray(0)

    internal val BASE_HEADERS = mapOf(
        "Access-Control-Allow-Origin" to "*",
        "Access-Control-Allow-Methods" to "GET, POST, OPTIONS",
        "Access-Control-Allow-Headers" to "*",
        "Cache-Control" to "no-store",
    )

    fun forResourceType(resourceType: String): WebResourceResponse = when (resourceType) {
        "script" -> WebResourceResponse(
            "application/javascript",
            "UTF-8",
            200,
            "OK",
            BASE_HEADERS + mapOf("Content-Type" to "application/javascript; charset=utf-8"),
            EMPTY_BYTES.inputStream(),
        )
        "stylesheet" -> WebResourceResponse(
            "text/css",
            "UTF-8",
            200,
            "OK",
            BASE_HEADERS + mapOf("Content-Type" to "text/css; charset=utf-8"),
            EMPTY_BYTES.inputStream(),
        )
        "image" -> WebResourceResponse(
            "image/gif",
            "binary",
            200,
            "OK",
            BASE_HEADERS + mapOf("Content-Type" to "image/gif"),
            TRANSPARENT_GIF.inputStream(),
        )
        "xmlhttprequest", "xhr", "fetch" -> WebResourceResponse(
            "application/json",
            "UTF-8",
            200,
            "OK",
            BASE_HEADERS + mapOf("Content-Type" to "application/json; charset=utf-8"),
            EMPTY_BYTES.inputStream(),
        )
        "media" -> WebResourceResponse(
            "video/mp4",
            "binary",
            200,
            "OK",
            BASE_HEADERS + mapOf("Content-Type" to "video/mp4"),
            EMPTY_BYTES.inputStream(),
        )
        "font" -> WebResourceResponse(
            "font/woff2",
            "binary",
            200,
            "OK",
            BASE_HEADERS + mapOf("Content-Type" to "font/woff2"),
            EMPTY_BYTES.inputStream(),
        )
        "main_frame" -> WebResourceResponse(
            "text/plain",
            "UTF-8",
            403,
            "Forbidden",
            mapOf("Cache-Control" to "no-store"),
            EMPTY_BYTES.inputStream(),
        )
        else -> WebResourceResponse(
            "text/plain",
            "UTF-8",
            200,
            "OK",
            BASE_HEADERS + mapOf("Content-Type" to "text/plain; charset=utf-8"),
            EMPTY_BYTES.inputStream(),
        )
    }
}
