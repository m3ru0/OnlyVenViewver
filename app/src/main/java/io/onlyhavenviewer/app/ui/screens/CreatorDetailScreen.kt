package io.onlyhavenviewer.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import io.onlyhavenviewer.app.data.model.PostSummary
import io.onlyhavenviewer.app.data.model.resolveMediaUrl
import io.onlyhavenviewer.app.data.prefs.UserSettings
import io.onlyhavenviewer.app.ui.components.EmptyStateBox
import io.onlyhavenviewer.app.ui.components.ErrorStateBox
import io.onlyhavenviewer.app.ui.components.LoadingStateBox
import io.onlyhavenviewer.app.ui.components.MediaCountPills
import io.onlyhavenviewer.app.ui.components.ProfileAvatar
import io.onlyhavenviewer.app.ui.components.ServiceBadgePill
import io.onlyhavenviewer.app.ui.components.StatusPill
import io.onlyhavenviewer.app.ui.components.formatCountCompact
import io.onlyhavenviewer.app.ui.components.formatEpochDate
import io.onlyhavenviewer.app.ui.theme.Creme
import io.onlyhavenviewer.app.ui.theme.OnlyHavenRadius
import io.onlyhavenviewer.app.ui.theme.OnlyHavenTokens
import io.onlyhavenviewer.app.ui.theme.OutlineSoft
import io.onlyhavenviewer.app.ui.theme.PureBlack
import io.onlyhavenviewer.app.ui.theme.Scarlet
import io.onlyhavenviewer.app.ui.theme.Surface0
import io.onlyhavenviewer.app.ui.theme.Surface2
import io.onlyhavenviewer.app.ui.theme.Surface3
import io.onlyhavenviewer.app.ui.theme.TextMuted
import io.onlyhavenviewer.app.ui.theme.TextPrimary
import io.onlyhavenviewer.app.ui.theme.TextSecondary
import io.onlyhavenviewer.app.ui.viewmodel.CreatorDetailViewModel
import io.onlyhavenviewer.app.ui.viewmodel.CreatorPostFilter

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CreatorDetailScreen(
    viewModel: CreatorDetailViewModel,
    settings: UserSettings,
    onBack: () -> Unit,
    onOpenPost: (service: String, creatorId: String, postId: String) -> Unit,
    onOpenWebUrl: (String) -> Unit,
    onMessage: (String) -> Unit,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val isFavorite by viewModel.isFavorite.collectAsStateWithLifecycle()
    val favPostKeys by viewModel.favoritePostKeys.collectAsStateWithLifecycle()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Surface0),
    ) {
        when {
            uiState.isLoading && uiState.detail == null -> LoadingStateBox(label = "Cargando perfil…")
            !uiState.error.isNullOrBlank() && uiState.detail == null -> ErrorStateBox(
                message = uiState.error.orEmpty(),
                onRetry = { viewModel.loadInitial() },
            )
            else -> {
                val detail = uiState.detail ?: return@Box
                val creator = detail.summary
                val headerUrl = resolveMediaUrl(
                    creator.headerPath,
                    settings.normalizedBaseUrl,
                    settings.imgUrl,
                    settings.cdnUrl,
                )
                val avatarUrl = resolveMediaUrl(
                    creator.avatarPath,
                    settings.normalizedBaseUrl,
                    settings.imgUrl,
                    settings.cdnUrl,
                )
                val visiblePosts = uiState.visiblePosts

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 36.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item(key = "hero") {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(210.dp)
                                    .background(Surface2),
                            ) {
                                AsyncImage(
                                    model = headerUrl,
                                    contentDescription = creator.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            Brush.verticalGradient(
                                                listOf(Color(0x66000000), Color.Transparent, Surface0)
                                            )
                                        ),
                                )
                                // Acciones superiores
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .statusBarsPadding()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Surface(shape = CircleShape, color = Color(0x99141417)) {
                                        IconButton(onClick = onBack) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                                contentDescription = "Volver",
                                                tint = TextPrimary,
                                            )
                                        }
                                    }
                                    Surface(shape = CircleShape, color = Color(0x99141417)) {
                                        IconButton(
                                            onClick = {
                                                onOpenWebUrl("${settings.normalizedBaseUrl}/creators/${creator.service}/${creator.id}")
                                            },
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Language,
                                                contentDescription = "Abrir en WebView",
                                                tint = Creme,
                                            )
                                        }
                                    }
                                }
                                ProfileAvatar(
                                    url = avatarUrl,
                                    name = creator.name,
                                    size = 86.dp,
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .padding(start = 16.dp, bottom = 6.dp),
                                )
                            }

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = creator.name,
                                            style = MaterialTheme.typography.headlineSmall,
                                            color = TextPrimary,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (!creator.handle.isNullOrBlank()) {
                                            Text(
                                                text = "@${creator.handle}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = TextSecondary,
                                            )
                                        }
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Button(
                                        onClick = { viewModel.toggleCreatorFavorite(onMessage) },
                                        shape = OnlyHavenRadius.Pill,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = if (isFavorite) Scarlet else Surface2,
                                            contentColor = if (isFavorite) PureBlack else TextPrimary,
                                        ),
                                        border = if (isFavorite) null else BorderStroke(OnlyHavenTokens.HairlineBorder, OutlineSoft),
                                    ) {
                                        Icon(
                                            imageVector = if (isFavorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(if (isFavorite) "Siguiendo" else "Seguir")
                                    }
                                }

                                Spacer(Modifier.height(10.dp))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    ServiceBadgePill(service = creator.service)
                                    creator.postCount?.let {
                                        StatusPill(text = "${formatCountCompact(it)} posts", containerColor = Surface2, contentColor = TextPrimary)
                                    }
                                    creator.imageCount?.let {
                                        StatusPill(text = "${formatCountCompact(it)} img", containerColor = Surface2, contentColor = Creme)
                                    }
                                    creator.videoCount?.let {
                                        StatusPill(text = "${formatCountCompact(it)} vid", containerColor = Surface2, contentColor = Scarlet)
                                    }
                                    if (creator.bookmarkedCount > 0L) {
                                        StatusPill(text = "${formatCountCompact(creator.bookmarkedCount)} favs", containerColor = Surface2, contentColor = TextSecondary)
                                    }
                                }

                                if (detail.tags.isNotEmpty()) {
                                    Spacer(Modifier.height(10.dp))
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        detail.tags.take(12).forEach { tag ->
                                            StatusPill(text = "#$tag", containerColor = Surface3, contentColor = Creme)
                                        }
                                    }
                                }

                                Spacer(Modifier.height(12.dp))
                                OutlinedTextField(
                                    value = uiState.localQuery,
                                    onValueChange = { viewModel.setLocalQuery(it) },
                                    placeholder = { Text("Filtrar publicaciones cargadas…", color = TextMuted) },
                                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = Creme) },
                                    trailingIcon = {
                                        if (uiState.localQuery.isNotEmpty()) {
                                            IconButton(onClick = { viewModel.setLocalQuery("") }) {
                                                Icon(Icons.Rounded.Clear, contentDescription = "Limpiar", tint = TextSecondary)
                                            }
                                        }
                                    },
                                    singleLine = true,
                                    shape = OnlyHavenRadius.Pill,
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedContainerColor = Surface2,
                                        unfocusedContainerColor = Surface2,
                                        focusedBorderColor = Scarlet,
                                        unfocusedBorderColor = OutlineSoft,
                                        focusedTextColor = TextPrimary,
                                        unfocusedTextColor = TextPrimary,
                                    ),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }

                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 2.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                items(CreatorPostFilter.entries) { f ->
                                    val selected = uiState.mediaFilter == f
                                    FilterChip(
                                        selected = selected,
                                        onClick = { viewModel.setMediaFilter(f) },
                                        label = { Text(f.label) },
                                        shape = OnlyHavenRadius.Pill,
                                        colors = FilterChipDefaults.filterChipColors(
                                            containerColor = Surface2,
                                            labelColor = TextSecondary,
                                            selectedContainerColor = Scarlet,
                                            selectedLabelColor = PureBlack,
                                        ),
                                        border = FilterChipDefaults.filterChipBorder(
                                            enabled = true,
                                            selected = selected,
                                            borderColor = OutlineSoft,
                                            selectedBorderColor = Scarlet,
                                        ),
                                    )
                                }
                            }
                        }
                    }

                    if (visiblePosts.isEmpty()) {
                        item(key = "empty_posts") {
                            Box(modifier = Modifier.height(260.dp)) {
                                EmptyStateBox(
                                    icon = Icons.Rounded.Search,
                                    title = "Sin publicaciones visibles",
                                    subtitle = if (uiState.hasMore) "Carga más publicaciones o cambia el filtro local." else "Este perfil no tiene publicaciones para ese filtro.",
                                )
                            }
                        }
                    } else {
                        items(visiblePosts, key = { it.key }) { post ->
                            CreatorPostRowCard(
                                post = post,
                                settings = settings,
                                isFavorite = favPostKeys.contains(post.key),
                                onOpen = {
                                    viewModel.rememberPost(post)
                                    onOpenPost(post.service, post.creatorId, post.postId)
                                },
                                onToggleFavorite = { viewModel.togglePostFavorite(post, onMessage) },
                                modifier = Modifier.padding(horizontal = 16.dp),
                            )
                        }
                    }

                    if (uiState.hasMore) {
                        item(key = "creator_load_more") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 12.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (uiState.isLoadingMore) {
                                    CircularProgressIndicator(color = Scarlet, strokeWidth = 2.5.dp, modifier = Modifier.size(28.dp))
                                } else {
                                    Button(
                                        onClick = { viewModel.loadMore() },
                                        shape = OnlyHavenRadius.Pill,
                                        colors = ButtonDefaults.buttonColors(containerColor = Surface2, contentColor = Creme),
                                        border = BorderStroke(OnlyHavenTokens.HairlineBorder, OutlineSoft),
                                    ) {
                                        Text("Cargar más publicaciones")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CreatorPostRowCard(
    post: PostSummary,
    settings: UserSettings,
    isFavorite: Boolean,
    onOpen: () -> Unit,
    onToggleFavorite: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val thumbUrl = resolveMediaUrl(
        post.thumbnailPath,
        settings.normalizedBaseUrl,
        settings.imgUrl,
        settings.cdnUrl,
    )
    Surface(
        onClick = onOpen,
        shape = OnlyHavenRadius.CardCompact,
        color = Surface2,
        border = BorderStroke(OnlyHavenTokens.HairlineBorder, OutlineSoft),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AsyncImage(
                model = thumbUrl,
                contentDescription = post.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(84.dp)
                    .clip(OnlyHavenRadius.MediaTile)
                    .background(Surface3),
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = post.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = formatEpochDate(post.publishedMs),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
                Spacer(Modifier.height(6.dp))
                MediaCountPills(
                    imageCount = post.imageCount,
                    videoCount = post.videoCount,
                    linkCount = post.linkCount,
                )
            }
            IconButton(onClick = onToggleFavorite) {
                Icon(
                    imageVector = if (isFavorite) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                    contentDescription = "Guardar en favoritos",
                    tint = if (isFavorite) Scarlet else Creme,
                )
            }
        }
    }
}
