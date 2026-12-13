package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val XLinkDarkColorScheme = darkColorScheme(
    primary = XboxNeon,
    onPrimary = ObsidianBg,
    primaryContainer = XboxEmerald,
    onPrimaryContainer = Color.White,
    secondary = GamePassTeal,
    onSecondary = ObsidianBg,
    secondaryContainer = CarbonHighlight,
    onSecondaryContainer = XboxMint,
    tertiary = GamePassGold,
    onTertiary = ObsidianBg,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = CarbonSurface,
    onSurface = TextPrimary,
    surfaceVariant = CarbonElevated,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = CarbonSurface,
    surfaceContainer = CarbonElevated,
    surfaceContainerHigh = CarbonHighlight,
    outline = CarbonBorder,
    outlineVariant = Color(0xFF202A23),
    error = AlertCrimson,
    onError = ObsidianBg
)

val XLinkShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun XLinkTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = XLinkDarkColorScheme,
        typography = XLinkTypography,
        shapes = XLinkShapes,
        content = content
    )
}
