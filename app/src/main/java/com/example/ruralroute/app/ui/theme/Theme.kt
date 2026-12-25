package com.example.ruralroute.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

// Route-planner palette inspired by the clean Spoke map UI.
// White by day; near-black surfaces at night, with a clear blue route accent.
private val DarkColorScheme = darkColorScheme(
    primary = androidx.compose.ui.graphics.Color(0xFF4D9CFF),
    onPrimary = androidx.compose.ui.graphics.Color(0xFF001B35),
    primaryContainer = androidx.compose.ui.graphics.Color(0xFF174A82),
    onPrimaryContainer = androidx.compose.ui.graphics.Color(0xFFD8E9FF),
    secondary = androidx.compose.ui.graphics.Color(0xFFB8C7D9),
    onSecondary = androidx.compose.ui.graphics.Color(0xFF1B2733),
    secondaryContainer = androidx.compose.ui.graphics.Color(0xFF293746),
    onSecondaryContainer = androidx.compose.ui.graphics.Color(0xFFDCE6F1),
    tertiary = androidx.compose.ui.graphics.Color(0xFF83C9C1),
    background = androidx.compose.ui.graphics.Color(0xFF090B0E),
    onBackground = androidx.compose.ui.graphics.Color(0xFFE7EAF0),
    surface = androidx.compose.ui.graphics.Color(0xFF111418),
    onSurface = androidx.compose.ui.graphics.Color(0xFFE7EAF0),
    surfaceVariant = androidx.compose.ui.graphics.Color(0xFF252A30),
    onSurfaceVariant = androidx.compose.ui.graphics.Color(0xFFB8C0CA),
    outline = androidx.compose.ui.graphics.Color(0xFF454D57),
    error = androidx.compose.ui.graphics.Color(0xFFFF6B6B),
    errorContainer = androidx.compose.ui.graphics.Color(0xFF5A2428),
    onErrorContainer = androidx.compose.ui.graphics.Color(0xFFFFDADB)
)

private val LightColorScheme = lightColorScheme(
    primary = androidx.compose.ui.graphics.Color(0xFF1769D2),
    onPrimary = androidx.compose.ui.graphics.Color(0xFFFFFFFF),
    primaryContainer = androidx.compose.ui.graphics.Color(0xFFDCEAFF),
    onPrimaryContainer = androidx.compose.ui.graphics.Color(0xFF092F63),
    secondary = androidx.compose.ui.graphics.Color(0xFF526477),
    onSecondary = androidx.compose.ui.graphics.Color(0xFFFFFFFF),
    secondaryContainer = androidx.compose.ui.graphics.Color(0xFFE6EDF5),
    onSecondaryContainer = androidx.compose.ui.graphics.Color(0xFF172635),
    tertiary = androidx.compose.ui.graphics.Color(0xFF087F77),
    background = androidx.compose.ui.graphics.Color(0xFFF7F9FC),
    onBackground = androidx.compose.ui.graphics.Color(0xFF161B22),
    surface = androidx.compose.ui.graphics.Color(0xFFFFFFFF),
    onSurface = androidx.compose.ui.graphics.Color(0xFF161B22),
    surfaceVariant = androidx.compose.ui.graphics.Color(0xFFEEF2F7),
    onSurfaceVariant = androidx.compose.ui.graphics.Color(0xFF4B5664),
    outline = androidx.compose.ui.graphics.Color(0xFFD1D9E2),
    error = androidx.compose.ui.graphics.Color(0xFFBA1A1A),
    errorContainer = androidx.compose.ui.graphics.Color(0xFFFFE3E1),
    onErrorContainer = androidx.compose.ui.graphics.Color(0xFF410002)
)

@Composable
fun RuralRouteTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    // Keep the map-planner palette consistent rather than adopting OEM dynamic colors.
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
