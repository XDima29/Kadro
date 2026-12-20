package com.kadro.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.kadro.model.AccentPalette
import com.kadro.model.AppAppearance
import com.kadro.model.ThemeMode

private data class AccentTokens(
    val lightPrimary: Color,
    val lightOnPrimary: Color,
    val lightPrimaryContainer: Color,
    val lightOnPrimaryContainer: Color,
    val darkPrimary: Color,
    val darkOnPrimary: Color,
    val darkPrimaryContainer: Color,
    val darkOnPrimaryContainer: Color,
)

private fun tokensFor(palette: AccentPalette): AccentTokens = when (palette) {
    AccentPalette.CRIMSON -> AccentTokens(
        lightPrimary = Color(0xFFE53935),
        lightOnPrimary = Color.White,
        lightPrimaryContainer = Color(0xFFFFDAD6),
        lightOnPrimaryContainer = Color(0xFF410002),
        darkPrimary = Color(0xFFFF6F60),
        darkOnPrimary = Color(0xFF2B0000),
        darkPrimaryContainer = Color(0xFF5D1313),
        darkOnPrimaryContainer = Color(0xFFFFDAD6),
    )
    AccentPalette.OCEAN -> AccentTokens(
        lightPrimary = Color(0xFF1565C0),
        lightOnPrimary = Color.White,
        lightPrimaryContainer = Color(0xFFD6E4FF),
        lightOnPrimaryContainer = Color(0xFF001B3E),
        darkPrimary = Color(0xFF64B5F6),
        darkOnPrimary = Color(0xFF00264D),
        darkPrimaryContainer = Color(0xFF0D3B66),
        darkOnPrimaryContainer = Color(0xFFD6E4FF),
    )
    AccentPalette.EMERALD -> AccentTokens(
        lightPrimary = Color(0xFF059669),
        lightOnPrimary = Color.White,
        lightPrimaryContainer = Color(0xFFD1FAE5),
        lightOnPrimaryContainer = Color(0xFF022C22),
        darkPrimary = Color(0xFF34D399),
        darkOnPrimary = Color(0xFF003323),
        darkPrimaryContainer = Color(0xFF064E3B),
        darkOnPrimaryContainer = Color(0xFFD1FAE5),
    )
    AccentPalette.AMETHYST -> AccentTokens(
        lightPrimary = Color(0xFF7C3AED),
        lightOnPrimary = Color.White,
        lightPrimaryContainer = Color(0xFFEDE9FE),
        lightOnPrimaryContainer = Color(0xFF2E1065),
        darkPrimary = Color(0xFFB794F6),
        darkOnPrimary = Color(0xFF260A54),
        darkPrimaryContainer = Color(0xFF4C1D95),
        darkOnPrimaryContainer = Color(0xFFEDE9FE),
    )
    AccentPalette.SUNSET -> AccentTokens(
        lightPrimary = Color(0xFFD97706),
        lightOnPrimary = Color.White,
        lightPrimaryContainer = Color(0xFFFEF3C7),
        lightOnPrimaryContainer = Color(0xFF451A03),
        darkPrimary = Color(0xFFFBBF24),
        darkOnPrimary = Color(0xFF3B1A00),
        darkPrimaryContainer = Color(0xFF633603),
        darkOnPrimaryContainer = Color(0xFFFEF3C7),
    )
    AccentPalette.MONOCHROME -> AccentTokens(
        lightPrimary = Color(0xFF18181B),
        lightOnPrimary = Color.White,
        lightPrimaryContainer = Color(0xFFE4E4E7),
        lightOnPrimaryContainer = Color(0xFF18181B),
        darkPrimary = Color(0xFFF4F4F5),
        darkOnPrimary = Color(0xFF111114),
        darkPrimaryContainer = Color(0xFF2E2E35),
        darkOnPrimaryContainer = Color(0xFFF4F4F5),
    )
}

@Composable
fun isAppearanceDark(appearance: AppAppearance): Boolean {
    return when (appearance.themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK, ThemeMode.AMOLED -> true
    }
}

private fun ColorScheme.withAmoledSurfaces(): ColorScheme = copy(
    background = Color(0xFF000000),
    surface = Color(0xFF0B0B0E),
    surfaceVariant = Color(0xFF16161C),
    surfaceContainerLowest = Color(0xFF000000),
    surfaceContainerLow = Color(0xFF0A0A0D),
    surfaceContainer = Color(0xFF111116),
    surfaceContainerHigh = Color(0xFF18181F),
    surfaceContainerHighest = Color(0xFF202029),
    outline = Color(0xFF2D2D38),
)

@Composable
fun KadroTheme(
    appearance: AppAppearance = AppAppearance(),
    content: @Composable () -> Unit,
) {
    val isDark = isAppearanceDark(appearance)
    val isAmoled = appearance.themeMode == ThemeMode.AMOLED
    val context = LocalContext.current

    val baseScheme: ColorScheme = if (
        appearance.useDynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    ) {
        if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else {
        val tokens = tokensFor(appearance.accentPalette)
        if (isDark) {
            darkColorScheme(
                primary = tokens.darkPrimary,
                onPrimary = tokens.darkOnPrimary,
                primaryContainer = tokens.darkPrimaryContainer,
                onPrimaryContainer = tokens.darkOnPrimaryContainer,
                secondary = tokens.darkPrimary.copy(alpha = 0.85f),
                onSecondary = tokens.darkOnPrimary,
                secondaryContainer = Color(0xFF272730),
                onSecondaryContainer = Color(0xFFEAEAF2),
                background = Color(0xFF101014),
                onBackground = Color(0xFFEEEEF3),
                surface = Color(0xFF17171D),
                onSurface = Color(0xFFEEEEF3),
                surfaceVariant = Color(0xFF23232C),
                onSurfaceVariant = Color(0xFFB4B4C2),
                outline = Color(0xFF393947),
                error = Color(0xFFFFB4AB),
                errorContainer = Color(0xFF690005),
            )
        } else {
            lightColorScheme(
                primary = tokens.lightPrimary,
                onPrimary = tokens.lightOnPrimary,
                primaryContainer = tokens.lightPrimaryContainer,
                onPrimaryContainer = tokens.lightOnPrimaryContainer,
                secondary = tokens.lightPrimary.copy(alpha = 0.8f),
                onSecondary = tokens.lightOnPrimary,
                secondaryContainer = tokens.lightPrimaryContainer.copy(alpha = 0.7f),
                onSecondaryContainer = tokens.lightOnPrimaryContainer,
                background = Color(0xFFF6F6FA),
                onBackground = Color(0xFF18181D),
                surface = Color.White,
                onSurface = Color(0xFF18181D),
                surfaceVariant = Color(0xFFECECF2),
                onSurfaceVariant = Color(0xFF565666),
                outline = Color(0xFFCECEDB),
            )
        }
    }

    val finalScheme = if (isAmoled) baseScheme.withAmoledSurfaces() else baseScheme

    MaterialTheme(
        colorScheme = finalScheme,
        content = content,
    )
}
