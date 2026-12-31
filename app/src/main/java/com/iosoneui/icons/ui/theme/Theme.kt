package com.iosoneui.icons.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = Color(0xFF3D63DD),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCE4FF),
    onPrimaryContainer = Color(0xFF10235A),
    secondary = Color(0xFF5A6478),
    secondaryContainer = Color(0xFFDDE3F2),
    background = Color(0xFFF5F6FA),
    onBackground = Color(0xFF171A21),
    surface = Color.White,
    onSurface = Color(0xFF171A21),
    surfaceVariant = Color(0xFFE9ECF4),
    onSurfaceVariant = Color(0xFF454B59),
    outline = Color(0xFFB4BAC9)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFAFC4FF),
    onPrimary = Color(0xFF13275F),
    primaryContainer = Color(0xFF2A3F7E),
    onPrimaryContainer = Color(0xFFDCE4FF),
    secondary = Color(0xFFBEC6DA),
    secondaryContainer = Color(0xFF3B4254),
    background = Color(0xFF0E1015),
    onBackground = Color(0xFFE6E8EF),
    surface = Color(0xFF171A21),
    onSurface = Color(0xFFE6E8EF),
    surfaceVariant = Color(0xFF252A35),
    onSurfaceVariant = Color(0xFFC2C7D6),
    outline = Color(0xFF4A5162)
)

@Composable
fun IosOneUiIconsTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content
    )
}
