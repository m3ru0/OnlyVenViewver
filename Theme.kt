package io.onlyhavenviewer.app.ui.theme

import android.app.Activity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val OnlyHavenDarkColorScheme = darkColorScheme(
    primary = Scarlet,
    onPrimary = PureBlack,
    primaryContainer = ScarletContainer,
    onPrimaryContainer = TextPrimary,
    secondary = Creme,
    onSecondary = PureBlack,
    secondaryContainer = CremeSoft,
    onSecondaryContainer = Creme,
    tertiary = CremeMuted,
    onTertiary = PureBlack,
    background = Surface0,
    onBackground = TextPrimary,
    surface = Surface1,
    onSurface = TextPrimary,
    surfaceVariant = Surface2,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = Surface0,
    surfaceContainerLow = Surface1,
    surfaceContainer = Surface2,
    surfaceContainerHigh = Surface3,
    surfaceContainerHighest = Surface4,
    outline = OutlineSoft,
    outlineVariant = OutlineSubtle,
    error = ErrorRose,
    onError = PureBlack,
    errorContainer = ScarletSoft,
    onErrorContainer = TextPrimary
)

@Composable
fun OnlyHavenViewerTheme(
    content: @Composable () -> Unit
) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = false
            controller.isAppearanceLightNavigationBars = false
        }
    }

    MaterialTheme(
        colorScheme = OnlyHavenDarkColorScheme,
        typography = OnlyHavenTypography,
        shapes = OnlyHavenShapes,
        content = content
    )
}
