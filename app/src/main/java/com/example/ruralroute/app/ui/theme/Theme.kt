package com.example.ruralroute.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.Composable

private val DarkColorScheme = darkColorScheme(
    primary = RuralRouteBlueLight,
    onPrimary = Color(0xFF0B1220),
    primaryContainer = Color(0xFF1E3A8A),
    onPrimaryContainer = Color(0xFFDBEAFE),
    secondary = Color(0xFFCBD5E1),
    onSecondary = Color(0xFF111827),
    tertiary = Color(0xFF93C5FD),
    background = RuralRouteNightBackground,
    onBackground = RuralRouteNightText,
    surface = RuralRouteNightSurface,
    onSurface = RuralRouteNightText,
    surfaceVariant = Color(0xFF374151),
    onSurfaceVariant = Color(0xFFD1D5DB),
    outline = Color(0xFF6B7280)
)

private val LightColorScheme = lightColorScheme(
    primary = RuralRouteBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDBEAFE),
    onPrimaryContainer = Color(0xFF1E3A8A),
    secondary = Color(0xFF475569),
    onSecondary = Color.White,
    tertiary = RuralRouteBlueDark,
    background = RuralRouteDayBackground,
    onBackground = RuralRouteDayText,
    surface = RuralRouteDaySurface,
    onSurface = RuralRouteDayText,
    surfaceVariant = Color(0xFFE5E7EB),
    onSurfaceVariant = Color(0xFF4B5563),
    outline = Color(0xFF9CA3AF)
)

@Composable
fun RuralRouteTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    // Keep the visual identity consistent instead of Android dynamic colors.
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
