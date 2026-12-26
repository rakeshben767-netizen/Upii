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

private val LightColors = lightColorScheme(
    primary = EmeraldPrimary,
    onPrimary = Color.White,
    primaryContainer = MintContainer,
    onPrimaryContainer = OnMintContainer,
    secondary = DeepEmerald,
    onSecondary = Color.White,
    secondaryContainer = TealContainer,
    onSecondaryContainer = DeepEmerald,
    tertiary = GoldPrimary,
    onTertiary = Color.White,
    tertiaryContainer = GoldSoft,
    onTertiaryContainer = OnGoldSoft,
    background = SurfaceIce,
    onBackground = SlateDark,
    surface = SurfaceWhite,
    onSurface = SlateDark,
    surfaceVariant = SurfaceContainerLowLight,
    onSurfaceVariant = SlateBody,
    surfaceContainerLowest = SurfaceWhite,
    surfaceContainerLow = SurfaceContainerLowLight,
    surfaceContainer = SurfaceContainerLowLight,
    surfaceContainerHigh = SurfaceContainerHighLight,
    outline = OutlineLight,
    outlineVariant = SurfaceContainerHighLight,
    error = ErrorCrimson,
    onError = Color.White,
    errorContainer = ErrorContainer,
    onErrorContainer = OnErrorContainer,
)

private val DarkColors = darkColorScheme(
    primary = EmeraldGlow,
    onPrimary = DeepEmerald,
    primaryContainer = DeepEmerald,
    onPrimaryContainer = MintContainer,
    secondary = TealAccent,
    onSecondary = Color.White,
    secondaryContainer = DarkSurfaceVariant,
    onSecondaryContainer = MintContainer,
    tertiary = GoldBright,
    onTertiary = OnGoldSoft,
    tertiaryContainer = Color(0xFF451A03),
    onTertiaryContainer = GoldSoft,
    background = DarkBg,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnMuted,
    surfaceContainerLowest = DarkBg,
    surfaceContainerLow = DarkSurface,
    surfaceContainer = DarkSurface,
    surfaceContainerHigh = DarkSurfaceHigh,
    outline = DarkOutline,
    outlineVariant = DarkSurfaceVariant,
    error = Color(0xFFF87171),
    onError = OnErrorContainer,
    errorContainer = Color(0xFF450A0A),
    onErrorContainer = ErrorContainer,
)

val PayLiteShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun PayLiteTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = AppTypography,
        shapes = PayLiteShapes,
        content = content
    )
}
