package io.onlyhavenviewer.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

val OnlyHavenShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

object OnlyHavenRadius {
    val Pill = RoundedCornerShape(percent = 50)
    val FloatingBar = RoundedCornerShape(30.dp)
    val Card = RoundedCornerShape(22.dp)
    val CardCompact = RoundedCornerShape(18.dp)
    val MediaTile = RoundedCornerShape(14.dp)
    val Badge = RoundedCornerShape(10.dp)
    val BottomSheet = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
}
