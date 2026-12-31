package io.onlyhavenviewer.app.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material.icons.rounded.ViewCarousel
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.SubcomposeAsyncImage
import io.onlyhavenviewer.app.data.model.ExternalLinkItem
import io.onlyhavenviewer.app.data.model.MediaImageItem
import io.onlyhavenviewer.app.data.prefs.ReaderMode
import io.onlyhavenviewer.app.data.prefs.UserSettings
import io.onlyhavenviewer.app.ui.components.EmptyStateBox
import io.onlyhavenviewer.app.ui.components.ErrorStateBox
import io.onlyhavenviewer.app.ui.components.InlineVideoCard
import io.onlyhavenviewer.app.ui.components.LoadingStateBox
import io.onlyhavenviewer.app.ui.components.ServiceBadge
import io.onlyhavenviewer.app.ui.components.formatEpochDate
import io.onlyhavenviewer.app.ui.viewmodel.PostDetailViewModel
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PostDetailScreen(
    viewModel: PostDetailViewModel,
    okHttpClient: OkHttpClient,
    settings: UserSettings,
    onBack: () -> Unit,
    onOpenVideoFullscreen: (videoId: String) -> Unit,
    onOpenWebView: (url: String) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val isFav by viewModel.isFavorite.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    var lightboxIndex by remember { mutableStateOf<Int?>(null) }

    val postWebUrl = remember(settings.normalizedBaseUrl, viewModel.service, viewModel.creatorId, viewModel.postId) {
        "${settings.normalizedBaseUrl}/creators/${viewModel.service}/${viewModel.creatorId}/post/${viewModel.postId}"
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
                        text = state.detail?.summary?.title ?: "Publicación",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                actions = {
                    IconButton(onClick = { viewModel.toggleReaderMode() }) {
                        Icon(
                            imageVector = if (settings.readerMode == ReaderMode.VERTICAL) {
                                Icons.Rounded.ViewCarousel
                            } else {
                                Icons.Rounded.ViewAgenda
                            },
                            contentDescription = "Cambiar modo de lectura",
                        )
                    }
                    IconButton(onClick = {
                        viewModel.toggleFavorite { msg ->
                            scope.launch { snackbarHostState.showSnackbar(msg) }
                        }
                    }) {
                        Icon(
                            imageVector = if (isFav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = "Guardar post",
                            tint = if (isFav) Color(0xFFFF6B9D) else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    IconButton(onClick = { onOpenWebView(postWebUrl) }) {
                        Icon(Icons.Rounded.Language, contentDescription = "Abrir en WebView")
                    }
                },
            )
        },
    ) { innerPadding ->
        when {
            state.isLoading && state.detail == null -> {
                LoadingStateBox("Cargando publicación...", modifier = Modifier.padding(innerPadding))
            }
            state.error != null && state.detail == null -> {
                ErrorStateBox(
                    message = state.error.orEmpty(),
                    onRetry = { viewModel.load() },
                    onOpenWebView = { onOpenWebView(postWebUrl) },
                    modifier = Modifier.padding(innerPadding),
                )
            }
            else -> {
                val detail = state.detail ?: return@Scaffold
                val summary = detail.summary
                val hasContent = detail.images.isNotEmpty() || detail.videos.isNotEmpty() ||
                    summary.captionText.isNotBlank() || detail.externalLinks.isNotEmpty()

                if (!hasContent) {
                    EmptyStateBox(
                        icon = Icons.Rounded.Image,
                        title = "Publicación sin adjuntos visibles",
                        subtitle = "Puedes intentar abrirla en el WebView integrado.",
                        modifier = Modifier.padding(innerPadding),
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = 36.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding),
                    ) {
                        item {
                            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                                Text(
                                    text = summary.title,
                                    style = MaterialTheme.typography.headlineSmall,
                                )
                                Spacer(Modifier.height(6.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    ServiceBadge(summary.service)
                                    if (!summary.creatorName.isNullOrBlank()) {
                                        Text(
                                            text = summary.creatorName,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    val dateText = formatEpochDate(summary.publishedMs)
                                    if (dateText.isNotEmpty()) {
                                        Text(
                                            text = dateText,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }

                        if (summary.captionText.isNotBlank()) {
                            item {
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp),
                                ) {
                                    SelectionContainer {
                                        Text(
                                            text = summary.captionText,
                                            style = MaterialTheme.typography.bodyMedium,
                                            modifier = Modifier.padding(14.dp),
                                        )
                                    }
                                }
                            }
                        }

                        if (detail.videos.isNotEmpty()) {
                            item {
                                Text(
                                    text = "Videos (${detail.videos.size})",
                                    style = MaterialTheme.typography.titleMedium,
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                )
                            }
                            itemsIndexed(detail.videos, key = { idx, v -> "$idx-${v.url}" }) { _, video ->
                                InlineVideoCard(
                                    video = video,
                                    okHttpClient = okHttpClient,
                                    autoPlay = settings.autoPlayVideos,
                                    onOpenFullscreen = {
                                        val vidId = viewModel.registerPendingVideo(video.url, video.name)
                                        onOpenVideoFullscreen(vidId)
                                    },
                                    onDownload = {
                                        viewModel.downloadMedia(video.url, video.name, isVideo = true) { msg ->
                                            scope.launch { snackbarHostState.showSnackbar(msg) }
                                        }
                                    },
                                    modifier = Modifier.padding(horizontal = 12.dp),
                                )
                            }
                        }

                        if (detail.images.isNotEmpty()) {
                            item {
                                Text(
                                    text = "Imágenes (${detail.images.size})",
                                    style = MaterialTheme.typography.titleMedium,
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                )
                            }

                            if (settings.readerMode == ReaderMode.HORIZONTAL) {
                                item {
                                    val pagerState = rememberPagerState(pageCount = { detail.images.size })
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        HorizontalPager(
                                            state = pagerState,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(500.dp)
                                                .background(Color.Black),
                                        ) { page ->
                                            val img = detail.images[page]
                                            SubcomposeAsyncImage(
                                                model = img.url,
                                                contentDescription = img.name,
                                                contentScale = ContentScale.Fit,
                                                loading = {
                                                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                                        CircularProgressIndicator()
                                                    }
                                                },
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .clickable { lightboxIndex = page },
                                            )
                                        }
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp, vertical = 6.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                text = "Página ${pagerState.currentPage + 1} de ${detail.images.size}",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                            IconButton(onClick = {
                                                val img = detail.images[pagerState.currentPage]
                                                viewModel.downloadMedia(
                                                    img.url,
                                                    img.name ?: "onlyhaven_${pagerState.currentPage + 1}.jpg",
                                                    isVideo = false,
                                                ) { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } }
                                            }) {
                                                Icon(Icons.Rounded.Download, contentDescription = "Guardar imagen")
                                            }
                                        }
                                    }
                                }
                            } else {
                                itemsIndexed(detail.images, key = { idx, item -> "$idx-${item.url}" }) { idx, img ->
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(Color.Black.copy(alpha = 0.25f))
                                            .clickable { lightboxIndex = idx }
                                    ) {
                                        SubcomposeAsyncImage(
                                            model = img.url,
                                            contentDescription = img.name,
                                            contentScale = ContentScale.FillWidth,
                                            loading = {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(260.dp),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    CircularProgressIndicator(modifier = Modifier.size(28.dp))
                                                }
                                            },
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                        Surface(
                                            color = Color.Black.copy(alpha = 0.55f),
                                            shape = RoundedCornerShape(6.dp),
                                            modifier = Modifier
                                                .align(Alignment.TopStart)
                                                .padding(8.dp),
                                        ) {
                                            Text(
                                                text = "${idx + 1}/${detail.images.size}",
                                                color = Color.White,
                                                style = MaterialTheme.typography.labelSmall,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                viewModel.downloadMedia(
                                                    img.url,
                                                    img.name ?: "onlyhaven_${idx + 1}.jpg",
                                                    isVideo = false,
                                                ) { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } }
                                            },
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(6.dp)
                                                .size(34.dp)
                                                .clip(CircleShape)
                                                .background(Color.Black.copy(alpha = 0.55f)),
                                        ) {
                                            Icon(
                                                Icons.Rounded.Download,
                                                contentDescription = "Guardar",
                                                tint = Color.White,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (detail.externalLinks.isNotEmpty()) {
                            item {
                                Text(
                                    text = "Enlaces encontrados (${detail.externalLinks.size})",
                                    style = MaterialTheme.typography.titleMedium,
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                )
                            }
                            itemsIndexed(detail.externalLinks, key = { idx, l -> "$idx-${l.url}" }) { _, link ->
                                ExternalLinkCard(
                                    link = link,
                                    onCopy = {
                                        clipboard.setText(AnnotatedString(link.url))
                                        scope.launch { snackbarHostState.showSnackbar("Enlace copiado") }
                                    },
                                    onOpen = {
                                        runCatching {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link.url)))
                                        }.onFailure {
                                            onOpenWebView(link.url)
                                        }
                                    },
                                    modifier = Modifier.padding(horizontal = 12.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    val openIdx = lightboxIndex
    val images = state.detail?.images.orEmpty()
    if (openIdx != null && images.isNotEmpty()) {
        ImageLightboxDialog(
            images = images,
            initialIndex = openIdx.coerceIn(0, images.lastIndex),
            onDismiss = { lightboxIndex = null },
            onDownload = { img, idx ->
                viewModel.downloadMedia(
                    img.url,
                    img.name ?: "onlyhaven_${idx + 1}.jpg",
                    isVideo = false,
                ) { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } }
            },
        )
    }
}

@Composable
private fun ExternalLinkCard(
    link: ExternalLinkItem,
    onCopy: () -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Rounded.Link,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = link.hostType.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = link.label,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = onCopy) {
                Icon(Icons.Rounded.ContentCopy, contentDescription = "Copiar", modifier = Modifier.size(18.dp))
            }
            IconButton(onClick = onOpen) {
                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = "Abrir", modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun ImageLightboxDialog(
    images: List<MediaImageItem>,
    initialIndex: Int,
    onDismiss: () -> Unit,
    onDownload: (MediaImageItem, Int) -> Unit,
) {
    var currentIndex by remember { mutableIntStateOf(initialIndex) }
    var scale by remember(currentIndex) { mutableFloatStateOf(1f) }
    var offsetX by remember(currentIndex) { mutableFloatStateOf(0f) }
    var offsetY by remember(currentIndex) { mutableFloatStateOf(0f) }

    val currentImage = images[currentIndex]

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .pointerInput(currentIndex) {
                    detectTapGestures(
                        onDoubleTap = {
                            if (scale > 1.1f) {
                                scale = 1f
                                offsetX = 0f
                                offsetY = 0f
                            } else {
                                scale = 2.5f
                            }
                        }
                    )
                }
                .pointerInput(currentIndex) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        val newScale = (scale * zoom).coerceIn(1f, 4f)
                        scale = newScale
                        if (newScale > 1.01f) {
                            offsetX += pan.x
                            offsetY += pan.y
                        } else {
                            offsetX = 0f
                            offsetY = 0f
                        }
                    }
                },
        ) {
            SubcomposeAsyncImage(
                model = currentImage.url,
                contentDescription = currentImage.name,
                contentScale = ContentScale.Fit,
                loading = {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = Color.White)
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(
                        scaleX = scale,
                        scaleY = scale,
                        translationX = offsetX,
                        translationY = offsetY,
                    ),
            )

            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.55f))
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Cerrar", tint = Color.White)
                }
                Text(
                    text = "${currentIndex + 1} / ${images.size}",
                    color = Color.White,
                    style = MaterialTheme.typography.titleSmall,
                )
                IconButton(onClick = { onDownload(currentImage, currentIndex) }) {
                    Icon(Icons.Rounded.Download, contentDescription = "Guardar", tint = Color.White)
                }
            }

            if (images.size > 1) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.45f))
                        .padding(horizontal = 24.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    IconButton(
                        enabled = currentIndex > 0,
                        onClick = { if (currentIndex > 0) currentIndex-- },
                    ) {
                        Icon(
                            Icons.Rounded.ChevronLeft,
                            contentDescription = "Anterior",
                            tint = if (currentIndex > 0) Color.White else Color.White.copy(alpha = 0.3f),
                            modifier = Modifier.size(32.dp),
                        )
                    }
                    IconButton(
                        enabled = currentIndex < images.lastIndex,
                        onClick = { if (currentIndex < images.lastIndex) currentIndex++ },
                    ) {
                        Icon(
                            Icons.Rounded.ChevronRight,
                            contentDescription = "Siguiente",
                            tint = if (currentIndex < images.lastIndex) Color.White else Color.White.copy(alpha = 0.3f),
                            modifier = Modifier.size(32.dp),
                        )
                    }
                }
            }
        }
    }
}
