package io.onlyhavenviewer.app.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.ViewCarousel
import androidx.compose.material.icons.rounded.ViewStream
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import io.onlyhavenviewer.app.data.model.ExternalLinkItem
import io.onlyhavenviewer.app.data.model.MediaImageItem
import io.onlyhavenviewer.app.data.model.ResolvedExternalMedia
import io.onlyhavenviewer.app.data.model.resolveMediaUrl
import io.onlyhavenviewer.app.data.prefs.ReaderMode
import io.onlyhavenviewer.app.data.prefs.UserSettings
import io.onlyhavenviewer.app.ui.components.ErrorStateBox
import io.onlyhavenviewer.app.ui.components.InlineVideoCard
import io.onlyhavenviewer.app.ui.components.LoadingStateBox
import io.onlyhavenviewer.app.ui.components.MediaCountPills
import io.onlyhavenviewer.app.ui.components.ProfileAvatar
import io.onlyhavenviewer.app.ui.components.ServiceBadgePill
import io.onlyhavenviewer.app.ui.components.StatusPill
import io.onlyhavenviewer.app.ui.components.VideoPlaybackPayload
import io.onlyhavenviewer.app.ui.components.ZoomableImageViewer
import io.onlyhavenviewer.app.ui.components.formatEpochDate
import io.onlyhavenviewer.app.ui.theme.Creme
import io.onlyhavenviewer.app.ui.theme.OnlyHavenRadius
import io.onlyhavenviewer.app.ui.theme.OnlyHavenTokens
import io.onlyhavenviewer.app.ui.theme.OutlineSoft
import io.onlyhavenviewer.app.ui.theme.PureBlack
import io.onlyhavenviewer.app.ui.theme.Scarlet
import io.onlyhavenviewer.app.ui.theme.ScarletSoft
import io.onlyhavenviewer.app.ui.theme.Surface0
import io.onlyhavenviewer.app.ui.theme.Surface1
import io.onlyhavenviewer.app.ui.theme.Surface2
import io.onlyhavenviewer.app.ui.theme.Surface3
import io.onlyhavenviewer.app.ui.theme.TextPrimary
import io.onlyhavenviewer.app.ui.theme.TextSecondary
import io.onlyhavenviewer.app.ui.viewmodel.PostDetailViewModel
import okhttp3.OkHttpClient

@Composable
fun PostDetailScreen(
    viewModel: PostDetailViewModel,
    settings: UserSettings,
    mediaOkHttpClient: OkHttpClient,
    defaultMediaHeaders: Map<String, String>,
    onBack: () -> Unit,
    onOpenCreator: (service: String, creatorId: String) -> Unit,
    onOpenVideoFullscreen: (VideoPlaybackPayload) -> Unit,
    onOpenWebUrl: (String) -> Unit,
    onMessage: (String) -> Unit,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val isFavorite by viewModel.isFavorite.collectAsStateWithLifecycle()

    var localReaderMode by remember(settings.readerMode) { mutableStateOf(settings.readerMode) }
    var zoomIndex by remember { mutableStateOf<Int?>(null) }

    BackHandler(enabled = zoomIndex != null) {
        zoomIndex = null
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Surface0),
    ) {
        when {
            uiState.isLoading && uiState.detail == null -> LoadingStateBox(label = "Cargando publicación…")
            !uiState.error.isNullOrBlank() && uiState.detail == null -> ErrorStateBox(
                message = uiState.error.orEmpty(),
                onRetry = { viewModel.load() },
            )
            else -> {
                val detail = uiState.detail ?: return@Box
                val summary = detail.summary
                val creatorAvatarUrl = resolveMediaUrl(
                    "/creator/${summary.service}/${summary.creatorId}/avatar.webp",
                    settings.normalizedBaseUrl,
                    settings.imgUrl,
                    settings.cdnUrl,
                )

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding(),
                ) {
                    // Barra superior limpia
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Surface1)
                            .padding(horizontal = 6.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver", tint = TextPrimary)
                        }
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(OnlyHavenRadius.Pill)
                                .clickable { onOpenCreator(summary.service, summary.creatorId) }
                                .padding(vertical = 4.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ProfileAvatar(
                                url = creatorAvatarUrl,
                                name = summary.creatorName ?: summary.creatorId,
                                size = 34.dp,
                            )
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = summary.creatorName?.takeIf { it.isNotBlank() } ?: summary.creatorId,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = formatEpochDate(summary.publishedMs),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary,
                                    maxLines = 1,
                                )
                            }
                        }
                        if (detail.images.size > 1) {
                            IconButton(
                                onClick = {
                                    localReaderMode = if (localReaderMode == ReaderMode.VERTICAL) {
                                        ReaderMode.HORIZONTAL
                                    } else {
                                        ReaderMode.VERTICAL
                                    }
                                },
                            ) {
                                Icon(
                                    imageVector = if (localReaderMode == ReaderMode.VERTICAL) {
                                        Icons.Rounded.ViewCarousel
                                    } else {
                                        Icons.Rounded.ViewStream
                                    },
                                    contentDescription = "Cambiar vista",
                                    tint = Creme,
                                )
                            }
                        }
                        IconButton(onClick = { viewModel.toggleFavorite(onMessage) }) {
                            Icon(
                                imageVector = if (isFavorite) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                contentDescription = "Guardar publicación",
                                tint = if (isFavorite) Scarlet else Creme,
                            )
                        }
                        if (detail.images.isNotEmpty() || detail.videos.isNotEmpty()) {
                            IconButton(onClick = { viewModel.enqueueAll(onMessage) }) {
                                Icon(Icons.Rounded.Download, contentDescription = "Descargar todo", tint = TextPrimary)
                            }
                        }
                    }

                    if (localReaderMode == ReaderMode.HORIZONTAL && detail.images.isNotEmpty()) {
                        HorizontalPostReader(
                            images = detail.images,
                            summaryTitle = summary.title,
                            captionText = summary.captionText,
                            service = summary.service,
                            videos = detail.videos,
                            externalLinks = detail.externalLinks,
                            resolvingUrls = uiState.resolvingUrls,
                            resolvedLinks = uiState.resolvedLinks,
                            settings = settings,
                            mediaOkHttpClient = mediaOkHttpClient,
                            defaultMediaHeaders = defaultMediaHeaders,
                            onZoomImage = { idx -> zoomIndex = idx },
                            onDownloadImage = { idx, img ->
                                viewModel.enqueueDownload(
                                    url = img.url,
                                    fileName = img.name ?: "imagen_${idx + 1}.jpg",
                                    isVideo = false,
                                    onMessage = onMessage,
                                )
                            },
                            onDownloadVideo = { idx, vid ->
                                viewModel.enqueueDownload(
                                    url = vid.url,
                                    fileName = vid.name.ifBlank { "video_${idx + 1}.${vid.extension}" },
                                    isVideo = true,
                                    onMessage = onMessage,
                                )
                            },
                            onOpenFullscreen = { url, name ->
                                onOpenVideoFullscreen(
                                    VideoPlaybackPayload(
                                        url = url,
                                        title = summary.title,
                                        fileName = name,
                                        creatorName = summary.creatorName,
                                        creatorId = summary.creatorId,
                                        headers = defaultMediaHeaders,
                                    )
                                )
                            },
                            onResolveLink = { link ->
                                viewModel.resolveLink(link.url) { res ->
                                    if (res.isPlayableVideo && !res.playUrl.isNullOrBlank()) {
                                        onOpenVideoFullscreen(
                                            VideoPlaybackPayload(
                                                url = res.playUrl,
                                                title = res.fileName ?: link.label,
                                                fileName = res.fileName ?: "${link.label}.mp4",
                                                creatorName = summary.creatorName,
                                                creatorId = summary.creatorId,
                                                headers = res.headers,
                                            )
                                        )
                                    } else if (res.requiresBrowser) {
                                        onMessage(res.note ?: "Ábrelo en el WebView integrado")
                                    } else {
                                        onMessage("Enlace listo para descargar")
                                    }
                                }
                            },
                            onDownloadLink = { link, resolved ->
                                viewModel.enqueueDownload(
                                    url = resolved?.downloadUrl ?: link.url,
                                    fileName = resolved?.fileName ?: link.label,
                                    isVideo = true,
                                    resolveExternal = resolved == null,
                                    onMessage = onMessage,
                                )
                            },
                            onOpenWebUrl = onOpenWebUrl,
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = 36.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            item(key = "post_header") {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                ) {
                                    Text(
                                        text = summary.title,
                                        style = MaterialTheme.typography.titleLarge,
                                        color = TextPrimary,
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        ServiceBadgePill(service = summary.service)
                                        MediaCountPills(
                                            imageCount = detail.images.size,
                                            videoCount = detail.videos.size,
                                            linkCount = detail.externalLinks.size,
                                        )
                                    }
                                    if (summary.captionText.isNotBlank() && summary.captionText != summary.title) {
                                        Spacer(Modifier.height(10.dp))
                                        Surface(
                                            shape = OnlyHavenRadius.CardCompact,
                                            color = Surface2,
                                            border = BorderStroke(OnlyHavenTokens.HairlineBorder, OutlineSoft),
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Text(
                                                text = summary.captionText,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = TextSecondary,
                                                modifier = Modifier.padding(14.dp),
                                            )
                                        }
                                    }
                                }
                            }

                            if (detail.videos.isNotEmpty()) {
                                itemsIndexed(detail.videos, key = { idx, v -> "vid_${idx}_${v.url}" }) { idx, video ->
                                    InlineVideoCard(
                                        video = video,
                                        okHttpClient = mediaOkHttpClient,
                                        defaultHeaders = defaultMediaHeaders,
                                        autoPlay = settings.autoPlayVideos && idx == 0,
                                        onOpenFullscreen = {
                                            onOpenVideoFullscreen(
                                                VideoPlaybackPayload(
                                                    url = video.url,
                                                    title = summary.title,
                                                    fileName = video.name.ifBlank { "video_${idx + 1}.${video.extension}" },
                                                    creatorName = summary.creatorName,
                                                    creatorId = summary.creatorId,
                                                    headers = defaultMediaHeaders,
                                                )
                                            )
                                        },
                                        onDownload = {
                                            viewModel.enqueueDownload(
                                                url = video.url,
                                                fileName = video.name.ifBlank { "video_${idx + 1}.${video.extension}" },
                                                isVideo = true,
                                                onMessage = onMessage,
                                            )
                                        },
                                        modifier = Modifier.padding(horizontal = 16.dp),
                                    )
                                }
                            }

                            if (detail.images.isNotEmpty()) {
                                itemsIndexed(detail.images, key = { idx, img -> "img_${idx}_${img.url}" }) { idx, image ->
                                    PostImageCard(
                                        image = image,
                                        index = idx,
                                        total = detail.images.size,
                                        onClick = { zoomIndex = idx },
                                        onDownload = {
                                            viewModel.enqueueDownload(
                                                url = image.url,
                                                fileName = image.name ?: "imagen_${idx + 1}.jpg",
                                                isVideo = false,
                                                onMessage = onMessage,
                                            )
                                        },
                                        modifier = Modifier.padding(horizontal = 12.dp),
                                    )
                                }
                            }

                            if (detail.externalLinks.isNotEmpty()) {
                                item(key = "links_header") {
                                    Text(
                                        text = "Enlaces externos (${detail.externalLinks.size})",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = Creme,
                                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
                                    )
                                }
                                itemsIndexed(detail.externalLinks, key = { idx, l -> "lnk_${idx}_${l.url}" }) { _, link ->
                                    val resolved = uiState.resolvedLinks[link.url]
                                    ExternalLinkCard(
                                        link = link,
                                        isResolving = link.url in uiState.resolvingUrls,
                                        resolved = resolved,
                                        onResolveAndPlay = {
                                            viewModel.resolveLink(link.url) { res ->
                                                if (res.isPlayableVideo && !res.playUrl.isNullOrBlank()) {
                                                    onOpenVideoFullscreen(
                                                        VideoPlaybackPayload(
                                                            url = res.playUrl,
                                                            title = res.fileName ?: link.label,
                                                            fileName = res.fileName ?: "${link.label}.mp4",
                                                            creatorName = summary.creatorName,
                                                            creatorId = summary.creatorId,
                                                            headers = res.headers,
                                                        )
                                                    )
                                                } else if (res.requiresBrowser) {
                                                    onMessage(res.note ?: "Ábrelo en el WebView")
                                                } else {
                                                    onMessage("Enlace listo para descargar")
                                                }
                                            }
                                        },
                                        onDownload = {
                                            viewModel.enqueueDownload(
                                                url = resolved?.downloadUrl ?: link.url,
                                                fileName = resolved?.fileName ?: link.label,
                                                isVideo = true,
                                                resolveExternal = resolved == null,
                                                onMessage = onMessage,
                                            )
                                        },
                                        onOpenWebView = { onOpenWebUrl(link.url) },
                                        modifier = Modifier.padding(horizontal = 16.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        val currentDetail = uiState.detail
        if (zoomIndex != null && currentDetail != null && currentDetail.images.isNotEmpty()) {
            ZoomableImageViewer(
                images = currentDetail.images,
                initialIndex = zoomIndex ?: 0,
                onDismiss = { zoomIndex = null },
                onDownloadImage = { img ->
                    val idx = currentDetail.images.indexOf(img).coerceAtLeast(0)
                    viewModel.enqueueDownload(
                        url = img.url,
                        fileName = img.name ?: "imagen_${idx + 1}.jpg",
                        isVideo = false,
                        onMessage = onMessage,
                    )
                },
            )
        }
    }
}

@Composable
private fun PostImageCard(
    image: MediaImageItem,
    index: Int,
    total: Int,
    onClick: () -> Unit,
    onDownload: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(OnlyHavenRadius.CardCompact)
            .background(Surface2)
            .clickable(onClick = onClick),
    ) {
        AsyncImage(
            model = image.url,
            contentDescription = image.name ?: "Imagen ${index + 1}",
            contentScale = ContentScale.FillWidth,
            modifier = Modifier.fillMaxWidth(),
        )
        if (image.isGif) {
            StatusPill(
                text = "GIF",
                containerColor = Scarlet,
                contentColor = PureBlack,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp),
            )
        }
        Surface(
            shape = CircleShape,
            color = Color(0xAA121215),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(8.dp)
                .size(34.dp),
        ) {
            IconButton(onClick = onDownload, modifier = Modifier.size(34.dp)) {
                Icon(
                    imageVector = Icons.Rounded.Download,
                    contentDescription = "Descargar imagen",
                    tint = Creme,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        if (total > 1) {
            StatusPill(
                text = "${index + 1} / $total",
                containerColor = Color(0xAA121215),
                contentColor = TextPrimary,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(10.dp),
            )
        }
    }
}

@Composable
private fun HorizontalPostReader(
    images: List<MediaImageItem>,
    summaryTitle: String,
    captionText: String,
    service: String,
    videos: List<io.onlyhavenviewer.app.data.model.MediaVideoItem>,
    externalLinks: List<ExternalLinkItem>,
    resolvingUrls: Set<String>,
    resolvedLinks: Map<String, ResolvedExternalMedia>,
    settings: UserSettings,
    mediaOkHttpClient: OkHttpClient,
    defaultMediaHeaders: Map<String, String>,
    onZoomImage: (Int) -> Unit,
    onDownloadImage: (Int, MediaImageItem) -> Unit,
    onDownloadVideo: (Int, io.onlyhavenviewer.app.data.model.MediaVideoItem) -> Unit,
    onOpenFullscreen: (String, String) -> Unit,
    onResolveLink: (ExternalLinkItem) -> Unit,
    onDownloadLink: (ExternalLinkItem, ResolvedExternalMedia?) -> Unit,
    onOpenWebUrl: (String) -> Unit,
) {
    val pagerState = rememberPagerState(pageCount = { images.size })
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            Text(summaryTitle, style = MaterialTheme.typography.titleLarge, color = TextPrimary)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                ServiceBadgePill(service = service)
                StatusPill(
                    text = "Página ${pagerState.currentPage + 1} / ${images.size}",
                    containerColor = Surface2,
                    contentColor = Creme,
                )
            }
        }

        HorizontalPager(
            state = pagerState,
            contentPadding = PaddingValues(horizontal = 16.dp),
            pageSpacing = 12.dp,
            modifier = Modifier
                .fillMaxWidth()
                .height(460.dp),
        ) { page ->
            val img = images[page]
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(OnlyHavenRadius.Card)
                    .background(Surface2)
                    .clickable { onZoomImage(page) },
            ) {
                AsyncImage(
                    model = img.url,
                    contentDescription = img.name,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
                Surface(
                    shape = CircleShape,
                    color = Color(0xAA121215),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp)
                        .size(36.dp),
                ) {
                    IconButton(onClick = { onDownloadImage(page, img) }) {
                        Icon(Icons.Rounded.Download, contentDescription = "Descargar", tint = Creme, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

        if (captionText.isNotBlank() && captionText != summaryTitle) {
            Text(
                text = captionText,
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }

        videos.forEachIndexed { idx, video ->
            InlineVideoCard(
                video = video,
                okHttpClient = mediaOkHttpClient,
                defaultHeaders = defaultMediaHeaders,
                autoPlay = settings.autoPlayVideos && idx == 0,
                onOpenFullscreen = { onOpenFullscreen(video.url, video.name) },
                onDownload = { onDownloadVideo(idx, video) },
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }

        if (externalLinks.isNotEmpty()) {
            Text(
                text = "Enlaces externos (${externalLinks.size})",
                style = MaterialTheme.typography.titleMedium,
                color = Creme,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            externalLinks.forEach { link ->
                ExternalLinkCard(
                    link = link,
                    isResolving = link.url in resolvingUrls,
                    resolved = resolvedLinks[link.url],
                    onResolveAndPlay = { onResolveLink(link) },
                    onDownload = { onDownloadLink(link, resolvedLinks[link.url]) },
                    onOpenWebView = { onOpenWebUrl(link.url) },
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
        }
    }
}

@Composable
private fun ExternalLinkCard(
    link: ExternalLinkItem,
    isResolving: Boolean,
    resolved: ResolvedExternalMedia?,
    onResolveAndPlay: () -> Unit,
    onDownload: () -> Unit,
    onOpenWebView: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = OnlyHavenRadius.CardCompact,
        color = Surface2,
        border = BorderStroke(OnlyHavenTokens.HairlineBorder, OutlineSoft),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatusPill(text = link.hostType.label, containerColor = ScarletSoft, contentColor = Scarlet, icon = Icons.Rounded.Link)
                Text(
                    text = link.label,
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
            if (!resolved?.note.isNullOrBlank()) {
                Text(
                    text = resolved?.note.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onResolveAndPlay,
                    enabled = !isResolving,
                    shape = OnlyHavenRadius.Pill,
                    colors = ButtonDefaults.buttonColors(containerColor = Scarlet, contentColor = PureBlack),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    modifier = Modifier.height(36.dp),
                ) {
                    if (isResolving) {
                        CircularProgressIndicator(color = PureBlack, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                    } else {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Resolver", style = MaterialTheme.typography.labelMedium)
                    }
                }
                Surface(
                    onClick = onDownload,
                    shape = OnlyHavenRadius.Pill,
                    color = Surface3,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, tint = Creme, modifier = Modifier.size(15.dp))
                        Text("Descargar", style = MaterialTheme.typography.labelMedium, color = Creme)
                    }
                }
                Surface(
                    onClick = onOpenWebView,
                    shape = OnlyHavenRadius.Pill,
                    color = Surface3,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(Icons.Rounded.OpenInBrowser, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(15.dp))
                        Text("Web", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                    }
                }
            }
        }
    }
}
