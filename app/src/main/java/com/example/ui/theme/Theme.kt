package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val NepalDarkColorScheme = darkColorScheme(
    primary = SaffronGold,
    onPrimary = InkDark,
    primaryContainer = Color(0xFF473008),
    onPrimaryContainer = SaffronGoldLight,
    secondary = NepalCrimson,
    onSecondary = MistWhite,
    secondaryContainer = Color(0xFF4C0F18),
    onSecondaryContainer = MistWhite,
    tertiary = PineEmerald,
    onTertiary = InkDark,
    background = HimalayaObsidian,
    onBackground = MistWhite,
    surface = HimalayaSurface,
    onSurface = MistWhite,
    surfaceVariant = HimalayaSurfaceVariant,
    onSurfaceVariant = MistMuted,
    outline = HimalayaCardBorder,
)

private val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
)

@Composable
fun NepalHillDriveTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = NepalDarkColorScheme,
        typography = AppTypography,
        shapes = AppShapes,
        content = content,
    )
}
