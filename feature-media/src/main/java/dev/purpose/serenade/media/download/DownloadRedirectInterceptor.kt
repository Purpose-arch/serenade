package dev.purpose.serenade.media.download

import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.Response

/**
 * Security-hardened OkHttp redirect interceptor for background downloads:
 * - caps redirect chains at [MAX_REDIRECTS] hops
 * - strips `Cookie` on HTTPS -> HTTP downgrade or cross-domain redirect
 * - strips `Authorization` on HTTPS -> HTTP downgrade or host change
 * - strips `Referer` on HTTPS -> HTTP downgrade
 * - converts `POST` to `GET` on 301/302/303 and drops entity headers
 */
class DownloadRedirectInterceptor(
    private val maxRedirects: Int = MAX_REDIRECTS,
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        var request = chain.request()
        var response = chain.proceed(request)
        var redirectCount = 0

        while (response.isRedirect && redirectCount < maxRedirects) {
            val location = response.header("Location") ?: return response
            val nextUrl = request.url.resolve(location) ?: return response
            val code = response.code
            val prevUrl = request.url
            response.close()

            val decision = decideRedirectPolicy(
                prevIsHttps = prevUrl.isHttps,
                nextIsHttps = nextUrl.isHttps,
                prevHost = prevUrl.host,
                nextHost = nextUrl.host,
                sameRegistrableDomain = isSameRegistrableDomain(prevUrl, nextUrl),
                statusCode = code,
                method = request.method,
            )

            val builder = request.newBuilder().url(nextUrl)
            if (decision.stripCookie) {
                builder.removeHeader("Cookie")
            }
            if (decision.stripAuthorization) {
                builder.removeHeader("Authorization")
            }
            if (decision.stripReferer) {
                builder.removeHeader("Referer")
            }
            if (decision.convertPostToGet) {
                builder.method("GET", null)
                builder.removeHeader("Content-Type")
                builder.removeHeader("Content-Length")
                builder.removeHeader("Transfer-Encoding")
            }

            request = builder.build()
            response = chain.proceed(request)
            redirectCount++
        }
        return response
    }

    private fun isSameRegistrableDomain(a: HttpUrl, b: HttpUrl): Boolean {
        val da = a.topPrivateDomain() ?: a.host
        val db = b.topPrivateDomain() ?: b.host
        return da.equals(db, ignoreCase = true)
    }

    internal data class RedirectDecision(
        val stripCookie: Boolean,
        val stripAuthorization: Boolean,
        val stripReferer: Boolean,
        val convertPostToGet: Boolean,
    )

    companion object {
        const val MAX_REDIRECTS = 20

        internal fun decideRedirectPolicy(
            prevIsHttps: Boolean,
            nextIsHttps: Boolean,
            prevHost: String,
            nextHost: String,
            sameRegistrableDomain: Boolean,
            statusCode: Int,
            method: String,
        ): RedirectDecision {
            val isDowngrade = prevIsHttps && !nextIsHttps
            val sameHost = prevHost.equals(nextHost, ignoreCase = true)
            val convertPostToGet = statusCode == 303 ||
                ((statusCode == 301 || statusCode == 302) && method.equals("POST", ignoreCase = true))
            return RedirectDecision(
                stripCookie = isDowngrade || !sameRegistrableDomain,
                stripAuthorization = isDowngrade || !sameHost,
                stripReferer = isDowngrade || !sameRegistrableDomain,
                convertPostToGet = convertPostToGet,
            )
        }
    }
}
