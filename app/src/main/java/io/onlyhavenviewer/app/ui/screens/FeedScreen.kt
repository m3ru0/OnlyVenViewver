package io.onlyhavenviewer.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.onlyhavenviewer.app.data.model.MediaItem
import io.onlyhavenviewer.app.data.model.MediaPost
import io.onlyhavenviewer.app.data.model.MediaType
import io.onlyhavenviewer.app.ui.theme.OhvAccentRed
import io.onlyhavenviewer.app.ui.theme.OhvBgBlack
import io.onlyhavenviewer.app.ui.theme.OhvCream
import io.onlyhavenviewer.app.ui.theme.OhvCreamMuted
import io.onlyhavenviewer.app.ui.theme.OhvSurfaceCard

@Composable
fun FeedScreen(
    posts: List<MediaPost>,
    isLoading: Boolean,
    onRefresh: () -> Unit,
    onOpenPost: (MediaPost) -> Unit,
    onDownloadItem: (MediaItem, String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(OhvBgBlack)
            .padding(horizontal = 16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 18.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "OnlyHaven",
                    color = OhvCream,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Black
                )
                Text(
                    text = "Feed cronologico de favoritos",
                    color = OhvCreamMuted,
                    fontSize = 12.sp
                )
            }
            IconButton(onClick = onRefresh) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Actualizar", tint = OhvCream)
            }
        }

        if (isLoading && posts.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = OhvAccentRed)
            }
            return@Column
        }

        if (posts.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = "Sin publicaciones recientes. Agrega perfiles en Buscar.",
                    color = OhvCreamMuted,
                    fontSize = 14.sp
                )
            }
            return@Column
        }

        LazyColumn(
            contentPadding = PaddingValues(bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(posts, key = { it.id }) { post ->
                val firstItem = post.items.firstOrNull()
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(OhvSurfaceCard)
                        .clickable { onOpenPost(post) }
                        .padding(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "@${post.profileName}",
                            color = OhvAccentRed,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                        if (firstItem != null && firstItem.type == MediaType.VIDEO) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = "Video",
                                tint = OhvCream
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = post.title.ifBlank { "Publicacion sin titulo" },
                        color = OhvCream,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${post.items.size} archivo(s)",
                            color = OhvCreamMuted,
                            fontSize = 12.sp
                        )
                        if (firstItem != null) {
                            IconButton(onClick = { onDownloadItem(firstItem, post.profileName) }) {
                                Icon(
                                    Icons.Rounded.Download,
                                    contentDescription = "Descargar",
                                    tint = OhvCream
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
