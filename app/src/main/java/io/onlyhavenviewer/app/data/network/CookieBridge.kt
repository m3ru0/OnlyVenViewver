package io.onlyhavenviewer.app.data.network

import android.webkit.CookieManager
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.util.concurrent.ConcurrentHashMap

/**
 * Bridges Android's WebView CookieManager with OkHttp so logins and Cloudflare
 * clearances completed inside WebView automatically flow to native requests,
 * Coil image loading, Media3 video playback and background downloads.
 */
class CookieBridge : CookieJar {

    private val memoryStore = ConcurrentHashMap<String, MutableList<Cookie>>()

    private val webCookieManager: CookieManager?
        get() = runCatching { CookieManager.getInstance() }.getOrNull()

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        if (cookies.isEmpty()) return
        val hostKey = normalizeHostKey(url.host)
        val bucket = memoryStore.getOrPut(hostKey) { mutableListOf() }
        synchronized(bucket) {
            cookies.forEach { incoming ->
                bucket.removeAll { it.name == incoming.name && it.domain == incoming.domain && it.path == incoming.path }
                if (incoming.expiresAt > System.currentTimeMillis()) {
                    bucket.add(incoming)
                }
            }
        }
        val manager = webCookieManager ?: return
        runCatching {
            cookies.forEach { cookie ->
                manager.setCookie(url.toString(), cookie.toString())
            }
            manager.flush()
        }
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        val merged = linkedMapOf<String, Cookie>()

        // 1. Pull cookies set directly in WebView (login + Cloudflare clearance)
        val rawHeader = getRawCookieHeader(url.toString())
        if (!rawHeader.isNullOrBlank()) {
            rawHeader.split(';').forEach { pair ->
                val trimmed = pair.trim()
                if (trimmed.isNotEmpty() && trimmed.contains('=')) {
                    Cookie.parse(url, trimmed)?.let { parsed ->
                        merged[parsed.name] = parsed
                    }
                }
            }
        }

        // 2. Overlay in-memory cookies for matching domains
        val now = System.currentTimeMillis()
        val hostKey = normalizeHostKey(url.host)
        memoryStore.forEach { (storedHost, list) ->
            if (hostKey == storedHost || hostKey.endsWith(".$storedHost")) {
                synchronized(list) {
                    list.removeAll { it.expiresAt < now }
                    list.forEach { cookie ->
                        if (cookie.matches(url)) {
                            merged.putIfAbsent(cookie.name, cookie)
                        }
                    }
                }
            }
        }

        return merged.values.toList()
    }

    fun getRawCookieHeader(url: String): String? {
        val webValue = runCatching { webCookieManager?.getCookie(url) }.getOrNull()
        if (!webValue.isNullOrBlank()) return webValue

        val parsedUrl = url.toHttpUrlOrNull() ?: return null
        val hostKey = normalizeHostKey(parsedUrl.host)
        val collected = mutableListOf<String>()
        memoryStore.forEach { (storedHost, list) ->
            if (hostKey == storedHost || hostKey.endsWith(".$storedHost")) {
                synchronized(list) {
                    list.filter { it.matches(parsedUrl) }.forEach {
                        collected.add("${it.name}=${it.value}")
                    }
                }
            }
        }
        return collected.takeIf { it.isNotEmpty() }?.joinToString("; ")
    }

    fun countCookiesFor(url: String): Int {
        val raw = getRawCookieHeader(url) ?: return 0
        return raw.split(';').count { it.contains('=') && it.substringAfter('=').isNotBlank() }
    }

    fun hasCloudflareClearance(url: String): Boolean {
        val raw = getRawCookieHeader(url).orEmpty()
        return raw.contains("cf_clearance=") || raw.contains("__cf_bm=")
    }

    fun hasLikelyAuthCookie(url: String): Boolean {
        val raw = getRawCookieHeader(url)?.lowercase().orEmpty()
        if (raw.isBlank()) return false
        val knownAuthTokens = listOf("session", "auth", "token", "jwt", "remember", "sid", "logged", "uid", "user")
        return knownAuthTokens.any { token -> raw.contains("$token=") }
    }

    fun flush() {
        runCatching { webCookieManager?.flush() }
    }

    fun clearAll() {
        memoryStore.clear()
        runCatching {
            webCookieManager?.removeAllCookies(null)
            webCookieManager?.flush()
        }
    }

    private fun normalizeHostKey(host: String): String =
        host.lowercase().removePrefix("www.")
}
