package io.onlyhavenviewer.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val OhvAccentRed = Color(0xFFF5332C)
val OhvBgBlack = Color(0xFF000000)
val OhvSurfaceDark = Color(0xFF121212)
val OhvSurfaceCard = Color(0xFF1A1A1A)
val OhvCream = Color(0xFFCCC8B9)
val OhvCreamMuted = Color(0xFF9C988B)

private val OnlyHavenDarkColors = darkColorScheme(
    primary = OhvAccentRed,
    onPrimary = Color.White,
    secondary = OhvCream,
    onSecondary = OhvBgBlack,
    background = OhvBgBlack,
    onBackground = OhvCream,
    surface = OhvSurfaceDark,
    onSurface = OhvCream,
    surfaceVariant = OhvSurfaceCard,
    onSurfaceVariant = OhvCreamMuted,
    error = OhvAccentRed,
    onError = Color.White
)

@Composable
fun OnlyHavenTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = OnlyHavenDarkColors,
        content = content
    )
}
