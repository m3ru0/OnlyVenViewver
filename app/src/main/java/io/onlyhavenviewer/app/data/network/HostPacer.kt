package io.onlyhavenviewer.app.data.network

import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

class AdaptiveRateLimitInterceptor(
    private val apiMinSpacingMs: Long = 100L,
    private val maxRetries429: Int = 2,
) : Interceptor {

    private val lastRequestByHost = ConcurrentHashMap<String, Long>()
    private val hostLocks = ConcurrentHashMap<String, Any>()

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val host = request.url.host.lowercase()
        val isApiCall = request.url.pathSegments.firstOrNull() == "api"

        if (isApiCall && apiMinSpacingMs > 0L) {
            paceHost(host)
        }

        var response = chain.proceed(request)
        var attempt = 0
        while (response.code == 429 && attempt < maxRetries429 && !chain.call().isCanceled()) {
            val retryAfterSec = response.header("Retry-After")?.trim()?.toLongOrNull()
            val waitMs = ((retryAfterSec ?: (attempt + 1L)) * 1000L).coerceIn(500L, 6000L)
            response.close()
            try {
                Thread.sleep(waitMs)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
                throw IOException("Solicitud interrumpida durante espera por límite 429")
            }
            attempt++
            response = chain.proceed(request)
        }
        return response
    }

    private fun paceHost(host: String) {
        val lock = hostLocks.computeIfAbsent(host) { Any() }
        synchronized(lock) {
            val now = System.currentTimeMillis()
            val prev = lastRequestByHost[host] ?: 0L
            val waitMs = (prev + apiMinSpacingMs) - now
            if (waitMs > 0L) {
                try {
                    Thread.sleep(waitMs)
                } catch (_: InterruptedException) {
                    Thread.currentThread().interrupt()
                }
            }
            lastRequestByHost[host] = System.currentTimeMillis()
        }
    }
}
