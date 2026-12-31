package io.onlyhavenviewer.app.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.onlyhavenviewer.app.data.download.DownloadTaskState
import io.onlyhavenviewer.app.data.model.DownloadStatus
import io.onlyhavenviewer.app.ui.theme.OhvAccentRed
import io.onlyhavenviewer.app.ui.theme.OhvBgBlack
import io.onlyhavenviewer.app.ui.theme.OhvCream
import io.onlyhavenviewer.app.ui.theme.OhvCreamMuted
import io.onlyhavenviewer.app.ui.theme.OhvSurfaceCard

@Composable
fun DownloadsScreen(
    tasks: List<DownloadTaskState>,
    onClearFinished: () -> Unit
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
            Text(
                text = "Descargas",
                color = OhvCream,
                fontSize = 24.sp,
                fontWeight = FontWeight.Black
            )
            if (tasks.isNotEmpty()) {
                TextButton(onClick = onClearFinished) {
                    Text("Limpiar", color = OhvAccentRed)
                }
            }
        }

        if (tasks.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = "No hay descargas en cola.",
                    color = OhvCreamMuted,
                    fontSize = 14.sp
                )
            }
            return@Column
        }

        LazyColumn(
            contentPadding = PaddingValues(bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(tasks, key = { it.id }) { task ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(OhvSurfaceCard)
                        .padding(14.dp)
                ) {
                    Text(
                        text = "${task.profileName} · ${task.title}",
                        color = OhvCream,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = task.message ?: task.status.name,
                        color = OhvCreamMuted,
                        fontSize = 12.sp
                    )
                    if (task.status == DownloadStatus.DOWNLOADING || task.status == DownloadStatus.COMPRESSING) {
                        Spacer(Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { task.progress.coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth(),
                            color = OhvAccentRed,
                            trackColor = OhvBgBlack
                        )
                    }
                }
            }
        }
    }
}
