package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val ZingDarkColorScheme = darkColorScheme(
    primary = VioletBright,
    onPrimary = TextWhite,
    primaryContainer = IndigoDeep,
    onPrimaryContainer = TextWhite,
    secondary = CyanAccent,
    onSecondary = ObsidianBlack,
    secondaryContainer = CardElevated,
    onSecondaryContainer = TextWhite,
    tertiary = GoldHdLight,
    onTertiary = GoldInk,
    background = ObsidianBase,
    onBackground = TextWhite,
    surface = MidnightTop,
    onSurface = TextWhite,
    surfaceVariant = CardSlate,
    onSurfaceVariant = TextSlate,
    surfaceContainerLowest = ObsidianBlack,
    surfaceContainerLow = CardDark,
    surfaceContainer = CardSlate,
    surfaceContainerHigh = CardElevated,
    outline = SubtleStroke,
    outlineVariant = VioletStroke,
    error = ErrorCoral,
    onError = ObsidianBlack
)

val ZingShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun ZingPlayerTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = ZingDarkColorScheme,
        typography = ZingTypography,
        shapes = ZingShapes,
        content = content
    )
}
