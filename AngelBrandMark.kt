package io.onlyhavenviewer.app.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.onlyhavenviewer.app.R

/**
 * Emblema pixel art oficial de OnlyHavenViewer (ángel sin línea de suelo).
 * Usa FilterQuality.None para conservar los bordes nítidos en cualquier tamaño.
 */
@Composable
fun AngelBrandMark(
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
    tint: Color? = null,
    contentDescription: String? = "OnlyHavenViewer"
) {
    val bitmap = ImageBitmap.imageResource(id = R.drawable.ic_angel_logo)
    Image(
        bitmap = bitmap,
        contentDescription = contentDescription,
        modifier = modifier.size(size),
        contentScale = ContentScale.Fit,
        filterQuality = FilterQuality.None,
        colorFilter = tint?.let { ColorFilter.tint(it) }
    )
}
