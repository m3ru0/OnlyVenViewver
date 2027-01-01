package io.onlyhavenviewer.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.DynamicFeed
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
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
import io.onlyhavenviewer.app.data.model.FavoriteCreatorRecord
import io.onlyhavenviewer.app.data.model.PostSummary
import io.onlyhavenviewer.app.data.model.resolveMediaUrl
import io.onlyhavenviewer.app.data.prefs.UserSettings
import io.onlyhavenviewer.app.ui.components.BrandHeaderRow
import io.onlyhavenviewer.app.ui.components.EmptyStateBox
import io.onlyhavenviewer.app.ui.components.MediaCountPills
import io.onlyhavenviewer.app.ui.components.ProfileAvatar
import io.onlyhavenviewer.app.ui.components.ServiceBadgePill
import io.onlyhavenviewer.app.ui.components.StatusPill
import io.onlyhavenviewer.app.ui.components.formatRelativeTime
import io.onlyhavenviewer.app.ui.theme.Creme
import io.onlyhavenviewer.app.ui.theme.MediaGradientBottom
import io.onlyhavenviewer.app.ui.theme.OnlyHavenRadius
import io.onlyhavenviewer.app.ui.theme.OnlyHavenTokens
import io.onlyhavenviewer.app.ui.theme.OutlineSoft
import io.onlyhavenviewer.app.ui.theme.Scarlet
import io.onlyhavenviewer.app.ui.theme.ScarletSoft
import io.onlyhavenviewer.app.ui.theme.Surface0
import io.onlyhavenviewer.app.ui.theme.Surface2
import io.onlyhavenviewer.app.ui.theme.Surface3
import io.onlyhavenviewer.app.ui.theme.TextPrimary
import io.onlyhavenviewer.app.ui.theme.TextSecondary
import io.onlyhavenviewer.app.ui.viewmodel.FeedViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedScreen(
    viewModel: FeedViewModel,
    settings: UserSettings,
    onOpenCreator: (service: String, creatorId: String) -> Unit,
    onOpenPost: (service: String, creatorId: String, postId: String) -> Unit,
    onGoExplore: () -> Unit,
    onOpenLogin: () -> Unit,
    onOpenHistory: () -> Unit,
    onMessage: (String) -> Unit,
) {
    val snapshot by viewModel.snapshot.collectAsStateWithLifecycle()
    val favoriteCreators by viewModel.favoriteCreators.collectAsStateWithLifecycle()
    val favoritePostKeys by viewModel.favoritePostKeys.collectAsStateWithLifecycle()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Surface0)
            .statusBarsPadding(),
    ) {
        BrandHeaderRow(
            title = "OnlyHaven",
            subtitle = if (snapshot.updatedAtMs > 0L) {
                "Feed actualizado · ${formatRelativeTime(snapshot.updatedAtMs)}"
            } else {
                "Últimas publicaciones de tus favoritos"
            },
            showLogo = true,
            actions = {
                IconButton(onClick = onOpenHistory) {
                    Icon(Icons.Rounded.History, contentDescription = "Historial", tint = Creme)
                }
                IconButton(onClick = { viewModel.refresh() }) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Actualizar feed", tint = TextPrimary)
                }
            },
        )

        if (favoriteCreators.isEmpty() && snapshot.items.isEmpty()) {
            EmptyStateBox(
                icon = Icons.Rounded.DynamicFeed,
                title = "Tu feed está vacío",
                subtitle = "Guarda perfiles en favoritos o inicia sesión para sincronizarlos y ver aquí sus publicaciones más recientes.",
                primaryActionLabel = "Explorar perfiles",
                onPrimaryAction = onGoExplore,
                secondaryActionLabel = "Iniciar sesión",
                onSecondaryAction = onOpenLogin,
                modifier = Modifier.padding(bottom = OnlyHavenTokens.FloatingBarSafeBottomPadding),
            )
        } else {
            PullToRefreshBox(
                isRefreshing = uiState.isRefreshing,
                onRefresh = { viewModel.refresh() },
                modifier = Modifier.fillMaxSize(),
            ) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        top = 4.dp,
                        bottom = OnlyHavenTokens.FloatingBarSafeBottomPadding,
                    ),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    if (favoriteCreators.isNotEmpty()) {
                        item(key = "creators_strip") {
                            FavoriteCreatorsStrip(
                                creators = favoriteCreators,
                                settings = settings,
                                onOpenCreator = onOpenCreator,
                            )
                        }
                    }

                    if (!uiState.error.isNullOrBlank()) {
                        item(key = "feed_error") {
                            Surface(
                                shape = OnlyHavenRadius.CardCompact,
                                color = ScarletSoft,
                                border = BorderStroke(OnlyHavenTokens.HairlineBorder, Scarlet.copy(alpha = 0.4f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp),
                            ) {
                                Text(
                                    text = uiState.error.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextPrimary,
                                    modifier = Modifier.padding(14.dp),
                                )
                            }
                        }
                    }

                    if (snapshot.items.isEmpty() && !uiState.isRefreshing) {
                        item(key = "feed_no_posts") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(340.dp),
                            ) {
                                EmptyStateBox(
                                    icon = Icons.Rounded.Refresh,
                                    title = "Sin publicaciones cargadas",
                                    subtitle = "Desliza hacia abajo o pulsa actualizar para consultar los posts recientes de tus ${favoriteCreators.size} perfiles favoritos.",
                                    primaryActionLabel = "Actualizar ahora",
                                    onPrimaryAction = { viewModel.refresh() },
                                )
                            }
                        }
                    } else {
                        items(snapshot.items, key = { it.key }) { post ->
                            FeedPostCard(
                                post = post,
                                settings = settings,
                                isFavorite = favoritePostKeys.contains(post.key),
                                onOpenPost = {
                                    viewModel.openPostRemember(post)
                                    onOpenPost(post.service, post.creatorId, post.postId)
                                },
                                onOpenCreator = { onOpenCreator(post.service, post.creatorId) },
                                onToggleFavorite = { viewModel.togglePostFavorite(post, onMessage) },
                                modifier = Modifier.padding(horizontal = 16.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FavoriteCreatorsStrip(
    creators: List<FavoriteCreatorRecord>,
    settings: UserSettings,
    onOpenCreator: (String, String) -> Unit,
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(creators, key = { it.key }) { creator ->
            val avatarUrl = resolveMediaUrl(
                creator.avatarPath,
                settings.normalizedBaseUrl,
                settings.imgUrl,
                settings.cdnUrl,
            )
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .width(68.dp)
                    .clip(OnlyHavenRadius.Badge)
                    .clickable { onOpenCreator(creator.service, creator.creatorId) }
                    .padding(vertical = 2.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = Surface2,
                    border = BorderStroke(1.5.dp, Scarlet.copy(alpha = 0.7f)),
                    modifier = Modifier.size(58.dp),
                ) {
                    ProfileAvatar(
                        url = avatarUrl,
                        name = creator.name,
                        size = 54.dp,
                        modifier = Modifier.padding(2.dp),
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = creator.name,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
fun FeedPostCard(
    post: PostSummary,
    settings: UserSettings,
    isFavorite: Boolean,
    onOpenPost: () -> Unit,
    onOpenCreator: () -> Unit,
    onToggleFavorite: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val thumbUrl = resolveMediaUrl(
        post.thumbnailPath,
        settings.normalizedBaseUrl,
        settings.imgUrl,
        settings.cdnUrl,
    )
    val avatarUrl = resolveMediaUrl(
        "/creator/${post.service}/${post.creatorId}/avatar.webp",
        settings.normalizedBaseUrl,
        settings.imgUrl,
        settings.cdnUrl,
    )

    Surface(
        onClick = onOpenPost,
        modifier = modifier.fillMaxWidth(),
        shape = OnlyHavenRadius.Card,
        color = Surface2,
        border = BorderStroke(OnlyHavenTokens.HairlineBorder, OutlineSoft),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Cabecera del perfil
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 6.dp, top = 10.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(OnlyHavenRadius.Pill)
                        .clickable(onClick = onOpenCreator)
                        .padding(end = 8.dp, top = 2.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ProfileAvatar(
                        url = avatarUrl,
                        name = post.creatorName ?: post.creatorId,
                        size = 36.dp,
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = post.creatorName?.takeIf { it.isNotBlank() } ?: post.creatorId,
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = formatRelativeTime(post.publishedMs),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            maxLines = 1,
                        )
                    }
                }
                ServiceBadgePill(service = post.service)
                IconButton(onClick = onToggleFavorite) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                        contentDescription = "Guardar en favoritos",
                        tint = if (isFavorite) Scarlet else Creme,
                    )
                }
            }

            // Vista previa multimedia
            if (thumbUrl.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp)
                        .aspectRatio(4f / 3f)
                        .clip(OnlyHavenRadius.MediaTile)
                        .background(Surface3),
                ) {
                    AsyncImage(
                        model = thumbUrl,
                        contentDescription = post.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(64.dp)
                            .align(Alignment.BottomCenter)
                            .background(
                                Brush.verticalGradient(listOf(Color.Transparent, MediaGradientBottom))
                            ),
                    )
                    MediaCountPills(
                        imageCount = post.imageCount,
                        videoCount = post.videoCount,
                        linkCount = post.linkCount,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(10.dp),
                    )
                }
            } else {
                MediaCountPills(
                    imageCount = post.imageCount,
                    videoCount = post.videoCount,
                    linkCount = post.linkCount,
                    modifier = Modifier.padding(horizontal = 14.dp),
                )
            }

            // Título y descripción
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                Text(
                    text = post.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (post.captionText.isNotBlank() && post.captionText != post.title) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = post.captionText,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (post.imageCount == 0 && post.videoCount == 0 && post.linkCount > 0) {
                    Spacer(Modifier.height(6.dp))
                    StatusPill(text = "Publicación con enlaces externos", containerColor = Surface3, contentColor = Creme)
                }
            }
        }
    }
}
