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

            val isDowngrade = prevUrl.isHttps && !nextUrl.isHttps
            val sameHost = prevUrl.host.equals(nextUrl.host, ignoreCase = true)
            val sameTopDomain = isSameRegistrableDomain(prevUrl, nextUrl)

            val builder = request.newBuilder().url(nextUrl)
            if (isDowngrade || !sameTopDomain) {
                builder.removeHeader("Cookie")
            }
            if (isDowngrade || !sameHost) {
                builder.removeHeader("Authorization")
            }
            if (isDowngrade) {
                builder.removeHeader("Referer")
            }
            if (code == 303 || ((code == 301 || code == 302) && request.method.equals("POST", ignoreCase = true))) {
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

    companion object {
        const val MAX_REDIRECTS = 20
    }
}
