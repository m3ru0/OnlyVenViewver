package io.onlyhavenviewer.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import io.onlyhavenviewer.app.ui.theme.Creme
import io.onlyhavenviewer.app.ui.theme.CremeMuted
import io.onlyhavenviewer.app.ui.theme.CremeSoft
import io.onlyhavenviewer.app.ui.theme.FloatingBarBg
import io.onlyhavenviewer.app.ui.theme.OnlyHavenRadius
import io.onlyhavenviewer.app.ui.theme.OnlyHavenTokens
import io.onlyhavenviewer.app.ui.theme.OutlineSoft
import io.onlyhavenviewer.app.ui.theme.PureBlack
import io.onlyhavenviewer.app.ui.theme.Scarlet
import io.onlyhavenviewer.app.ui.theme.ScarletContainer
import io.onlyhavenviewer.app.ui.theme.ScarletSoft
import io.onlyhavenviewer.app.ui.theme.Surface2
import io.onlyhavenviewer.app.ui.theme.Surface3
import io.onlyhavenviewer.app.ui.theme.TextMuted
import io.onlyhavenviewer.app.ui.theme.TextPrimary
import io.onlyhavenviewer.app.ui.theme.TextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

data class FloatingNavTab(
    val route: String,
    val label: String,
    val icon: ImageVector,
    val badgeCount: Int = 0,
)

@Composable
fun FloatingBottomBar(
    tabs: List<FloatingNavTab>,
    currentRoute: String?,
    onSelect: (FloatingNavTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(
                start = OnlyHavenTokens.FloatingBarHorizontalMargin,
                end = OnlyHavenTokens.FloatingBarHorizontalMargin,
                bottom = OnlyHavenTokens.FloatingBarBottomMargin,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(OnlyHavenTokens.FloatingBarHeight),
            shape = OnlyHavenRadius.FloatingBar,
            color = FloatingBarBg,
            border = BorderStroke(OnlyHavenTokens.HairlineBorder, OutlineSoft),
            tonalElevation = 0.dp,
            shadowElevation = 0.dp,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                tabs.forEach { tab ->
                    val selected = currentRoute == tab.route
                    val pillColor by animateColorAsState(
                        targetValue = if (selected) ScarletContainer else Color.Transparent,
                        label = "nav_pill",
                    )
                    val contentColor by animateColorAsState(
                        targetValue = if (selected) Scarlet else TextSecondary,
                        label = "nav_tint",
                    )
                    val interaction = remember { MutableInteractionSource() }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .clip(OnlyHavenRadius.Pill)
                            .background(pillColor)
                            .clickable(
                                interactionSource = interaction,
                                indication = null,
                                onClick = { onSelect(tab) },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Box(contentAlignment = Alignment.TopEnd) {
                                Icon(
                                    imageVector = tab.icon,
                                    contentDescription = tab.label,
                                    tint = contentColor,
                                    modifier = Modifier.size(21.dp),
                                )
                                if (tab.badgeCount > 0) {
                                    Box(
                                        modifier = Modifier
                                            .offset(x = 8.dp, y = (-4).dp)
                                            .size(16.dp)
                                            .clip(CircleShape)
                                            .background(Scarlet),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = if (tab.badgeCount > 9) "9+" else tab.badgeCount.toString(),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = PureBlack,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (selected) TextPrimary else TextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ServiceBadgePill(
    service: String,
    modifier: Modifier = Modifier,
) {
    val (bg, fg, label) = when (service.lowercase(Locale.ROOT)) {
        "onlyfans" -> Triple(Color(0xFF132533), Color(0xFF66C5FF), "OnlyFans")
        "fansly" -> Triple(Color(0xFF172638), Color(0xFF7CAEFF), "Fansly")
        "patreon" -> Triple(ScarletSoft, Scarlet, "Patreon")
        else -> Triple(CremeSoft, Creme, service.replaceFirstChar { it.uppercase() })
    }
    Surface(
        modifier = modifier,
        shape = OnlyHavenRadius.Pill,
        color = bg,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = fg,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}

@Composable
fun StatusPill(
    text: String,
    containerColor: Color = Surface3,
    contentColor: Color = Creme,
    icon: ImageVector? = null,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = OnlyHavenRadius.Pill,
        color = containerColor,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(12.dp),
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun MediaCountPills(
    imageCount: Int,
    videoCount: Int,
    linkCount: Int,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (imageCount > 0) {
            StatusPill(
                text = "$imageCount",
                containerColor = Color(0xCC121215),
                contentColor = TextPrimary,
                icon = Icons.Rounded.Image,
            )
        }
        if (videoCount > 0) {
            StatusPill(
                text = "$videoCount",
                containerColor = Color(0xCC3A1614),
                contentColor = Scarlet,
                icon = Icons.Rounded.Videocam,
            )
        }
        if (linkCount > 0) {
            StatusPill(
                text = "$linkCount",
                containerColor = Color(0xCC252420),
                contentColor = Creme,
                icon = Icons.Rounded.Link,
            )
        }
    }
}

@Composable
fun ProfileAvatar(
    url: String,
    name: String,
    size: Dp = 44.dp,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(Surface3),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = name.trim().take(1).uppercase(Locale.ROOT).ifBlank { "?" },
            style = MaterialTheme.typography.titleSmall,
            color = CremeMuted,
        )
        if (url.isNotBlank()) {
            AsyncImage(
                model = url,
                contentDescription = name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
fun PillSegmentSelector(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = OnlyHavenRadius.Pill,
        color = Surface2,
        border = BorderStroke(OnlyHavenTokens.HairlineBorder, OutlineSoft),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            options.forEachIndexed { index, label ->
                val selected = index == selectedIndex
                Surface(
                    onClick = { onSelect(index) },
                    modifier = Modifier.weight(1f),
                    shape = OnlyHavenRadius.Pill,
                    color = if (selected) Scarlet else Color.Transparent,
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (selected) PureBlack else TextSecondary,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun EmptyStateBox(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    primaryActionLabel: String? = null,
    onPrimaryAction: (() -> Unit)? = null,
    secondaryActionLabel: String? = null,
    onSecondaryAction: (() -> Unit)? = null,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = OnlyHavenRadius.Card,
            color = Surface2,
            border = BorderStroke(OnlyHavenTokens.HairlineBorder, OutlineSoft),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Surface(
                    shape = CircleShape,
                    color = ScarletSoft,
                    modifier = Modifier.size(56.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = Scarlet,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    textAlign = TextAlign.Center,
                )
                if (primaryActionLabel != null && onPrimaryAction != null) {
                    Spacer(Modifier.height(18.dp))
                    Button(
                        onClick = onPrimaryAction,
                        shape = OnlyHavenRadius.Pill,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Scarlet,
                            contentColor = PureBlack,
                        ),
                    ) {
                        Text(primaryActionLabel)
                    }
                }
                if (secondaryActionLabel != null && onSecondaryAction != null) {
                    Spacer(Modifier.height(8.dp))
                    Surface(
                        onClick = onSecondaryAction,
                        shape = OnlyHavenRadius.Pill,
                        color = Surface3,
                    ) {
                        Text(
                            text = secondaryActionLabel,
                            style = MaterialTheme.typography.labelLarge,
                            color = Creme,
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 9.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ErrorStateBox(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    EmptyStateBox(
        icon = Icons.Rounded.ErrorOutline,
        title = "No se pudo cargar",
        subtitle = message,
        primaryActionLabel = "Reintentar",
        onPrimaryAction = onRetry,
        modifier = modifier,
    )
}

@Composable
fun LoadingStateBox(
    label: String = "Cargando…",
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(
                color = Scarlet,
                trackColor = Surface3,
                strokeWidth = 3.dp,
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
            )
        }
    }
}

@Composable
fun BrandHeaderRow(
    title: String,
    subtitle: String? = null,
    showLogo: Boolean = false,
    modifier: Modifier = Modifier,
    actions: @Composable () -> Unit = {},
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showLogo) {
            Surface(
                shape = OnlyHavenRadius.Badge,
                color = Surface2,
                border = BorderStroke(OnlyHavenTokens.HairlineBorder, OutlineSoft),
                modifier = Modifier.size(40.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    AngelBrandMark(size = 28.dp)
                }
            }
            Spacer(Modifier.width(12.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            actions()
        }
    }
}

fun formatEpochDate(epochMs: Long): String {
    if (epochMs <= 0L) return "Sin fecha"
    return SimpleDateFormat("dd MMM yyyy", Locale("es", "CO")).format(Date(epochMs))
}

fun formatRelativeTime(epochMs: Long): String {
    if (epochMs <= 0L) return "Sin fecha"
    val diff = (System.currentTimeMillis() - epochMs).coerceAtLeast(0L)
    val mins = TimeUnit.MILLISECONDS.toMinutes(diff)
    val hours = TimeUnit.MILLISECONDS.toHours(diff)
    val days = TimeUnit.MILLISECONDS.toDays(diff)
    return when {
        mins < 1 -> "Hace un momento"
        mins < 60 -> "Hace $mins min"
        hours < 24 -> "Hace $hours h"
        days < 7 -> "Hace $days d"
        else -> formatEpochDate(epochMs)
    }
}

fun formatCountCompact(count: Int): String = when {
    count >= 1_000_000 -> String.format(Locale.US, "%.1fM", count / 1_000_000.0)
    count >= 1_000 -> String.format(Locale.US, "%.1fK", count / 1_000.0)
    else -> count.toString()
}

fun formatCountCompact(count: Long): String = when {
    count >= 1_000_000L -> String.format(Locale.US, "%.1fM", count / 1_000_000.0)
    count >= 1_000L -> String.format(Locale.US, "%.1fK", count / 1_000.0)
    else -> count.toString()
}
