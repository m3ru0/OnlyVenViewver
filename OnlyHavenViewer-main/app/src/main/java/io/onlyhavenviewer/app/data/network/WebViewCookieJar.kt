package io.onlyhavenviewer.app.data.network

import android.webkit.CookieManager
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl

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

    fun clearAllCookies() {
        val manager = cookieManager ?: return
        runCatching {
            manager.removeAllCookies(null)
            manager.flush()
        }
    }
}
