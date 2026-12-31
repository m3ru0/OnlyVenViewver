package io.onlyhavenviewer.app.ui.navigation

import android.net.Uri
import android.util.Base64
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import io.onlyhavenviewer.app.data.model.DeepLinkTarget
import io.onlyhavenviewer.app.data.prefs.UserSettings
import io.onlyhavenviewer.app.data.repository.OnlyHavenRepository
import io.onlyhavenviewer.app.ui.screens.CreatorDetailScreen
import io.onlyhavenviewer.app.ui.screens.ExploreScreen
import io.onlyhavenviewer.app.ui.screens.FavoritesScreen
import io.onlyhavenviewer.app.ui.screens.HistoryScreen
import io.onlyhavenviewer.app.ui.screens.PostDetailScreen
import io.onlyhavenviewer.app.ui.screens.SettingsScreen
import io.onlyhavenviewer.app.ui.screens.VideoPlayerScreen
import io.onlyhavenviewer.app.ui.screens.WebViewScreen
import io.onlyhavenviewer.app.ui.viewmodel.CreatorDetailViewModel
import io.onlyhavenviewer.app.ui.viewmodel.ExploreViewModel
import io.onlyhavenviewer.app.ui.viewmodel.FavoritesViewModel
import io.onlyhavenviewer.app.ui.viewmodel.HistoryViewModel
import io.onlyhavenviewer.app.ui.viewmodel.PostDetailViewModel
import io.onlyhavenviewer.app.ui.viewmodel.SettingsViewModel
import io.onlyhavenviewer.app.ui.viewmodel.viewModelFactory

private enum class TopTab(val route: String, val label: String, val icon: ImageVector) {
    EXPLORE("explore", "Explorar", Icons.Rounded.Explore),
    FAVORITES("favorites", "Favoritos", Icons.Rounded.Favorite),
    HISTORY("history", "Historial", Icons.Rounded.History),
    SETTINGS("settings", "Ajustes", Icons.Rounded.Settings),
}

private fun encodeUrlArg(url: String): String =
    Base64.encodeToString(url.toByteArray(Charsets.UTF_8), Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)

private fun decodeUrlArg(encoded: String): String =
    runCatching {
        String(Base64.decode(encoded, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING), Charsets.UTF_8)
    }.getOrDefault(UserSettings.DEFAULT_BASE_URL)

private fun creatorRoute(service: String, creatorId: String) =
    "creator/${Uri.encode(service)}/${Uri.encode(creatorId)}"

private fun postRoute(service: String, creatorId: String, postId: String) =
    "post/${Uri.encode(service)}/${Uri.encode(creatorId)}/${Uri.encode(postId)}"

private fun webViewRoute(url: String) = "webview/${encodeUrlArg(url)}"

@Composable
fun OnlyHavenNavHost(
    repository: OnlyHavenRepository,
    settings: UserSettings,
    pendingDeepLink: DeepLinkTarget?,
    onConsumeDeepLink: () -> Unit,
) {
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val topRoutes = TopTab.entries.map { it.route }.toSet()
    val showBottomBar = currentRoute in topRoutes

    LaunchedEffect(pendingDeepLink) {
        when (val target = pendingDeepLink) {
            is DeepLinkTarget.Creator -> {
                navController.navigate(creatorRoute(target.service, target.creatorId))
                onConsumeDeepLink()
            }
            is DeepLinkTarget.Post -> {
                navController.navigate(postRoute(target.service, target.creatorId, target.postId))
                onConsumeDeepLink()
            }
            null -> Unit
        }
    }

    Scaffold(
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    TopTab.entries.forEach { tab ->
                        val selected = currentRoute == tab.route
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                navController.navigate(tab.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = { Text(tab.label) },
                        )
                    }
                }
            }
        }
    ) { outerPadding ->
        NavHost(
            navController = navController,
            startDestination = TopTab.EXPLORE.route,
            modifier = if (showBottomBar) Modifier.padding(bottom = outerPadding.calculateBottomPadding()) else Modifier,
        ) {
            composable(TopTab.EXPLORE.route) {
                val vm: ExploreViewModel = viewModel(factory = viewModelFactory { ExploreViewModel(repository) })
                ExploreScreen(
                    viewModel = vm,
                    settings = settings,
                    onOpenCreator = { service, id -> navController.navigate(creatorRoute(service, id)) },
                    onOpenWebView = { url -> navController.navigate(webViewRoute(url)) },
                )
            }

            composable(TopTab.FAVORITES.route) {
                val vm: FavoritesViewModel = viewModel(factory = viewModelFactory { FavoritesViewModel(repository) })
                FavoritesScreen(
                    viewModel = vm,
                    settings = settings,
                    onOpenCreator = { service, id -> navController.navigate(creatorRoute(service, id)) },
                    onOpenPost = { service, creatorId, postId -> navController.navigate(postRoute(service, creatorId, postId)) },
                )
            }

            composable(TopTab.HISTORY.route) {
                val vm: HistoryViewModel = viewModel(factory = viewModelFactory { HistoryViewModel(repository) })
                HistoryScreen(
                    viewModel = vm,
                    settings = settings,
                    onOpenCreator = { service, id -> navController.navigate(creatorRoute(service, id)) },
                    onOpenPost = { service, creatorId, postId -> navController.navigate(postRoute(service, creatorId, postId)) },
                )
            }

            composable(TopTab.SETTINGS.route) {
                val vm: SettingsViewModel = viewModel(factory = viewModelFactory { SettingsViewModel(repository) })
                SettingsScreen(
                    viewModel = vm,
                    settings = settings,
                    onOpenWebView = { url -> navController.navigate(webViewRoute(url)) },
                )
            }

            composable(
                route = "creator/{service}/{creatorId}",
                arguments = listOf(
                    navArgument("service") { type = NavType.StringType },
                    navArgument("creatorId") { type = NavType.StringType },
                ),
            ) { entry ->
                val service = Uri.decode(entry.arguments?.getString("service").orEmpty())
                val creatorId = Uri.decode(entry.arguments?.getString("creatorId").orEmpty())
                val vm: CreatorDetailViewModel = viewModel(
                    key = "creator-$service-$creatorId",
                    factory = viewModelFactory { CreatorDetailViewModel(repository, service, creatorId) },
                )
                CreatorDetailScreen(
                    viewModel = vm,
                    settings = settings,
                    onBack = { navController.popBackStack() },
                    onOpenPost = { s, cid, pid -> navController.navigate(postRoute(s, cid, pid)) },
                    onOpenWebView = { url -> navController.navigate(webViewRoute(url)) },
                )
            }

            composable(
                route = "post/{service}/{creatorId}/{postId}",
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
                    key = "post-$service-$creatorId-$postId",
                    factory = viewModelFactory { PostDetailViewModel(repository, service, creatorId, postId) },
                )
                PostDetailScreen(
                    viewModel = vm,
                    okHttpClient = repository.client.okHttpClient,
                    settings = settings,
                    onBack = { navController.popBackStack() },
                    onOpenVideoFullscreen = { vidId -> navController.navigate("video/$vidId") },
                    onOpenWebView = { url -> navController.navigate(webViewRoute(url)) },
                )
            }

            composable(
                route = "video/{videoId}",
                arguments = listOf(navArgument("videoId") { type = NavType.StringType }),
            ) { entry ->
                val vidId = entry.arguments?.getString("videoId").orEmpty()
                val pair = repository.getPendingVideo(vidId)
                if (pair != null) {
                    VideoPlayerScreen(
                        url = pair.first,
                        title = pair.second,
                        okHttpClient = repository.client.okHttpClient,
                        onBack = { navController.popBackStack() },
                    )
                } else {
                    LaunchedEffect(Unit) { navController.popBackStack() }
                }
            }

            composable(
                route = "webview/{encodedUrl}",
                arguments = listOf(navArgument("encodedUrl") { type = NavType.StringType }),
            ) { entry ->
                val url = decodeUrlArg(entry.arguments?.getString("encodedUrl").orEmpty())
                WebViewScreen(
                    initialUrl = url,
                    onBack = { navController.popBackStack() },
                    onOpenDeepLink = { target ->
                        navController.popBackStack()
                        when (target) {
                            is DeepLinkTarget.Creator -> navController.navigate(creatorRoute(target.service, target.creatorId))
                            is DeepLinkTarget.Post -> navController.navigate(postRoute(target.service, target.creatorId, target.postId))
                        }
                    },
                )
            }
        }
    }
}
