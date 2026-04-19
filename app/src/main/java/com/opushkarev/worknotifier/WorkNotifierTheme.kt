package com.opushkarev.worknotifier

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private val LightColors = lightColorScheme(
    primary = Color(0xFF0A5CFF),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD9E5FF),
    onPrimaryContainer = Color(0xFF001B4D),
    secondary = Color(0xFF0B7B69),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFC1F1E6),
    onSecondaryContainer = Color(0xFF00201B),
    tertiary = Color(0xFFF0642E),
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFF5F8FD),
    onBackground = Color(0xFF11161F),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF11161F),
    surfaceVariant = Color(0xFFDCE4F2),
    onSurfaceVariant = Color(0xFF404756),
    outline = Color(0xFF70798C),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFAFC6FF),
    onPrimary = Color(0xFF002E7A),
    primaryContainer = Color(0xFF0044AD),
    onPrimaryContainer = Color(0xFFD9E5FF),
    secondary = Color(0xFF8CD9C9),
    onSecondary = Color(0xFF00382F),
    secondaryContainer = Color(0xFF005143),
    onSecondaryContainer = Color(0xFFC1F1E6),
    tertiary = Color(0xFFFFB69A),
    onTertiary = Color(0xFF5E1F00),
    background = Color(0xFF0B1220),
    onBackground = Color(0xFFE6ECF7),
    surface = Color(0xFF131B2C),
    onSurface = Color(0xFFE6ECF7),
    surfaceVariant = Color(0xFF2A3242),
    onSurfaceVariant = Color(0xFFC0C7D9),
    outline = Color(0xFF8A93A6),
)

private val WorkNotifierTypography = Typography(
    displaySmall = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 36.sp,
        lineHeight = 40.sp,
    ),
    headlineMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 28.sp,
        lineHeight = 32.sp,
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
    ),
    bodyLarge = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    labelLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
)

@Composable
fun WorkNotifierTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors,
        typography = WorkNotifierTypography,
        content = content,
    )
}
