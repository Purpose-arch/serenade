package dev.purpose.serenade.data.search

import java.net.URI
import java.util.Locale

/**
 * Universally strips known tracking query parameters (`utm_*`, `fbclid`, `gclid`, `yclid`, etc.)
 * from HTTP/HTTPS URLs while preserving all functional query parameters and fragments.
 */
object UrlTrackingCleaner {

    private val EXACT_TRACKING_PARAMS: Set<String> = setOf(
        "fbclid",
        "gclid",
        "gclsrc",
        "dclid",
        "yclid",
        "ysclid",
        "msclkid",
        "twclid",
        "ttclid",
        "igshid",
        "igsh",
        "mc_cid",
        "mc_eid",
        "ref_src",
        "ref_url",
        "spm",
        "mkt_tok",
        "_hsenc",
        "_hsmi",
        "oly_anon_id",
        "oly_enc_id",
        "vero_id",
        "s_kwcid",
    )

    private val TRACKING_PREFIXES = arrayOf(
        "utm_",
        "ga_",
        "hsa_",
        "pk_",
        "mtm_",
    )

    fun isTrackingParam(name: String): Boolean {
        val lower = name.lowercase(Locale.ROOT)
        if (lower in EXACT_TRACKING_PARAMS) return true
        return TRACKING_PREFIXES.any { lower.startsWith(it) }
    }

    fun clean(rawUrl: String): String {
        if (rawUrl.isBlank() || !rawUrl.contains('?')) return rawUrl
        if (!rawUrl.startsWith("https://", ignoreCase = true) && !rawUrl.startsWith("http://", ignoreCase = true)) {
            return rawUrl
        }
        val uri = runCatching { URI(rawUrl) }.getOrNull() ?: return rawUrl
        val query = uri.rawQuery ?: return rawUrl
        val pairs = query.split('&')
        val kept = ArrayList<String>(pairs.size)
        var removedAny = false
        for (pair in pairs) {
            if (pair.isEmpty()) continue
            val key = pair.substringBefore('=')
            if (isTrackingParam(key)) {
                removedAny = true
            } else {
                kept.add(pair)
            }
        }
        if (!removedAny) return rawUrl
        val newQuery = if (kept.isEmpty()) null else kept.joinToString("&")
        return runCatching {
            URI(
                uri.scheme,
                uri.rawAuthority,
                uri.rawPath,
                newQuery,
                uri.rawFragment,
            ).toString()
        }.getOrDefault(rawUrl)
    }
}
