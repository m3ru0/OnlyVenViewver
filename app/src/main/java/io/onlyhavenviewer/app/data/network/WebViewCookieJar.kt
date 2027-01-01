package io.onlyhavenviewer.app.data.network

import android.webkit.CookieManager
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

class WebViewCookieJar : CookieJar {

    private val cookieManager: CookieManager?
        get() = runCatching { CookieManager.getInstance() }.getOrNull()

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        val manager = cookieManager ?: return
        val urlString = url.toString()
        runCatching {
            cookies.forEach { cookie ->
                manager.setCookie(urlString, cookie.toString())
            }
            manager.flush()
        }
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        val manager = cookieManager ?: return emptyList()
        val raw = runCatching { manager.getCookie(url.toString()) }.getOrNull().orEmpty()
        if (raw.isBlank()) return emptyList()
        return raw.split(';')
            .mapNotNull { part -> Cookie.parse(url, part.trim()) }
    }

    fun getRawCookieHeader(url: String): String =
        runCatching { cookieManager?.getCookie(url) }.getOrNull().orEmpty()

    fun hasSessionCookies(baseUrl: String): Boolean {
        val http = baseUrl.toHttpUrlOrNull() ?: return false
        val cookies = loadForRequest(http)
        if (cookies.isEmpty()) return false
        val authHints = listOf("session", "sid", "auth", "token", "jwt", "user", "login", "remember", "connect")
        return cookies.any { cookie ->
            val lower = cookie.name.lowercase()
            cookie.value.isNotBlank() && authHints.any { hint -> lower.contains(hint) }
        }
    }

    fun flushCookies() {
        runCatching { cookieManager?.flush() }
    }

    fun clearAllCookies() {
        val manager = cookieManager ?: return
        runCatching {
            manager.removeAllCookies(null)
            manager.flush()
        }
    }
}
