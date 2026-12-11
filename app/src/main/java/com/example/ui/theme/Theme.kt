package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val DarkColorScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = Color(0xFF001F26),
    primaryContainer = DeepTealContainer,
    onPrimaryContainer = ElectricCyan,
    secondary = MintEmerald,
    onSecondary = Color(0xFF002114),
    tertiary = CoralAmber,
    onTertiary = Color.White,
    background = ObsidianBg,
    onBackground = TextPrimaryDark,
    surface = ObsidianSurface,
    onSurface = TextPrimaryDark,
    surfaceVariant = ObsidianSurfaceElevated,
    onSurfaceVariant = TextSecondaryDark,
    outline = ObsidianOutline,
    error = Color(0xFFFF5A5F),
    onError = Color.White
)

private val LightColorScheme = lightColorScheme(
    primary = DeepCyanPrimary,
    onPrimary = Color.White,
    primaryContainer = SoftCyanContainer,
    onPrimaryContainer = Color(0xFF00272E),
    secondary = Color(0xFF059669),
    onSecondary = Color.White,
    tertiary = CoralAmber,
    onTertiary = Color.White,
    background = CrispLightBg,
    onBackground = TextPrimaryLight,
    surface = CrispLightSurface,
    onSurface = TextPrimaryLight,
    surfaceVariant = CrispLightSurfaceVariant,
    onSurfaceVariant = TextSecondaryLight,
    outline = CrispLightOutline,
    error = Color(0xFFDC2626),
    onError = Color.White
)

@Composable
fun LiteFetchTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        content = content
    )
}
