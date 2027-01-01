package io.onlyhavenviewer.app.ui.components

import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import io.onlyhavenviewer.app.data.model.MediaVideoItem
import io.onlyhavenviewer.app.ui.theme.Creme
import io.onlyhavenviewer.app.ui.theme.OnlyHavenRadius
import io.onlyhavenviewer.app.ui.theme.OnlyHavenTokens
import io.onlyhavenviewer.app.ui.theme.OutlineSoft
import io.onlyhavenviewer.app.ui.theme.PureBlack
import io.onlyhavenviewer.app.ui.theme.Scarlet
import io.onlyhavenviewer.app.ui.theme.Surface2
import io.onlyhavenviewer.app.ui.theme.Surface3
import io.onlyhavenviewer.app.ui.theme.TextPrimary
import io.onlyhavenviewer.app.ui.theme.TextSecondary
import okhttp3.OkHttpClient
import java.util.concurrent.ConcurrentHashMap

data class VideoPlaybackPayload(
    val url: String,
    val title: String,
    val fileName: String,
    val creatorName: String?,
    val creatorId: String,
    val headers: Map<String, String> = emptyMap(),
)

object PlaybackSessionRegistry {
    private val map = ConcurrentHashMap<String, VideoPlaybackPayload>()

    fun put(id: String, payload: VideoPlaybackPayload) {
        map[id] = payload
    }

    fun get(id: String): VideoPlaybackPayload? = map[id]
}

@OptIn(UnstableApi::class)
@Composable
fun InlineVideoCard(
    video: MediaVideoItem,
    okHttpClient: OkHttpClient,
    defaultHeaders: Map<String, String>,
    autoPlay: Boolean,
    onOpenFullscreen: () -> Unit,
    onDownload: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var errorMessage by remember(video.url) { mutableStateOf<String?>(null) }
    var activated by remember(video.url) { mutableStateOf(autoPlay) }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = OnlyHavenRadius.CardCompact,
        color = Surface2,
        border = BorderStroke(OnlyHavenTokens.HairlineBorder, OutlineSoft),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            if (!activated) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .background(PureBlack),
                    contentAlignment = Alignment.Center,
                ) {
                    Surface(
                        onClick = { activated = true },
                        color = Scarlet,
                        shape = OnlyHavenRadius.Pill,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = "Reproducir",
                                tint = PureBlack,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Reproducir",
                                style = MaterialTheme.typography.labelLarge,
                                color = PureBlack,
                            )
                        }
                    }
                    Surface(
                        shape = OnlyHavenRadius.Pill,
                        color = Color(0xCC121215),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(10.dp),
                    ) {
                        Text(
                            text = video.extension.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = Creme,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
            } else if (errorMessage != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .background(PureBlack)
                        .padding(16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = Scarlet,
                            modifier = Modifier.size(28.dp),
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = errorMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(8.dp))
                        Surface(
                            onClick = {
                                errorMessage = null
                                onOpenFullscreen()
                            },
                            shape = OnlyHavenRadius.Pill,
                            color = Surface3,
                        ) {
                            Text(
                                text = "Abrir en reproductor",
                                style = MaterialTheme.typography.labelMedium,
                                color = Creme,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
            } else {
                val exoPlayer = remember(video.url) {
                    val dataSourceFactory = OkHttpDataSource.Factory(okHttpClient)
                        .setDefaultRequestProperties(defaultHeaders)
                    ExoPlayer.Builder(context)
                        .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
                        .build()
                        .apply {
                            setMediaItem(MediaItem.fromUri(video.url))
                            playWhenReady = autoPlay
                            prepare()
                        }
                }

                DisposableEffect(exoPlayer) {
                    val listener = object : Player.Listener {
                        override fun onPlayerError(error: PlaybackException) {
                            errorMessage = error.localizedMessage ?: "No se pudo reproducir el video"
                        }
                    }
                    exoPlayer.addListener(listener)
                    onDispose {
                        exoPlayer.removeListener(listener)
                        exoPlayer.release()
                    }
                }

                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT,
                            )
                            useController = true
                            setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
                            player = exoPlayer
                        }
                    },
                    update = { view -> view.player = exoPlayer },
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .background(PureBlack),
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = video.name,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onDownload) {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = "Descargar video",
                        tint = Creme,
                        modifier = Modifier.size(20.dp),
                    )
                }
                IconButton(onClick = onOpenFullscreen) {
                    Surface(shape = CircleShape, color = Surface3, modifier = Modifier.size(32.dp)) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Fullscreen,
                                contentDescription = "Pantalla completa",
                                tint = TextPrimary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
