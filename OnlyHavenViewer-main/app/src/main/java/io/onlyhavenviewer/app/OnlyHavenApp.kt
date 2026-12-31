package io.onlyhavenviewer.app

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import io.onlyhavenviewer.app.data.local.AppDatabase
import io.onlyhavenviewer.app.data.network.OnlyHavenClient
import io.onlyhavenviewer.app.data.network.WebViewCookieJar
import io.onlyhavenviewer.app.data.prefs.AppPreferences
import io.onlyhavenviewer.app.data.repository.OnlyHavenRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class OnlyHavenApp : Application(), ImageLoaderFactory {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var preferences: AppPreferences
        private set

    lateinit var database: AppDatabase
        private set

    lateinit var cookieJar: WebViewCookieJar
        private set

    lateinit var client: OnlyHavenClient
        private set

    lateinit var repository: OnlyHavenRepository
        private set

    override fun onCreate() {
        super.onCreate()
        preferences = AppPreferences(this)
        database = AppDatabase.getInstance(this)
        cookieJar = WebViewCookieJar()
        client = OnlyHavenClient(this, preferences, cookieJar)
        repository = OnlyHavenRepository(client, database, preferences)

        appScope.launch {
            preferences.getCurrent()
        }
    }

    override fun newImageLoader(): ImageLoader = ImageLoader.Builder(this)
        .okHttpClient { client.imageOkHttpClient }
        .memoryCache {
            MemoryCache.Builder(this)
                .maxSizePercent(0.25)
                .build()
        }
        .diskCache {
            DiskCache.Builder()
                .directory(cacheDir.resolve("coil_image_cache"))
                .maxSizeBytes(180L * 1024L * 1024L)
                .build()
        }
        .crossfade(true)
        .build()
}
