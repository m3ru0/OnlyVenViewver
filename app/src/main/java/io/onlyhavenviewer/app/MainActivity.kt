package io.onlyhavenviewer.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.onlyhavenviewer.app.data.model.DeepLinkTarget
import io.onlyhavenviewer.app.data.model.parseOnlyHavenUrl
import io.onlyhavenviewer.app.ui.navigation.OnlyHavenNavHost
import io.onlyhavenviewer.app.ui.theme.OnlyHavenViewerTheme

class MainActivity : ComponentActivity() {

    private var pendingDeepLink by mutableStateOf<DeepLinkTarget?>(null)

    private val notifPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* La descarga funciona igual incluso si se rechaza */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        requestNotificationPermissionIfNeeded()
        pendingDeepLink = extractDeepLink(intent)

        val app = application as OnlyHavenViewerApp
        setContent {
            val settings by app.container.preferences.settingsFlow.collectAsStateWithLifecycle(
                initialValue = app.container.preferences.cachedSettings
            )
            LaunchedEffect(settings) {
                app.container.preferences.updateCache(settings)
            }

            OnlyHavenViewerTheme {
                OnlyHavenNavHost(
                    repository = app.container.repository,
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

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val granted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}
