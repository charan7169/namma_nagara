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

private val LightCivicScheme = lightColorScheme(
    primary = CivicEmerald,
    onPrimary = Color.White,
    primaryContainer = CivicEmeraldContainer,
    onPrimaryContainer = CivicOnEmeraldContainer,
    secondary = MarigoldAmber,
    onSecondary = Color.White,
    secondaryContainer = MarigoldContainer,
    onSecondaryContainer = MarigoldOnContainer,
    tertiary = CivicTealSlate,
    onTertiary = Color.White,
    tertiaryContainer = CivicTealContainer,
    onTertiaryContainer = CivicOnTealContainer,
    background = AlabasterBackground,
    onBackground = InkCharcoal,
    surface = CrispWhiteSurface,
    onSurface = InkCharcoal,
    surfaceVariant = SoftLeafSurfaceVariant,
    onSurfaceVariant = MutedSlateText,
    outline = OrganicOutline,
    outlineVariant = SubtleDivider,
    error = StatusDanger,
    onError = Color.White,
    errorContainer = StatusDangerContainer,
    onErrorContainer = Color(0xFF7F1D1D)
)

private val DarkCivicScheme = darkColorScheme(
    primary = DarkEmeraldPrimary,
    onPrimary = DarkOnEmerald,
    primaryContainer = DarkEmeraldContainer,
    onPrimaryContainer = CivicEmeraldContainer,
    secondary = DarkMarigold,
    onSecondary = MarigoldOnContainer,
    secondaryContainer = Color(0xFF78350F),
    onSecondaryContainer = MarigoldContainer,
    tertiary = Color(0xFF67E8F9),
    onTertiary = CivicOnTealContainer,
    background = DarkCanopyBackground,
    onBackground = DarkTextPrimary,
    surface = DarkSurface,
    onSurface = DarkTextPrimary,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkTextSecondary,
    outline = DarkOutline,
    outlineVariant = Color(0xFF1F312B),
    error = Color(0xFFF87171),
    onError = Color(0xFF450A0A),
    errorContainer = Color(0xFF7F1D1D),
    onErrorContainer = StatusDangerContainer
)

val CivicShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun NammaNagaraTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkCivicScheme else LightCivicScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = CivicShapes,
        content = content
    )
}
