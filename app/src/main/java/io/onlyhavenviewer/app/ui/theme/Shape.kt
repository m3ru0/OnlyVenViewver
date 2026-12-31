package io.onlyhavenviewer.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

val OhvPillShape = RoundedCornerShape(999.dp)

val OhvShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

@Immutable
data class OhvDesignTokens(
    val cardRadius: Dp = 22.dp,
    val mediaRadius: Dp = 18.dp,
    val sheetRadius: Dp = 28.dp,
    val screenPadding: Dp = 16.dp,
    val cardPadding: Dp = 14.dp,
    val gridSpacing: Dp = 10.dp,
    val sectionSpacing: Dp = 20.dp,
    val hairlineWidth: Dp = 0.75.dp,
    val floatingBarHeight: Dp = 64.dp,
    val floatingBarBottomMargin: Dp = 14.dp,
    val floatingBarHorizontalMargin: Dp = 14.dp,
    val floatingBarContentPadding: Dp = 96.dp
)
