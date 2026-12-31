package io.onlyhavenviewer.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private val OhvFontFamily = FontFamily.SansSerif

val OhvTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = OhvFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 30.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.4).sp,
        color = OhvCreme
    ),
    headlineMedium = TextStyle(
        fontFamily = OhvFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.3).sp,
        color = OhvCreme
    ),
    headlineSmall = TextStyle(
        fontFamily = OhvFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.2).sp,
        color = OhvCreme
    ),
    titleLarge = TextStyle(
        fontFamily = OhvFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
        letterSpacing = (-0.1).sp,
        color = OhvCreme
    ),
    titleMedium = TextStyle(
        fontFamily = OhvFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 21.sp,
        letterSpacing = 0.sp,
        color = OhvCreme
    ),
    titleSmall = TextStyle(
        fontFamily = OhvFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.1.sp,
        color = OhvCreme
    ),
    bodyLarge = TextStyle(
        fontFamily = OhvFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.1.sp,
        color = OhvCreme
    ),
    bodyMedium = TextStyle(
        fontFamily = OhvFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 13.5.sp,
        lineHeight = 19.sp,
        letterSpacing = 0.15.sp,
        color = OhvCremeMuted
    ),
    bodySmall = TextStyle(
        fontFamily = OhvFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.2.sp,
        color = OhvCremeMuted
    ),
    labelLarge = TextStyle(
        fontFamily = OhvFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.5.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.1.sp,
        color = OhvCreme
    ),
    labelMedium = TextStyle(
        fontFamily = OhvFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 11.5.sp,
        lineHeight = 15.sp,
        letterSpacing = 0.25.sp,
        color = OhvCremeMuted
    ),
    labelSmall = TextStyle(
        fontFamily = OhvFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 10.sp,
        lineHeight = 13.sp,
        letterSpacing = 0.35.sp,
        color = OhvCremeMuted
    )
)
