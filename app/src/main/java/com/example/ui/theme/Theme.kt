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

private val SumitLightColorScheme = lightColorScheme(
    primary = ForestDeep,
    onPrimary = CrispWhite,
    primaryContainer = MintContainer,
    onPrimaryContainer = ForestDark,
    secondary = EmeraldPrimary,
    onSecondary = CrispWhite,
    secondaryContainer = MintSoft,
    onSecondaryContainer = ForestDeep,
    tertiary = TealInfo,
    onTertiary = CrispWhite,
    tertiaryContainer = TealContainer,
    onTertiaryContainer = TealInfo,
    background = OffWhiteBg,
    onBackground = SlateInk,
    surface = CrispWhite,
    onSurface = SlateInk,
    surfaceVariant = SurfaceMuted,
    onSurfaceVariant = SlateMuted,
    outline = OutlineSubtle,
    outlineVariant = MintBorder,
    error = CrimsonDanger,
    onError = CrispWhite,
    errorContainer = CrimsonContainer,
    onErrorContainer = CrimsonDanger
)

private val SumitDarkColorScheme = darkColorScheme(
    primary = DarkMintPrimary,
    onPrimary = DarkOnPrimary,
    primaryContainer = DarkMintContainer,
    onPrimaryContainer = MintContainer,
    secondary = EmeraldBright,
    onSecondary = DarkOnPrimary,
    secondaryContainer = DarkForestSurfaceVariant,
    onSecondaryContainer = MintContainer,
    tertiary = TealContainer,
    onTertiary = TealInfo,
    background = DarkForestBg,
    onBackground = Color(0xFFECFDF5),
    surface = DarkForestSurface,
    onSurface = Color(0xFFECFDF5),
    surfaceVariant = DarkForestSurfaceVariant,
    onSurfaceVariant = Color(0xFFA7C4B3),
    outline = DarkOutline,
    error = Color(0xFFF87171),
    onError = Color(0xFF450A0A),
    errorContainer = Color(0xFF7F1D1D),
    onErrorContainer = Color(0xFFFEE2E2)
)

val SumitShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun SumitStoresTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) SumitDarkColorScheme else SumitLightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = SumitTypography,
        shapes = SumitShapes,
        content = content
    )
}
