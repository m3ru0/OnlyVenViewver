package io.onlyhavenviewer.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.onlyhavenviewer.app.data.model.DeepLinkTarget
import io.onlyhavenviewer.app.data.model.parseOnlyHavenUrl
import io.onlyhavenviewer.app.data.prefs.ThemeMode
import io.onlyhavenviewer.app.ui.navigation.OnlyHavenNavHost
import io.onlyhavenviewer.app.ui.theme.OnlyHavenTheme

class MainActivity : ComponentActivity() {

    private var pendingDeepLink by mutableStateOf<DeepLinkTarget?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        pendingDeepLink = extractDeepLink(intent)

        val app = application as OnlyHavenApp
        setContent {
            val settings by app.preferences.settingsFlow.collectAsStateWithLifecycle(
                initialValue = app.preferences.cachedSettings
            )
            LaunchedEffect(settings) {
                app.preferences.updateCache(settings)
            }

            val darkTheme = when (settings.themeMode) {
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
            }

            OnlyHavenTheme(darkTheme = darkTheme) {
                OnlyHavenNavHost(
                    repository = app.repository,
                    settings = settings,
                    pendingDeepLink = pendingDeepLink,
                    onConsumeDeepLink = { pendingDeepLink = null },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractDeepLink(intent)?.let { pendingDeepLink = it }
    }

    private fun extractDeepLink(intent: Intent?): DeepLinkTarget? {
        if (intent?.action != Intent.ACTION_VIEW) return null
        val rawUrl = intent.dataString ?: return null
        return parseOnlyHavenUrl(rawUrl)
    }
}
