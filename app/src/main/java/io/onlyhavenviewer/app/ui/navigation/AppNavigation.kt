package io.onlyhavenviewer.app.ui.navigation

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DynamicFeed
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import io.onlyhavenviewer.app.data.model.DeepLinkTarget
import io.onlyhavenviewer.app.data.model.DownloadStatus
import io.onlyhavenviewer.app.data.prefs.UserSettings
import io.onlyhavenviewer.app.data.repository.OnlyHavenRepository
import io.onlyhavenviewer.app.ui.components.FloatingBottomBar
import io.onlyhavenviewer.app.ui.components.FloatingNavTab
import io.onlyhavenviewer.app.ui.components.PlaybackSessionRegistry
import io.onlyhavenviewer.app.ui.components.VideoPlaybackPayload
import io.onlyhavenviewer.app.ui.screens.CreatorDetailScreen
import io.onlyhavenviewer.app.ui.screens.DownloadsScreen
import io.onlyhavenviewer.app.ui.screens.ExploreScreen
import io.onlyhavenviewer.app.ui.screens.FavoritesScreen
import io.onlyhavenviewer.app.ui.screens.FeedScreen
import io.onlyhavenviewer.app.ui.screens.HistoryScreen
import io.onlyhavenviewer.app.ui.screens.PostDetailScreen
import io.onlyhavenviewer.app.ui.screens.SettingsScreen
import io.onlyhavenviewer.app.ui.screens.VideoPlayerScreen
import io.onlyhavenviewer.app.ui.screens.WebViewScreen
import io.onlyhavenviewer.app.ui.theme.Surface0
import io.onlyhavenviewer.app.ui.viewmodel.CreatorDetailViewModel
import io.onlyhavenviewer.app.ui.viewmodel.DownloadsViewModel
import io.onlyhavenviewer.app.ui.viewmodel.ExploreViewModel
import io.onlyhavenviewer.app.ui.viewmodel.FavoritesViewModel
import io.onlyhavenviewer.app.ui.viewmodel.FeedViewModel
import io.onlyhavenviewer.app.ui.viewmodel.HistoryViewModel
import io.onlyhavenviewer.app.ui.viewmodel.PostDetailViewModel
import io.onlyhavenviewer.app.ui.viewmodel.SettingsViewModel
import io.onlyhavenviewer.app.ui.viewmodel.simpleFactory
import kotlinx.coroutines.launch
import java.util.UUID

object AppRoutes {
    const val FEED = "feed"
    const val EXPLORE = "explore"
    const val FAVORITES = "favorites"
    const val DOWNLOADS = "downloads"
    const val SETTINGS = "settings"
    const val HISTORY = "history"
    const val CREATOR = "creator/{service}/{creatorId}"
    const val POST = "post/{service}/{creatorId}/{postId}"
    const val VIDEO = "video/{sessionId}"
    const val WEBVIEW = "webview?url={url}&sync={sync}"

    fun creator(service: String, creatorId: String) =
        "creator/${Uri.encode(service)}/${Uri.encode(creatorId)}"

    fun post(service: String, creatorId: String, postId: String) =
        "post/${Uri.encode(service)}/${Uri.encode(creatorId)}/${Uri.encode(postId)}"

    fun video(sessionId: String) = "video/${Uri.encode(sessionId)}"

    fun webView(url: String, showSync: Boolean = false) =
        "webview?url=${Uri.encode(url)}&sync=$showSync"
}

@Composable
fun OnlyHavenNavHost(
    repository: OnlyHavenRepository,
    settings: UserSettings,
    pendingDeepLink: DeepLinkTarget?,
    onConsumeDeepLink: () -> Unit,
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val showMessage: (String) -> Unit = remember {
        { msg ->
            scope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                snackbarHostState.showSnackbar(msg)
            }
        }
    }

    // Selector persistente de carpeta SAF compartido por Ajustes y Descargas
    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            context.contentResolver.takePersistableUriPermission(uri, flags)
        }
        scope.launch {
            repository.preferences.setDownloadFolder(uri)
            showMessage("Carpeta de descargas guardada")
        }
    }

    val downloads by repository.downloadsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val activeDownloadCount = remember(downloads) {
        downloads.count {
            it.status in setOf(
                DownloadStatus.QUEUED,
                DownloadStatus.RESOLVING,
                DownloadStatus.DOWNLOADING,
                DownloadStatus.COMPRESSING,
                DownloadStatus.SAVING,
            )
        }
    }

    val tabs = remember(activeDownloadCount) {
        listOf(
            FloatingNavTab(AppRoutes.FEED, "Feed", Icons.Rounded.DynamicFeed),
            FloatingNavTab(AppRoutes.EXPLORE, "Explorar", Icons.Rounded.Search),
            FloatingNavTab(AppRoutes.FAVORITES, "Favoritos", Icons.Rounded.Bookmarks),
            FloatingNavTab(AppRoutes.DOWNLOADS, "Descargas", Icons.Rounded.Download, badgeCount = activeDownloadCount),
            FloatingNavTab(AppRoutes.SETTINGS, "Ajustes", Icons.Rounded.Settings),
        )
    }

    val topLevelRoutes = remember {
        setOf(
            AppRoutes.FEED,
            AppRoutes.EXPLORE,
            AppRoutes.FAVORITES,
            AppRoutes.DOWNLOADS,
            AppRoutes.SETTINGS,
        )
    }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val showBottomBar = currentRoute in topLevelRoutes

    val navigateToTopLevel: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    val openVideoFullscreen: (VideoPlaybackPayload) -> Unit = { payload ->
        val id = UUID.randomUUID().toString()
        PlaybackSessionRegistry.put(id, payload)
        repository.putPendingVideo(id, payload.url, payload.title)
        navController.navigate(AppRoutes.video(id))
    }

    LaunchedEffect(pendingDeepLink) {
        val target = pendingDeepLink ?: return@LaunchedEffect
        when (target) {
            is DeepLinkTarget.Creator -> navController.navigate(AppRoutes.creator(target.service, target.creatorId))
            is DeepLinkTarget.Post -> navController.navigate(AppRoutes.post(target.service, target.creatorId, target.postId))
        }
        onConsumeDeepLink()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Surface0),
    ) {
        NavHost(
            navController = navController,
            startDestination = AppRoutes.FEED,
            modifier = Modifier.fillMaxSize(),
        ) {
            composable(AppRoutes.FEED) {
                val vm: FeedViewModel = viewModel(factory = simpleFactory { FeedViewModel(repository) })
                FeedScreen(
                    viewModel = vm,
                    settings = settings,
                    onOpenCreator = { s, c -> navController.navigate(AppRoutes.creator(s, c)) },
                    onOpenPost = { s, c, p -> navController.navigate(AppRoutes.post(s, c, p)) },
                    onGoExplore = { navigateToTopLevel(AppRoutes.EXPLORE) },
                    onOpenLogin = { navController.navigate(AppRoutes.webView("${settings.normalizedBaseUrl}/login", showSync = true)) },
                    onOpenHistory = { navController.navigate(AppRoutes.HISTORY) },
                    onMessage = showMessage,
                )
            }

            composable(AppRoutes.EXPLORE) {
                val vm: ExploreViewModel = viewModel(factory = simpleFactory { ExploreViewModel(repository) })
                ExploreScreen(
                    viewModel = vm,
                    settings = settings,
                    onOpenCreator = { s, c -> navController.navigate(AppRoutes.creator(s, c)) },
                    onOpenHistory = { navController.navigate(AppRoutes.HISTORY) },
                    onMessage = showMessage,
                )
            }

            composable(AppRoutes.FAVORITES) {
                val vm: FavoritesViewModel = viewModel(factory = simpleFactory { FavoritesViewModel(repository) })
                FavoritesScreen(
                    viewModel = vm,
                    settings = settings,
                    onOpenCreator = { s, c -> navController.navigate(AppRoutes.creator(s, c)) },
                    onOpenPost = { s, c, p -> navController.navigate(AppRoutes.post(s, c, p)) },
                    onGoExplore = { navigateToTopLevel(AppRoutes.EXPLORE) },
                    onMessage = showMessage,
                )
            }

            composable(AppRoutes.DOWNLOADS) {
                val vm: DownloadsViewModel = viewModel(factory = simpleFactory { DownloadsViewModel(repository) })
                DownloadsScreen(
                    viewModel = vm,
                    settings = settings,
                    onPickFolderShortcut = { folderPickerLauncher.launch(null) },
                    onMessage = showMessage,
                )
            }

            composable(AppRoutes.SETTINGS) {
                val vm: SettingsViewModel = viewModel(factory = simpleFactory { SettingsViewModel(repository) })
                SettingsScreen(
                    viewModel = vm,
                    settings = settings,
                    onOpenLogin = { navController.navigate(AppRoutes.webView("${settings.normalizedBaseUrl}/login", showSync = true)) },
                    onOpenHistory = { navController.navigate(AppRoutes.HISTORY) },
                    onPickFolder = { folderPickerLauncher.launch(null) },
                    onMessage = showMessage,
                )
            }

            composable(AppRoutes.HISTORY) {
                val vm: HistoryViewModel = viewModel(factory = simpleFactory { HistoryViewModel(repository) })
                HistoryScreen(
                    viewModel = vm,
                    settings = settings,
                    onBack = { navController.popBackStack() },
                    onOpenCreator = { s, c -> navController.navigate(AppRoutes.creator(s, c)) },
                    onOpenPost = { s, c, p -> navController.navigate(AppRoutes.post(s, c, p)) },
                )
            }

            composable(
                route = AppRoutes.CREATOR,
                arguments = listOf(
                    navArgument("service") { type = NavType.StringType },
                    navArgument("creatorId") { type = NavType.StringType },
                ),
            ) { entry ->
                val service = Uri.decode(entry.arguments?.getString("service").orEmpty())
                val creatorId = Uri.decode(entry.arguments?.getString("creatorId").orEmpty())
                val vm: CreatorDetailViewModel = viewModel(
                    key = "creator_$service:$creatorId",
                    factory = simpleFactory { CreatorDetailViewModel(service, creatorId, repository) },
                )
                CreatorDetailScreen(
                    viewModel = vm,
                    settings = settings,
                    onBack = { navController.popBackStack() },
                    onOpenPost = { s, c, p -> navController.navigate(AppRoutes.post(s, c, p)) },
                    onOpenWebUrl = { url -> navController.navigate(AppRoutes.webView(url)) },
                    onMessage = showMessage,
                )
            }

            composable(
                route = AppRoutes.POST,
                arguments = listOf(
                    navArgument("service") { type = NavType.StringType },
                    navArgument("creatorId") { type = NavType.StringType },
                    navArgument("postId") { type = NavType.StringType },
                ),
            ) { entry ->
                val service = Uri.decode(entry.arguments?.getString("service").orEmpty())
                val creatorId = Uri.decode(entry.arguments?.getString("creatorId").orEmpty())
                val postId = Uri.decode(entry.arguments?.getString("postId").orEmpty())
                val vm: PostDetailViewModel = viewModel(
                    key = "post_$service:$creatorId:$postId",
                    factory = simpleFactory { PostDetailViewModel(service, creatorId, postId, repository) },
                )
                PostDetailScreen(
                    viewModel = vm,
                    settings = settings,
                    mediaOkHttpClient = repository.client.mediaStreamOkHttpClient,
                    defaultMediaHeaders = repository.client.defaultMediaHeaders(),
                    onBack = { navController.popBackStack() },
                    onOpenCreator = { s, c -> navController.navigate(AppRoutes.creator(s, c)) },
                    onOpenVideoFullscreen = openVideoFullscreen,
                    onOpenWebUrl = { url -> navController.navigate(AppRoutes.webView(url)) },
                    onMessage = showMessage,
                )
            }

            composable(
                route = AppRoutes.VIDEO,
                arguments = listOf(navArgument("sessionId") { type = NavType.StringType }),
            ) { entry ->
                val sessionId = Uri.decode(entry.arguments?.getString("sessionId").orEmpty())
                val payload = PlaybackSessionRegistry.get(sessionId)
                    ?: repository.getPendingVideo(sessionId)?.let { (url, title) ->
                        VideoPlaybackPayload(
                            url = url,
                            title = title,
                            fileName = "video.mp4",
                            creatorName = null,
                            creatorId = "perfil",
                            headers = repository.client.defaultMediaHeaders(),
                        )
                    }
                if (payload != null) {
                    VideoPlayerScreen(
                        payload = payload,
                        okHttpClient = repository.client.mediaStreamOkHttpClient,
                        onBack = { navController.popBackStack() },
                        onDownload = {
                            scope.launch {
                                repository.enqueueMediaDownload(
                                    url = payload.url,
                                    suggestedFileName = payload.fileName,
                                    creatorName = payload.creatorName,
                                    creatorId = payload.creatorId,
                                    isVideo = true,
                                )
                                showMessage("Video añadido a descargas")
                            }
                        },
                    )
                } else {
                    LaunchedEffect(Unit) { navController.popBackStack() }
                }
            }

            composable(
                route = AppRoutes.WEBVIEW,
                arguments = listOf(
                    navArgument("url") { type = NavType.StringType; defaultValue = "" },
                    navArgument("sync") { type = NavType.BoolType; defaultValue = false },
                ),
            ) { entry ->
                val initialUrl = Uri.decode(entry.arguments?.getString("url").orEmpty())
                    .ifBlank { settings.normalizedBaseUrl }
                val showSync = entry.arguments?.getBoolean("sync") ?: false
                WebViewScreen(
                    initialUrl = initialUrl,
                    showSyncShortcut = showSync,
                    onBack = { navController.popBackStack() },
                    onOpenDeepLink = { target ->
                        when (target) {
                            is DeepLinkTarget.Creator -> navController.navigate(AppRoutes.creator(target.service, target.creatorId))
                            is DeepLinkTarget.Post -> navController.navigate(AppRoutes.post(target.service, target.creatorId, target.postId))
                        }
                    },
                    onSyncFavorites = {
                        scope.launch {
                            val res = runCatching { repository.syncAccountFavorites() }
                            res.onSuccess { showMessage(it.message) }
                                .onFailure { showMessage(it.message ?: "Error al sincronizar") }
                        }
                    },
                )
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = if (showBottomBar) 92.dp else 20.dp),
        )

        if (showBottomBar) {
            FloatingBottomBar(
                tabs = tabs,
                currentRoute = currentRoute,
                onSelect = { tab -> navigateToTopLevel(tab.route) },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}
