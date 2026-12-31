package io.onlyhavenviewer.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.onlyhavenviewer.app.data.model.ProfileFolder
import io.onlyhavenviewer.app.ui.theme.OhvAccentRed
import io.onlyhavenviewer.app.ui.theme.OhvBgBlack
import io.onlyhavenviewer.app.ui.theme.OhvCream
import io.onlyhavenviewer.app.ui.theme.OhvCreamMuted
import io.onlyhavenviewer.app.ui.theme.OhvSurfaceCard
import io.onlyhavenviewer.app.ui.viewmodel.FavoritesViewMode

@Composable
fun FavoritesScreen(
    folders: List<ProfileFolder>,
    viewMode: FavoritesViewMode,
    onViewModeChange: (FavoritesViewMode) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(OhvBgBlack)
            .padding(horizontal = 16.dp)
    ) {
        Text(
            text = "Favoritos",
            color = OhvCream,
            fontSize = 24.sp,
            fontWeight = FontWeight.Black,
            modifier = Modifier.padding(top = 18.dp, bottom = 10.dp)
        )

        Row(
            modifier = Modifier
                .padding(bottom = 14.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(OhvSurfaceCard)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf(
                FavoritesViewMode.FOLDERS to "Carpetas",
                FavoritesViewMode.GLOBAL_GRID to "Cuadricula"
            ).forEach { (mode, label) ->
                val selected = viewMode == mode
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(if (selected) OhvAccentRed else Color.Transparent)
                        .clickable { onViewModeChange(mode) }
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = label,
                        color = if (selected) Color.White else OhvCreamMuted,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        if (folders.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = "Tus perfiles favoritos apareceran aqui.",
                    color = OhvCreamMuted,
                    fontSize = 14.sp
                )
            }
            return@Column
        }

        LazyVerticalGrid(
            columns = GridCells.Fixed(if (viewMode == FavoritesViewMode.FOLDERS) 2 else 3),
            contentPadding = PaddingValues(bottom = 104.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(folders, key = { it.id }) { folder ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(OhvSurfaceCard)
                        .padding(14.dp)
                ) {
                    Text(
                        text = folder.profileName,
                        color = OhvCream,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${folder.itemCount} items",
                        color = OhvCreamMuted,
                        fontSize = 11.sp
                    )
                }
            }
        }
    }
}
