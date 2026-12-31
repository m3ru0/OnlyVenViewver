package io.onlyhavenviewer.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.onlyhavenviewer.app.R
import io.onlyhavenviewer.app.ui.theme.OhvPillShape
import io.onlyhavenviewer.app.ui.theme.OhvTheme

/**
 * Pixel-art angel brand mark (without ground line or ground dots).
 * When [monochromeTint] is null, displays the full Scarlet + Creme palette.
 */
@Composable
fun OhvAngelLogo(
    modifier: Modifier = Modifier,
    size: Dp = 28.dp,
    monochromeTint: Color? = null,
    contentDescription: String? = "OnlyHavenViewer"
) {
    val resId = if (monochromeTint == null) {
        R.drawable.ic_angel_brand
    } else {
        R.drawable.ic_angel_mark
    }
    Image(
        painter = painterResource(id = resId),
        contentDescription = contentDescription,
        contentScale = ContentScale.Fit,
        colorFilter = monochromeTint?.let { ColorFilter.tint(it) },
        modifier = modifier.size(size)
    )
}

/**
 * Curved dark container block with clean contrast and subtle hairline separation.
 */
@Composable
fun OhvCurvedCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = OhvTheme.tokens.cardRadius,
    containerColor: Color = OhvTheme.colors.surface1,
    borderColor: Color = OhvTheme.colors.outlineSubtle,
    contentPadding: PaddingValues = PaddingValues(OhvTheme.tokens.cardPadding),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    val border = if (borderColor != Color.Transparent) {
        BorderStroke(OhvTheme.tokens.hairlineWidth, borderColor)
    } else {
        null
    }
    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = modifier,
            shape = shape,
            color = containerColor,
            contentColor = OhvTheme.colors.creme,
            border = border,
            tonalElevation = 0.dp
        ) {
            Column(modifier = Modifier.padding(contentPadding), content = content)
        }
    } else {
        Surface(
            modifier = modifier,
            shape = shape,
            color = containerColor,
            contentColor = OhvTheme.colors.creme,
            border = border,
            tonalElevation = 0.dp
        ) {
            Column(modifier = Modifier.padding(contentPadding), content = content)
        }
    }
}

enum class OhvPillVariant {
    Scarlet,
    Creme,
    Subtle,
    Outline
}

/**
 * Rounded pill button tailored for the high-contrast curved UI.
 */
@Composable
fun OhvPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: OhvPillVariant = OhvPillVariant.Scarlet,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(horizontal = 18.dp, vertical = 11.dp)
) {
    val colors = OhvTheme.colors
    val (bg, fg, border) = when (variant) {
        OhvPillVariant.Scarlet -> Triple(
            colors.scarlet,
            colors.surface0,
            null
        )
        OhvPillVariant.Creme -> Triple(
            colors.creme,
            colors.surface0,
            null
        )
        OhvPillVariant.Subtle -> Triple(
            colors.surface2,
            colors.creme,
            BorderStroke(OhvTheme.tokens.hairlineWidth, colors.outline)
        )
        OhvPillVariant.Outline -> Triple(
            Color.Transparent,
            colors.creme,
            BorderStroke(OhvTheme.tokens.hairlineWidth, colors.cremeMuted)
        )
    }

    val effectiveBg = if (enabled) bg else colors.surface2
    val effectiveFg = if (enabled) fg else colors.cremeSubtle

    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier,
        shape = OhvPillShape,
        color = effectiveBg,
        contentColor = effectiveFg,
        border = if (enabled) border else BorderStroke(OhvTheme.tokens.hairlineWidth, colors.outlineSubtle)
    ) {
        Row(
            modifier = Modifier.padding(contentPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = effectiveFg
                )
                Spacer(modifier = Modifier.width(6.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                color = effectiveFg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Compact status/tag pill (e.g., HD, Video, count, compressed badge).
 */
@Composable
fun OhvPillBadge(
    text: String,
    modifier: Modifier = Modifier,
    containerColor: Color = OhvTheme.colors.surface3,
    contentColor: Color = OhvTheme.colors.creme,
    borderColor: Color = Color.Transparent,
    leadingIcon: ImageVector? = null
) {
    Surface(
        modifier = modifier,
        shape = OhvPillShape,
        color = containerColor,
        contentColor = contentColor,
        border = if (borderColor != Color.Transparent) {
            BorderStroke(OhvTheme.tokens.hairlineWidth, borderColor)
        } else {
            null
        }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    modifier = Modifier.size(12.dp),
                    tint = contentColor
                )
                Spacer(modifier = Modifier.width(4.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                color = contentColor,
                maxLines = 1
            )
        }
    }
}

/**
 * Reusable section header with optional subtitle and trailing action slot.
 */
@Composable
fun OhvSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = OhvTheme.colors.creme,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = OhvTheme.colors.cremeMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (trailing != null) {
            Spacer(modifier = Modifier.width(12.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                content = trailing
            )
        }
    }
}

/**
 * Tab descriptor for the floating 5-tab navigation pill bar.
 */
@Immutable
data class OhvNavTab(
    val route: String,
    val label: String,
    val icon: ImageVector,
    val selectedIcon: ImageVector = icon,
    val badgeCount: Int = 0
)

/**
 * Floating 5-tab bottom navigation pill bar in Scarlet / Black / Creme.
 * Soft curved elevation — zero neo-brutalism.
 */
@Composable
fun OhvFloatingNavBar(
    tabs: List<OhvNavTab>,
    selectedRoute: String,
    onSelect: (OhvNavTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = OhvTheme.colors
    val tokens = OhvTheme.tokens

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(
                start = tokens.floatingBarHorizontalMargin,
                end = tokens.floatingBarHorizontalMargin,
                bottom = tokens.floatingBarBottomMargin
            ),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = OhvPillShape,
            color = colors.surfaceFloating,
            contentColor = colors.creme,
            border = BorderStroke(tokens.hairlineWidth, colors.outline),
            shadowElevation = 12.dp,
            tonalElevation = 0.dp,
            modifier = Modifier
                .fillMaxWidth()
                .height(tokens.floatingBarHeight)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                tabs.forEach { tab ->
                    val selected = tab.route == selectedRoute
                    val pillColor by animateColorAsState(
                        targetValue = if (selected) colors.scarlet else Color.Transparent,
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        label = "navPillBg"
                    )
                    val contentColor by animateColorAsState(
                        targetValue = if (selected) colors.surface0 else colors.cremeMuted,
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        label = "navPillFg"
                    )
                    val interactionSource = remember { MutableInteractionSource() }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(OhvPillShape)
                            .background(pillColor)
                            .clickable(
                                interactionSource = interactionSource,
                                indication = null,
                                onClick = { onSelect(tab) }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(horizontal = 2.dp)
                        ) {
                            Box(contentAlignment = Alignment.TopEnd) {
                                Icon(
                                    imageVector = if (selected) tab.selectedIcon else tab.icon,
                                    contentDescription = tab.label,
                                    tint = contentColor,
                                    modifier = Modifier.size(21.dp)
                                )
                                if (tab.badgeCount > 0 && !selected) {
                                    Box(
                                        modifier = Modifier
                                            .offset(x = 6.dp, y = (-3).dp)
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(colors.scarlet)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = tab.label,
                                fontSize = 9.5.sp,
                                lineHeight = 11.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = contentColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}
