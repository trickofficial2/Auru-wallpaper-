package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val PixelleLightColorScheme = lightColorScheme(
    primary = PixelleInkLight,
    onPrimary = Color.White,
    primaryContainer = LightSubtle,
    onPrimaryContainer = PixelleInkLight,
    secondary = PixelleAccent,
    onSecondary = Color.White,
    secondaryContainer = PixelleAccentSoft,
    onSecondaryContainer = PixelleAccent,
    tertiary = PixelleHeart,
    onTertiary = Color.White,
    tertiaryContainer = PixelleHeartSoft,
    onTertiaryContainer = PixelleHeart,
    background = LightPage,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightSubtle,
    onSurfaceVariant = LightTextSecondary,
    outline = LightBorder,
    outlineVariant = Color(0xFFECEEF2)
)

private val PixelleDarkColorScheme = darkColorScheme(
    primary = PixelleInkDark,
    onPrimary = Color(0xFF09090B),
    primaryContainer = DarkSubtle,
    onPrimaryContainer = PixelleInkDark,
    secondary = PixelleAccentDark,
    onSecondary = Color(0xFF042F2E),
    secondaryContainer = PixelleAccentSoftDark,
    onSecondaryContainer = Color(0xFF99F6E4),
    tertiary = PixelleHeartDark,
    onTertiary = Color(0xFF450A0A),
    tertiaryContainer = PixelleHeartSoftDark,
    onTertiaryContainer = Color(0xFFFECACA),
    background = DarkPage,
    onBackground = DarkTextPrimary,
    surface = DarkSurface,
    onSurface = DarkTextPrimary,
    surfaceVariant = DarkSubtle,
    onSurfaceVariant = DarkTextSecondary,
    outline = DarkBorder,
    outlineVariant = Color(0xFF1F2228)
)

val PixelleShapes = Shapes(
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(10.dp),
    large = RoundedCornerShape(12.dp),
    extraLarge = RoundedCornerShape(16.dp)
)

@Composable
fun AuraWallsTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) PixelleDarkColorScheme else PixelleLightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = PixelleTypography,
        shapes = PixelleShapes,
        content = content
    )
}
