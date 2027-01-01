package io.onlyhavenviewer.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BookmarkRemove
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import io.onlyhavenviewer.app.data.model.FavoritePostFolder
import io.onlyhavenviewer.app.data.model.FavoritePostRecord
import io.onlyhavenviewer.app.data.model.resolveMediaUrl
import io.onlyhavenviewer.app.data.prefs.UserSettings
import io.onlyhavenviewer.app.ui.components.BrandHeaderRow
import io.onlyhavenviewer.app.ui.components.EmptyStateBox
import io.onlyhavenviewer.app.ui.components.MediaCountPills
import io.onlyhavenviewer.app.ui.components.PillSegmentSelector
import io.onlyhavenviewer.app.ui.components.ProfileAvatar
import io.onlyhavenviewer.app.ui.components.ServiceBadgePill
import io.onlyhavenviewer.app.ui.components.StatusPill
import io.onlyhavenviewer.app.ui.components.formatEpochDate
import io.onlyhavenviewer.app.ui.theme.Creme
import io.onlyhavenviewer.app.ui.theme.MediaGradientBottom
import io.onlyhavenviewer.app.ui.theme.OnlyHavenRadius
import io.onlyhavenviewer.app.ui.theme.OnlyHavenTokens
import io.onlyhavenviewer.app.ui.theme.OutlineSoft
import io.onlyhavenviewer.app.ui.theme.PureBlack
import io.onlyhavenviewer.app.ui.theme.Scarlet
import io.onlyhavenviewer.app.ui.theme.Surface0
import io.onlyhavenviewer.app.ui.theme.Surface2
import io.onlyhavenviewer.app.ui.theme.Surface3
import io.onlyhavenviewer.app.ui.theme.TextPrimary
import io.onlyhavenviewer.app.ui.theme.TextSecondary
import io.onlyhavenviewer.app.ui.viewmodel.FavoritesViewModel

@Composable
fun FavoritesScreen(
    viewModel: FavoritesViewModel,
    settings: UserSettings,
    onOpenCreator: (service: String, creatorId: String) -> Unit,
    onOpenPost: (service: String, creatorId: String, postId: String) -> Unit,
    onGoExplore: () -> Unit,
    onMessage: (String) -> Unit,
) {
    val creators by viewModel.creators.collectAsStateWithLifecycle()
    val folders by viewModel.folders.collectAsStateWithLifecycle()
    val isSyncing by viewModel.isSyncing.collectAsStateWithLifecycle()

    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Carpetas, 1 = Perfiles
    var openFolderKey by remember { mutableStateOf<String?>(null) }

    val activeFolder = remember(openFolderKey, folders) {
        openFolderKey?.let { key -> folders.firstOrNull { it.creatorKey == key } }
    }

    BackHandler(enabled = activeFolder != null) {
        openFolderKey = null
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Surface0)
            .statusBarsPadding(),
    ) {
        if (activeFolder != null) {
            FolderDetailHeader(
                folder = activeFolder,
                settings = settings,
                onBack = { openFolderKey = null },
                onOpenProfile = { onOpenCreator(activeFolder.service, activeFolder.creatorId) },
            )
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 8.dp,
                    bottom = OnlyHavenTokens.FloatingBarSafeBottomPadding,
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(activeFolder.posts, key = { it.key }) { post ->
                    FavoritePostRowCard(
                        record = post,
                        settings = settings,
                        onOpen = {
                            viewModel.rememberPost(post)
                            onOpenPost(post.service, post.creatorId, post.postId)
                        },
                        onRemove = { viewModel.removePost(post, onMessage) },
                    )
                }
            }
        } else {
            BrandHeaderRow(
                title = "Favoritos",
                subtitle = "${folders.size} carpetas · ${creators.size} perfiles",
                actions = {
                    if (isSyncing) {
                        CircularProgressIndicator(
                            color = Scarlet,
                            strokeWidth = 2.dp,
                            modifier = Modifier
                                .padding(horizontal = 12.dp)
                                .size(22.dp),
                        )
                    } else {
                        IconButton(onClick = { viewModel.syncAccount(onMessage) }) {
                            Icon(Icons.Rounded.Sync, contentDescription = "Sincronizar cuenta", tint = Creme)
                        }
                    }
                },
            )

            PillSegmentSelector(
                options = listOf("Carpetas (${folders.size})", "Perfiles (${creators.size})"),
                selectedIndex = selectedTab,
                onSelect = { selectedTab = it },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            )

            Spacer(Modifier.height(6.dp))

            if (selectedTab == 0) {
                if (folders.isEmpty()) {
                    EmptyStateBox(
                        icon = Icons.Rounded.Folder,
                        title = "Sin carpetas guardadas",
                        subtitle = "Al guardar publicaciones en favoritos se organizarán aquí en carpetas separadas por cada perfil.",
                        primaryActionLabel = "Explorar perfiles",
                        onPrimaryAction = onGoExplore,
                        modifier = Modifier.padding(bottom = OnlyHavenTokens.FloatingBarSafeBottomPadding),
                    )
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 6.dp,
                            bottom = OnlyHavenTokens.FloatingBarSafeBottomPadding,
                        ),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(folders, key = { it.creatorKey }) { folder ->
                            FavoriteFolderCard(
                                folder = folder,
                                settings = settings,
                                onClick = { openFolderKey = folder.creatorKey },
                            )
                        }
                    }
                }
            } else {
                if (creators.isEmpty()) {
                    EmptyStateBox(
                        icon = Icons.Rounded.People,
                        title = "Sin perfiles favoritos",
                        subtitle = "Marca creadores con la estrella en Explorar para construir tu cuadrícula y alimentar tu Feed.",
                        primaryActionLabel = "Buscar perfiles",
                        onPrimaryAction = onGoExplore,
                        modifier = Modifier.padding(bottom = OnlyHavenTokens.FloatingBarSafeBottomPadding),
                    )
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 6.dp,
                            bottom = OnlyHavenTokens.FloatingBarSafeBottomPadding,
                        ),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(creators, key = { it.key }) { creator ->
                            FavoriteCreatorGridCard(
                                creator = creator,
                                settings = settings,
                                onOpen = { onOpenCreator(creator.service, creator.creatorId) },
                                onRemove = { viewModel.removeCreator(creator, onMessage) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FolderDetailHeader(
    folder: FavoritePostFolder,
    settings: UserSettings,
    onBack: () -> Unit,
    onOpenProfile: () -> Unit,
) {
    val avatarUrl = resolveMediaUrl(
        folder.avatarPath,
        settings.normalizedBaseUrl,
        settings.imgUrl,
        settings.cdnUrl,
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver", tint = TextPrimary)
        }
        ProfileAvatar(url = avatarUrl, name = folder.creatorName, size = 40.dp)
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = folder.creatorName,
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${folder.count} publicaciones · ${folder.serviceLabel}",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                maxLines = 1,
            )
        }
        Surface(
            onClick = onOpenProfile,
            shape = OnlyHavenRadius.Pill,
            color = Surface2,
            border = BorderStroke(OnlyHavenTokens.HairlineBorder, OutlineSoft),
            modifier = Modifier.padding(end = 6.dp),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(Icons.Rounded.Person, contentDescription = null, tint = Scarlet, modifier = Modifier.size(16.dp))
                Text("Perfil", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
            }
        }
    }
}

@Composable
private fun FavoriteFolderCard(
    folder: FavoritePostFolder,
    settings: UserSettings,
    onClick: () -> Unit,
) {
    val coverRaw = folder.posts.firstOrNull { it.thumbnailPath.isNotBlank() }?.thumbnailPath ?: folder.avatarPath
    val coverUrl = resolveMediaUrl(
        coverRaw,
        settings.normalizedBaseUrl,
        settings.imgUrl,
        settings.cdnUrl,
    )
    val avatarUrl = resolveMediaUrl(
        folder.avatarPath,
        settings.normalizedBaseUrl,
        settings.imgUrl,
        settings.cdnUrl,
    )

    Surface(
        onClick = onClick,
        shape = OnlyHavenRadius.Card,
        color = Surface2,
        border = BorderStroke(OnlyHavenTokens.HairlineBorder, OutlineSoft),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .background(Surface3),
            ) {
                AsyncImage(
                    model = coverUrl,
                    contentDescription = folder.creatorName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(64.dp)
                        .align(Alignment.BottomCenter)
                        .background(Brush.verticalGradient(listOf(Color.Transparent, MediaGradientBottom))),
                )
                StatusPill(
                    text = "${folder.count} ${if (folder.count == 1) "post" else "posts"}",
                    containerColor = Scarlet,
                    contentColor = PureBlack,
                    icon = Icons.Rounded.Folder,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp),
                )
                ProfileAvatar(
                    url = avatarUrl,
                    name = folder.creatorName,
                    size = 34.dp,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(8.dp),
                )
            }
            Column(modifier = Modifier.padding(10.dp)) {
                Text(
                    text = folder.creatorName,
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                ServiceBadgePill(service = folder.service)
            }
        }
    }
}

@Composable
private fun FavoriteCreatorGridCard(
    creator: FavoriteCreatorRecord,
    settings: UserSettings,
    onOpen: () -> Unit,
    onRemove: () -> Unit,
) {
    val avatarUrl = resolveMediaUrl(
        creator.avatarPath,
        settings.normalizedBaseUrl,
        settings.imgUrl,
        settings.cdnUrl,
    )
    Surface(
        onClick = onOpen,
        shape = OnlyHavenRadius.Card,
        color = Surface2,
        border = BorderStroke(OnlyHavenTokens.HairlineBorder, OutlineSoft),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                Surface(
                    shape = CircleShape,
                    color = Color(0x99121215),
                    modifier = Modifier
                        .size(30.dp)
                        .align(Alignment.TopEnd),
                ) {
                    IconButton(onClick = onRemove, modifier = Modifier.size(30.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Star,
                            contentDescription = "Quitar de favoritos",
                            tint = Scarlet,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
                ProfileAvatar(
                    url = avatarUrl,
                    name = creator.name,
                    size = 76.dp,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(top = 6.dp),
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = creator.name,
                style = MaterialTheme.typography.titleSmall,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!creator.handle.isNullOrBlank()) {
                Text(
                    text = "@${creator.handle}",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(6.dp))
            ServiceBadgePill(service = creator.service)
        }
    }
}

@Composable
private fun FavoritePostRowCard(
    record: FavoritePostRecord,
    settings: UserSettings,
    onOpen: () -> Unit,
    onRemove: () -> Unit,
) {
    val thumbUrl = resolveMediaUrl(
        record.thumbnailPath,
        settings.normalizedBaseUrl,
        settings.imgUrl,
        settings.cdnUrl,
    )
    Surface(
        onClick = onOpen,
        shape = OnlyHavenRadius.CardCompact,
        color = Surface2,
        border = BorderStroke(OnlyHavenTokens.HairlineBorder, OutlineSoft),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AsyncImage(
                model = thumbUrl,
                contentDescription = record.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(72.dp)
                    .clip(OnlyHavenRadius.MediaTile)
                    .background(Surface3),
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = record.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = formatEpochDate(record.publishedMs),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
                Spacer(Modifier.height(6.dp))
                MediaCountPills(
                    imageCount = record.imageCount,
                    videoCount = record.videoCount,
                    linkCount = record.linkCount,
                )
            }
            IconButton(onClick = onRemove) {
                Icon(
                    imageVector = Icons.Rounded.BookmarkRemove,
                    contentDescription = "Quitar de carpeta",
                    tint = Creme,
                )
            }
        }
    }
}
