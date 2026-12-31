package io.onlyhavenviewer.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val PurpleAccent = Color(0xFFA78BFA)
val PurpleAccentSoft = Color(0xFFC4B5FD)
val PurpleContainerDark = Color(0xFF33265A)
val ObsidianBg = Color(0xFF0D0B12)
val ObsidianSurface = Color(0xFF15111E)
val ObsidianCard = Color(0xFF1D1729)
val ObsidianCardHigh = Color(0xFF261F36)
val TextPrimaryDark = Color(0xFFF3EEFC)
val TextSecondaryDark = Color(0xFFAFA5C4)
val OutlineDark = Color(0xFF3B3152)

val ServiceOnlyFansColor = Color(0xFF22A8F0)
val ServiceFanslyColor = Color(0xFF3B82F6)
val ServicePatreonColor = Color(0xFFFF6D4A)

private val DarkColorScheme = darkColorScheme(
    primary = PurpleAccent,
    onPrimary = Color(0xFF180D36),
    primaryContainer = PurpleContainerDark,
    onPrimaryContainer = Color(0xFFE9E1FF),
    secondary = PurpleAccentSoft,
    onSecondary = Color(0xFF231642),
    secondaryContainer = Color(0xFF2A2142),
    onSecondaryContainer = Color(0xFFE5DEFA),
    tertiary = Color(0xFFD8B4FE),
    background = ObsidianBg,
    onBackground = TextPrimaryDark,
    surface = ObsidianSurface,
    onSurface = TextPrimaryDark,
    surfaceVariant = ObsidianCard,
    onSurfaceVariant = TextSecondaryDark,
    surfaceContainerLowest = Color(0xFF09070D),
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianCard,
    surfaceContainerHigh = ObsidianCardHigh,
    surfaceContainerHighest = Color(0xFF302744),
    outline = OutlineDark,
    outlineVariant = Color(0xFF2A223B),
    error = Color(0xFFFF7A90),
    onError = Color(0xFF3D0612),
)

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF6D28D9),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFEDE9FE),
    onPrimaryContainer = Color(0xFF2E1065),
    secondary = Color(0xFF7C3AED),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFF3E8FF),
    onSecondaryContainer = Color(0xFF3B0764),
    background = Color(0xFFF8F7FC),
    onBackground = Color(0xFF1C1628),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1C1628),
    surfaceVariant = Color(0xFFEFECF7),
    onSurfaceVariant = Color(0xFF5D5370),
    outline = Color(0xFFD0C7E2),
)

private val AppTypography = Typography(
    headlineSmall = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.2).sp),
    titleLarge = TextStyle(fontSize = 19.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
    titleSmall = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
)

@Composable
fun OnlyHavenTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme,
        typography = AppTypography,
        content = content,
    )
}
