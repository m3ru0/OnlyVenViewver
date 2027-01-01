package io.onlyhavenviewer.app.data.di

import android.content.Context
import io.onlyhavenviewer.app.data.download.DownloadScheduler
import io.onlyhavenviewer.app.data.local.LocalJsonStore
import io.onlyhavenviewer.app.data.network.ExternalLinkResolver
import io.onlyhavenviewer.app.data.network.OnlyHavenClient
import io.onlyhavenviewer.app.data.network.WebViewCookieJar
import io.onlyhavenviewer.app.data.prefs.AppPreferences
import io.onlyhavenviewer.app.data.repository.OnlyHavenRepository

class AppContainer private constructor(context: Context) {

    val preferences = AppPreferences(context)
    val store = LocalJsonStore(context)
    val cookieJar = WebViewCookieJar()
    val client = OnlyHavenClient(context, preferences, cookieJar)
    val externalLinkResolver = ExternalLinkResolver(client.mediaStreamOkHttpClient)
    val downloadScheduler = DownloadScheduler(context, store)
    val repository = OnlyHavenRepository(
        client = client,
        store = store,
        preferences = preferences,
        externalLinkResolver = externalLinkResolver,
        downloadScheduler = downloadScheduler,
    )

    companion object {
        @Volatile
        private var instance: AppContainer? = null

        fun ensureInitialized(context: Context): AppContainer {
            return instance ?: synchronized(this) {
                instance ?: AppContainer(context.applicationContext).also { instance = it }
            }
        }
    }
}
