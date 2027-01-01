package io.onlyhavenviewer.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Downloading
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideoSettings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.onlyhavenviewer.app.data.download.formatFileSize
import io.onlyhavenviewer.app.data.model.DownloadRecord
import io.onlyhavenviewer.app.data.model.DownloadStatus
import io.onlyhavenviewer.app.data.prefs.UserSettings
import io.onlyhavenviewer.app.ui.components.BrandHeaderRow
import io.onlyhavenviewer.app.ui.components.EmptyStateBox
import io.onlyhavenviewer.app.ui.components.StatusPill
import io.onlyhavenviewer.app.ui.theme.Creme
import io.onlyhavenviewer.app.ui.theme.ErrorRose
import io.onlyhavenviewer.app.ui.theme.OnlyHavenRadius
import io.onlyhavenviewer.app.ui.theme.OnlyHavenTokens
import io.onlyhavenviewer.app.ui.theme.OutlineSoft
import io.onlyhavenviewer.app.ui.theme.Scarlet
import io.onlyhavenviewer.app.ui.theme.ScarletSoft
import io.onlyhavenviewer.app.ui.theme.SuccessGreen
import io.onlyhavenviewer.app.ui.theme.Surface0
import io.onlyhavenviewer.app.ui.theme.Surface2
import io.onlyhavenviewer.app.ui.theme.Surface3
import io.onlyhavenviewer.app.ui.theme.TextPrimary
import io.onlyhavenviewer.app.ui.theme.TextSecondary
import io.onlyhavenviewer.app.ui.theme.WarningAmber
import io.onlyhavenviewer.app.ui.viewmodel.DownloadsViewModel

@Composable
fun DownloadsScreen(
    viewModel: DownloadsViewModel,
    settings: UserSettings,
    onPickFolderShortcut: () -> Unit,
    onMessage: (String) -> Unit,
) {
    val downloads by viewModel.downloads.collectAsStateWithLifecycle()
    val hasFinished = downloads.any {
        it.status == DownloadStatus.COMPLETED ||
            it.status == DownloadStatus.FAILED ||
            it.status == DownloadStatus.CANCELLED
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Surface0)
            .statusBarsPadding(),
    ) {
        BrandHeaderRow(
            title = "Descargas",
            subtitle = if (downloads.isEmpty()) {
                "Prefijo por perfil y optimización >500 MB"
            } else {
                "${downloads.size} elementos en cola/registro"
            },
            actions = {
                if (hasFinished) {
                    IconButton(onClick = { viewModel.clearFinished() }) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteSweep,
                            contentDescription = "Limpiar completadas",
                            tint = Creme,
                        )
                    }
                }
            },
        )

        // Banner de carpeta destino
        Surface(
            onClick = onPickFolderShortcut,
            shape = OnlyHavenRadius.CardCompact,
            color = Surface2,
            border = BorderStroke(OnlyHavenTokens.HairlineBorder, OutlineSoft),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.FolderOpen, contentDescription = null, tint = Scarlet, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (settings.hasCustomDownloadFolder) settings.downloadFolderLabel else "Galería / OnlyHavenViewer",
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (settings.compressLargeVideos) {
                            "Videos >500 MB se optimizan a <400 MB"
                        } else {
                            "Compresión automática desactivada"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 1,
                    )
                }
                StatusPill(text = "Cambiar", containerColor = Surface3, contentColor = Creme)
            }
        }

        if (downloads.isEmpty()) {
            EmptyStateBox(
                icon = Icons.Rounded.Download,
                title = "Sin descargas recientes",
                subtitle = "Los archivos que descargues se guardarán con el prefijo del perfil y los videos mayores a 500 MB se optimizarán automáticamente por debajo de 400 MB.",
                modifier = Modifier.padding(bottom = OnlyHavenTokens.FloatingBarSafeBottomPadding),
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 10.dp,
                    bottom = OnlyHavenTokens.FloatingBarSafeBottomPadding,
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(downloads, key = { it.id }) { record ->
                    DownloadItemCard(
                        record = record,
                        onCancel = { viewModel.cancel(record.id) },
                        onRetry = { viewModel.retry(record, onMessage) },
                        onRemove = { viewModel.remove(record.id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun DownloadItemCard(
    record: DownloadRecord,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onRemove: () -> Unit,
) {
    val isActive = record.status in setOf(
        DownloadStatus.QUEUED,
        DownloadStatus.RESOLVING,
        DownloadStatus.DOWNLOADING,
        DownloadStatus.COMPRESSING,
        DownloadStatus.SAVING,
    )

    val (statusLabel, statusBg, statusFg, statusIcon) = when (record.status) {
        DownloadStatus.QUEUED -> Quad("En cola", Surface3, Creme, Icons.Rounded.Download)
        DownloadStatus.RESOLVING -> Quad("Resolviendo", Surface3, WarningAmber, Icons.Rounded.Downloading)
        DownloadStatus.DOWNLOADING -> Quad("Descargando ${record.progressPercent}%", ScarletSoft, Scarlet, Icons.Rounded.Downloading)
        DownloadStatus.COMPRESSING -> Quad("Optimizando <400 MB", Color(0xFF2B2214), WarningAmber, Icons.Rounded.VideoSettings)
        DownloadStatus.SAVING -> Quad("Guardando…", Surface3, Creme, Icons.Rounded.FolderOpen)
        DownloadStatus.COMPLETED -> Quad("Completada", Color(0xFF132919), SuccessGreen, Icons.Rounded.CheckCircle)
        DownloadStatus.FAILED -> Quad("Error", ScarletSoft, ErrorRose, Icons.Rounded.ErrorOutline)
        DownloadStatus.CANCELLED -> Quad("Cancelada", Surface3, TextSecondary, Icons.Rounded.Cancel)
    }

    Surface(
        shape = OnlyHavenRadius.CardCompact,
        color = Surface2,
        border = BorderStroke(OnlyHavenTokens.HairlineBorder, OutlineSoft),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (record.isVideo) Icons.Rounded.Videocam else Icons.Rounded.Image,
                    contentDescription = null,
                    tint = if (record.isVideo) Scarlet else Creme,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = record.displayFileName,
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (isActive) {
                    IconButton(onClick = onCancel, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Rounded.Cancel, contentDescription = "Cancelar", tint = ErrorRose, modifier = Modifier.size(18.dp))
                    }
                } else {
                    if (record.status == DownloadStatus.FAILED || record.status == DownloadStatus.CANCELLED) {
                        IconButton(onClick = onRetry, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Reintentar", tint = Creme, modifier = Modifier.size(18.dp))
                        }
                    }
                    IconButton(onClick = onRemove, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Quitar", tint = TextSecondary, modifier = Modifier.size(18.dp))
                    }
                }
            }

            Spacer(Modifier.height(6.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                StatusPill(
                    text = statusLabel,
                    containerColor = statusBg,
                    contentColor = statusFg,
                    icon = statusIcon,
                )
                Text(
                    text = record.creatorName,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (isActive) {
                Spacer(Modifier.height(10.dp))
                if (record.status == DownloadStatus.DOWNLOADING && record.totalBytes > 0L) {
                    LinearProgressIndicator(
                        progress = { (record.progressPercent / 100f).coerceIn(0f, 1f) },
                        color = Scarlet,
                        trackColor = Surface3,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(OnlyHavenRadius.Pill),
                    )
                } else {
                    LinearProgressIndicator(
                        color = if (record.status == DownloadStatus.COMPRESSING) WarningAmber else Scarlet,
                        trackColor = Surface3,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(OnlyHavenRadius.Pill),
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
            val detailText = when {
                record.wasCompressed && record.compressedBytes > 0L ->
                    "Optimizado: ${formatFileSize(record.totalBytes)} → ${formatFileSize(record.compressedBytes)}"
                record.status == DownloadStatus.FAILED ->
                    record.errorMessage ?: "Fallo al descargar"
                record.outputLocationLabel != null ->
                    record.outputLocationLabel
                record.totalBytes > 0L ->
                    "${formatFileSize(record.downloadedBytes)} / ${formatFileSize(record.totalBytes)}"
                record.downloadedBytes > 0L ->
                    formatFileSize(record.downloadedBytes)
                else -> "Perfil: ${record.creatorId}"
            }
            Text(
                text = detailText,
                style = MaterialTheme.typography.bodySmall,
                color = if (record.status == DownloadStatus.FAILED) ErrorRose else TextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
