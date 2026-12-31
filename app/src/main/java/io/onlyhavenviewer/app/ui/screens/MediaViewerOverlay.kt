package io.onlyhavenviewer.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.onlyhavenviewer.app.data.model.MediaItem
import io.onlyhavenviewer.app.ui.theme.OhvAccentRed
import io.onlyhavenviewer.app.ui.theme.OhvBgBlack
import io.onlyhavenviewer.app.ui.theme.OhvCream
import io.onlyhavenviewer.app.ui.theme.OhvCreamMuted
import io.onlyhavenviewer.app.ui.theme.OhvSurfaceCard
import io.onlyhavenviewer.app.ui.viewmodel.ViewerPayload

@Composable
fun MediaViewerOverlay(
    payload: ViewerPayload,
    onClose: () -> Unit,
    onDownload: (MediaItem, String) -> Unit
) {
    val currentItem = payload.items.getOrNull(payload.initialIndex) ?: return

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(OhvBgBlack)
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(top = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = payload.postTitle.ifBlank { "Visor" },
                    color = OhvCream,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "@${payload.profileName} · ${currentItem.type.name}",
                    color = OhvCreamMuted,
                    fontSize = 12.sp
                )
            }
            IconButton(onClick = { onDownload(currentItem, payload.profileName) }) {
                Icon(Icons.Rounded.Download, contentDescription = "Descargar", tint = OhvAccentRed)
            }
            IconButton(onClick = onClose) {
                Icon(Icons.Rounded.Close, contentDescription = "Cerrar", tint = Color.White)
            }
        }

        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(OhvSurfaceCard)
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Media lista: ${currentItem.fileName ?: currentItem.url}",
                color = OhvCream,
                fontSize = 14.sp
            )
        }
    }
}
