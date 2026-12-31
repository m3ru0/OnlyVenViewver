package io.onlyhavenviewer.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import io.onlyhavenviewer.app.data.model.resolveMediaUrl
import io.onlyhavenviewer.app.data.prefs.UserSettings
import io.onlyhavenviewer.app.ui.components.EmptyStateBox
import io.onlyhavenviewer.app.ui.components.ErrorStateBox
import io.onlyhavenviewer.app.ui.components.LoadingStateBox
import io.onlyhavenviewer.app.ui.components.PostListCard
import io.onlyhavenviewer.app.ui.components.ServiceBadge
import io.onlyhavenviewer.app.ui.components.formatCompactCount
import io.onlyhavenviewer.app.ui.components.formatEpochDate
import io.onlyhavenviewer.app.ui.viewmodel.CreatorDetailViewModel
import io.onlyhavenviewer.app.ui.viewmodel.CreatorPostFilter
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CreatorDetailScreen(
    viewModel: CreatorDetailViewModel,
    settings: UserSettings,
    onBack: () -> Unit,
    onOpenPost: (service: String, creatorId: String, postId: String) -> Unit,
    onOpenWebView: (url: String) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val isFav by viewModel.isFavorite.collectAsStateWithLifecycle()
    val favPostKeys by viewModel.favoritePostKeys.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val creatorWebUrl = remember(settings.normalizedBaseUrl, viewModel.service, viewModel.creatorId) {
        "${settings.normalizedBaseUrl}/creators/${viewModel.service}/${viewModel.creatorId}"
    }

    val listState = rememberLazyListState()
    val shouldLoadMore by remember {
        derivedStateOf {
            val total = listState.layoutInfo.totalItemsCount
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            total > 0 && lastVisible >= total - 4
        }
    }

    LaunchedEffect(shouldLoadMore, state.hasMore, state.isLoading, state.isLoadingMore) {
        if (shouldLoadMore && state.hasMore && !state.isLoading && !state.isLoadingMore) {
            viewModel.loadMorePosts()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver")
                    }
                },
                title = {
                    Text(
                        text = state.detail?.summary?.name ?: "Creador",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                actions = {
                    IconButton(onClick = {
                        viewModel.toggleCreatorFavorite { msg ->
                            scope.launch { snackbarHostState.showSnackbar(msg) }
                        }
                    }) {
                        Icon(
                            imageVector = if (isFav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = "Favorito",
                            tint = if (isFav) Color(0xFFFF6B9D) else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    IconButton(onClick = { onOpenWebView(creatorWebUrl) }) {
                        Icon(Icons.Rounded.Language, contentDescription = "Abrir en WebView")
                    }
                    IconButton(onClick = { viewModel.loadAll() }) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Recargar")
                    }
                },
            )
        },
    ) { innerPadding ->
        when {
            state.isLoading && state.detail == null -> {
                LoadingStateBox("Cargando perfil...", modifier = Modifier.padding(innerPadding))
            }
            state.error != null && state.detail == null -> {
                ErrorStateBox(
                    message = state.error.orEmpty(),
                    onRetry = { viewModel.loadAll() },
                    onOpenWebView = { onOpenWebView(creatorWebUrl) },
                    modifier = Modifier.padding(innerPadding),
                )
            }
            else -> {
                val detail = state.detail ?: return@Scaffold
                val summary = detail.summary
                val headerUrl = resolveMediaUrl(summary.headerPath, settings.normalizedBaseUrl, settings.imgUrl, settings.cdnUrl)
                val avatarUrl = resolveMediaUrl(summary.avatarPath, settings.normalizedBaseUrl, settings.imgUrl, settings.cdnUrl)
                val visiblePosts = state.visiblePosts

                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(180.dp)
                        ) {
                            AsyncImage(
                                model = headerUrl,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(
                                                Color.Transparent,
                                                MaterialTheme.colorScheme.background.copy(alpha = 0.96f),
                                            )
                                        )
                                    )
                            )
                            Row(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                AsyncImage(
                                    model = avatarUrl,
                                    contentDescription = summary.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(72.dp)
                                        .clip(CircleShape)
                                        .border(2.dp, MaterialTheme.colorScheme.primary, CircleShape)
                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                )
                                Spacer(Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = summary.name,
                                        style = MaterialTheme.typography.headlineSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        ServiceBadge(summary.service)
                                        if (!summary.handle.isNullOrBlank()) {
                                            Text(
                                                text = "@${summary.handle}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(horizontal = 16.dp),
                        ) {
                            summary.postCount?.let { StatPill("$it posts") }
                            summary.imageCount?.takeIf { it > 0 }?.let { StatPill("$it imgs") }
                            summary.videoCount?.takeIf { it > 0 }?.let { StatPill("$it videos") }
                            if (summary.bookmarkedCount > 0L) {
                                StatPill("${formatCompactCount(summary.bookmarkedCount)} favs")
                            }
                            if (!summary.gender.isNullOrBlank()) {
                                StatPill(summary.gender.replace('_', ' '))
                            }
                            val updated = formatEpochDate(summary.updatedMs)
                            if (updated.isNotEmpty()) {
                                StatPill("Act. $updated")
                            }
                        }
                    }

                    if (detail.tags.isNotEmpty()) {
                        item {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(horizontal = 16.dp),
                            ) {
                                detail.tags.take(16).forEach { tag ->
                                    AssistChip(onClick = {}, label = { Text(tag, style = MaterialTheme.typography.labelSmall) })
                                }
                            }
                        }
                    }

                    item {
                        Column(modifier = Modifier.padding(horizontal = 12.dp)) {
                            OutlinedTextField(
                                value = state.localQuery,
                                onValueChange = viewModel::updateLocalQuery,
                                placeholder = { Text("Filtrar posts cargados...") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                                trailingIcon = {
                                    if (state.localQuery.isNotEmpty()) {
                                        IconButton(onClick = { viewModel.updateLocalQuery("") }) {
                                            Icon(Icons.Rounded.Close, contentDescription = "Limpiar")
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Spacer(Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                CreatorPostFilter.entries.forEach { f ->
                                    FilterChip(
                                        selected = state.mediaFilter == f,
                                        onClick = { viewModel.updateMediaFilter(f) },
                                        label = { Text(f.label) },
                                    )
                                }
                            }
                        }
                    }

                    if (visiblePosts.isEmpty()) {
                        item {
                            EmptyStateBox(
                                icon = Icons.Rounded.Image,
                                title = "Sin publicaciones para mostrar",
                                subtitle = "Ajusta el filtro o desliza para cargar más.",
                                modifier = Modifier.height(220.dp),
                            )
                        }
                    } else {
                        items(visiblePosts, key = { it.key }) { post ->
                            PostListCard(
                                post = post,
                                settings = settings,
                                isFavorite = post.key in favPostKeys,
                                onClick = { onOpenPost(post.service, post.creatorId, post.postId) },
                                onToggleFavorite = {
                                    viewModel.togglePostFavorite(post) { msg ->
                                        scope.launch { snackbarHostState.showSnackbar(msg) }
                                    }
                                },
                                modifier = Modifier.padding(horizontal = 12.dp),
                            )
                        }
                    }

                    if (state.isLoadingMore) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(28.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatPill(text: String) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(8.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
        )
    }
}
