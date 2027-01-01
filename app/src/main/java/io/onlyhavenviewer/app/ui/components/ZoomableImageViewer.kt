package io.onlyhavenviewer.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import io.onlyhavenviewer.app.data.model.MediaImageItem
import io.onlyhavenviewer.app.ui.theme.Creme
import io.onlyhavenviewer.app.ui.theme.OnlyHavenRadius
import io.onlyhavenviewer.app.ui.theme.PureBlack
import io.onlyhavenviewer.app.ui.theme.TextPrimary

@Composable
fun ZoomableImageViewer(
    images: List<MediaImageItem>,
    initialIndex: Int,
    onDismiss: () -> Unit,
    onDownloadImage: (MediaImageItem) -> Unit,
) {
    if (images.isEmpty()) return
    val safeStart = initialIndex.coerceIn(0, images.lastIndex)
    val pagerState = rememberPagerState(initialPage = safeStart, pageCount = { images.size })
    var isZoomed by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(PureBlack),
    ) {
        HorizontalPager(
            state = pagerState,
            userScrollEnabled = !isZoomed,
            modifier = Modifier.fillMaxSize(),
        ) { page ->
            val item = images[page]
            var scale by remember(page) { mutableFloatStateOf(1f) }
            var offset by remember(page) { mutableStateOf(Offset.Zero) }
            val transformState = rememberTransformableState { zoomChange, panChange, _ ->
                val newScale = (scale * zoomChange).coerceIn(1f, 5f)
                scale = newScale
                if (newScale > 1.05f) {
                    offset += panChange * newScale
                } else {
                    offset = Offset.Zero
                }
                isZoomed = newScale > 1.05f
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(page) {
                        detectTapGestures(
                            onDoubleTap = {
                                if (scale > 1.2f) {
                                    scale = 1f
                                    offset = Offset.Zero
                                    isZoomed = false
                                } else {
                                    scale = 2.6f
                                    isZoomed = true
                                }
                            },
                        )
                    }
                    .transformable(state = transformState),
                contentAlignment = Alignment.Center,
            ) {
                AsyncImage(
                    model = item.url,
                    contentDescription = item.name,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = offset.x
                            translationY = offset.y
                        },
                )
            }
        }

        // Barra superior flotante
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .align(Alignment.TopCenter),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(shape = CircleShape, color = Color(0xB8141417)) {
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Cerrar",
                        tint = TextPrimary,
                    )
                }
            }
            Surface(shape = OnlyHavenRadius.Pill, color = Color(0xB8141417)) {
                Text(
                    text = "${pagerState.currentPage + 1} / ${images.size}",
                    style = MaterialTheme.typography.labelLarge,
                    color = TextPrimary,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                )
            }
            Surface(shape = CircleShape, color = Color(0xB8141417)) {
                IconButton(onClick = { onDownloadImage(images[pagerState.currentPage]) }) {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = "Descargar imagen",
                        tint = Creme,
                    )
                }
            }
        }

        // Pie de archivo
        val current = images[pagerState.currentPage]
        if (!current.name.isNullOrBlank()) {
            Surface(
                shape = OnlyHavenRadius.Pill,
                color = Color(0xB8141417),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 18.dp, start = 16.dp, end = 16.dp),
            ) {
                Text(
                    text = current.name,
                    style = MaterialTheme.typography.labelMedium,
                    color = Creme,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                )
            }
        }
    }
}
