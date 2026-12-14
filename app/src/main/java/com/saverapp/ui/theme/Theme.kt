package com.saverapp.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val BrandRed = Color(0xFFE53935)
private val BrandRedLight = Color(0xFFFF6F60)
private val BrandRedContainerLight = Color(0xFFFFDAD6)
private val BrandRedContainerDark = Color(0xFF5D1313)

private val DarkColors = darkColorScheme(
    primary = BrandRedLight,
    onPrimary = Color(0xFF2B0000),
    primaryContainer = BrandRedContainerDark,
    onPrimaryContainer = Color(0xFFFFDAD6),
    secondary = Color(0xFFE7BDB8),
    onSecondary = Color(0xFF442926),
    secondaryContainer = Color(0xFF3A2524),
    onSecondaryContainer = Color(0xFFFFDAD6),
    background = Color(0xFF121214),
    onBackground = Color(0xFFECECED),
    surface = Color(0xFF19191D),
    onSurface = Color(0xFFECECED),
    surfaceVariant = Color(0xFF242429),
    onSurfaceVariant = Color(0xFFB8B8C0),
    outline = Color(0xFF3B3B44),
    error = Color(0xFFFFB4AB),
    errorContainer = Color(0xFF690005),
)

private val LightColors = lightColorScheme(
    primary = BrandRed,
    onPrimary = Color.White,
    primaryContainer = BrandRedContainerLight,
    onPrimaryContainer = Color(0xFF410002),
    secondary = Color(0xFF775652),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFDAD6),
    onSecondaryContainer = Color(0xFF2C1513),
    background = Color(0xFFF7F7F9),
    onBackground = Color(0xFF1A1A1E),
    surface = Color.White,
    onSurface = Color(0xFF1A1A1E),
    surfaceVariant = Color(0xFFEEEEF2),
    onSurfaceVariant = Color(0xFF5A5A64),
    outline = Color(0xFFD0D0DA),
)

@Composable
fun SaverAppTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colors = if (darkTheme) DarkColors else LightColors
    MaterialTheme(
        colorScheme = colors,
        content = content,
    )
}
