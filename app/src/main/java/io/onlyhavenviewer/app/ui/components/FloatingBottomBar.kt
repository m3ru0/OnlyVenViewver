package io.onlyhavenviewer.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.onlyhavenviewer.app.ui.navigation.OhvRoute
import io.onlyhavenviewer.app.ui.theme.OhvAccentRed
import io.onlyhavenviewer.app.ui.theme.OhvBgBlack
import io.onlyhavenviewer.app.ui.theme.OhvCream
import io.onlyhavenviewer.app.ui.theme.OhvCreamMuted
import io.onlyhavenviewer.app.ui.theme.OhvSurfaceCard

private data class NavTab(
    val route: OhvRoute,
    val label: String,
    val icon: ImageVector
)

private val bottomTabs = listOf(
    NavTab(OhvRoute.Feed, "Feed", Icons.Rounded.Home),
    NavTab(OhvRoute.Search, "Buscar", Icons.Rounded.Search),
    NavTab(OhvRoute.Favorites, "Favoritos", Icons.Rounded.Favorite),
    NavTab(OhvRoute.Downloads, "Descargas", Icons.Rounded.Download),
    NavTab(OhvRoute.Settings, "Ajustes", Icons.Rounded.Settings)
)

@Composable
fun FloatingBottomBar(
    currentRoute: OhvRoute,
    activeDownloadsCount: Int,
    onSelect: (OhvRoute) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(32.dp))
                .background(OhvSurfaceCard.copy(alpha = 0.96f))
                .border(1.dp, OhvCream.copy(alpha = 0.14f), RoundedCornerShape(32.dp))
                .padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            bottomTabs.forEach { tab ->
                val selected = currentRoute == tab.route
                val bgColor by animateColorAsState(
                    targetValue = if (selected) OhvAccentRed else Color.Transparent,
                    label = "tab_bg"
                )
                val contentColor by animateColorAsState(
                    targetValue = if (selected) Color.White else OhvCreamMuted,
                    label = "tab_fg"
                )

                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(24.dp))
                        .background(bgColor)
                        .clickable { onSelect(tab.route) }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = tab.label,
                            tint = contentColor,
                            modifier = Modifier.size(20.dp)
                        )
                        if (tab.route == OhvRoute.Downloads && activeDownloadsCount > 0) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(if (selected) OhvBgBlack else OhvAccentRed)
                            )
                        }
                    }
                    Text(
                        text = tab.label,
                        color = contentColor,
                        fontSize = 10.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }
    }
}
