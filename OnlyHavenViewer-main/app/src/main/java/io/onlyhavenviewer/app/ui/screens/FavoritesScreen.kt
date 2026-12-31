package io.onlyhavenviewer.app.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.onlyhavenviewer.app.data.model.CreatorSummary
import io.onlyhavenviewer.app.data.model.PostSummary
import io.onlyhavenviewer.app.data.prefs.UserSettings
import io.onlyhavenviewer.app.ui.components.CreatorGridCard
import io.onlyhavenviewer.app.ui.components.EmptyStateBox
import io.onlyhavenviewer.app.ui.components.PostListCard
import io.onlyhavenviewer.app.ui.viewmodel.FavoritesViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FavoritesScreen(
    viewModel: FavoritesViewModel,
    settings: UserSettings,
    onOpenCreator: (service: String, creatorId: String) -> Unit,
    onOpenPost: (service: String, creatorId: String, postId: String) -> Unit,
) {
    val creators by viewModel.creators.collectAsStateWithLifecycle()
    val posts by viewModel.posts.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val json = viewModel.exportJson()
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(json.toByteArray(Charsets.UTF_8))
                    }
                }
            }.onSuccess {
                snackbarHostState.showSnackbar("Respaldo exportado")
            }.onFailure {
                snackbarHostState.showSnackbar("Error al exportar: ${it.localizedMessage ?: "desconocido"}")
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val raw = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                }.getOrNull()
            }
            if (raw.isNullOrBlank()) {
                snackbarHostState.showSnackbar("No se pudo leer el archivo")
            } else {
                viewModel.importJson(raw) { msg ->
                    scope.launch { snackbarHostState.showSnackbar(msg) }
                }
            }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Favoritos") },
                actions = {
                    IconButton(onClick = { importLauncher.launch(arrayOf("application/json", "text/*")) }) {
                        Icon(Icons.Rounded.UploadFile, contentDescription = "Importar JSON")
                    }
                    IconButton(onClick = { exportLauncher.launch("onlyhaven_favoritos.json") }) {
                        Icon(Icons.Rounded.DownloadForOffline, contentDescription = "Exportar JSON")
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            TabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Creadores (${creators.size})") },
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Posts (${posts.size})") },
                )
            }

            if (selectedTab == 0) {
                if (creators.isEmpty()) {
                    EmptyStateBox(
                        icon = Icons.Rounded.FavoriteBorder,
                        title = "Aún no tienes creadores favoritos",
                        subtitle = "Toca el corazón en cualquier creador para guardarlo localmente.",
                    )
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 156.dp),
                        contentPadding = PaddingValues(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(creators, key = { it.key }) { entity ->
                            CreatorGridCard(
                                creator = CreatorSummary(
                                    service = entity.service,
                                    id = entity.creatorId,
                                    name = entity.name,
                                    handle = entity.handle,
                                ),
                                settings = settings,
                                isFavorite = true,
                                onClick = { onOpenCreator(entity.service, entity.creatorId) },
                                onToggleFavorite = {
                                    viewModel.removeCreator(entity) { msg ->
                                        scope.launch { snackbarHostState.showSnackbar(msg) }
                                    }
                                },
                            )
                        }
                    }
                }
            } else {
                if (posts.isEmpty()) {
                    EmptyStateBox(
                        icon = Icons.Rounded.FavoriteBorder,
                        title = "Aún no tienes posts favoritos",
                        subtitle = "Guarda cualquier publicación para acceder rápido desde aquí.",
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(posts, key = { it.key }) { entity ->
                            PostListCard(
                                post = PostSummary(
                                    service = entity.service,
                                    creatorId = entity.creatorId,
                                    postId = entity.postId,
                                    title = entity.title,
                                    creatorName = entity.creatorName,
                                    publishedMs = entity.publishedMs,
                                    thumbnailPath = entity.thumbnailPath,
                                    imageCount = entity.imageCount,
                                    videoCount = entity.videoCount,
                                    linkCount = entity.linkCount,
                                ),
                                settings = settings,
                                isFavorite = true,
                                onClick = { onOpenPost(entity.service, entity.creatorId, entity.postId) },
                                onToggleFavorite = {
                                    viewModel.removePost(entity) { msg ->
                                        scope.launch { snackbarHostState.showSnackbar(msg) }
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}
