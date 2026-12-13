package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LightColorScheme = lightColorScheme(
    primary = MatteBlack,
    onPrimary = PureWhite,
    primaryContainer = SoftPillGray,
    onPrimaryContainer = MatteBlack,
    secondary = OceanBlueTop,
    onSecondary = PureWhite,
    secondaryContainer = Color(0xFFE6F2FA),
    onSecondaryContainer = OceanBlueBottom,
    tertiary = EmeraldReady,
    onTertiary = PureWhite,
    background = PureWhite,
    onBackground = MatteBlack,
    surface = PureWhite,
    onSurface = MatteBlack,
    surfaceVariant = SoftPillGray,
    onSurfaceVariant = MutedGrayText,
    surfaceContainerLowest = PureWhite,
    surfaceContainerLow = SoftGrayBg,
    surfaceContainer = SoftPillGray,
    surfaceContainerHigh = Color(0xFFECECEE),
    surfaceContainerHighest = Color(0xFFE2E2E6),
    outline = SoftBorderGray,
    outlineVariant = Color(0xFFEDEDEF),
    error = CrimsonError,
    onError = PureWhite
)

private val DarkColorScheme = darkColorScheme(
    primary = PureWhite,
    onPrimary = MatteBlack,
    primaryContainer = DarkSurfaceSubtle,
    onPrimaryContainer = DarkTextPrimary,
    secondary = Color(0xFF3898EC),
    onSecondary = DarkBg,
    secondaryContainer = Color(0xFF102A43),
    onSecondaryContainer = Color(0xFFD9EEFF),
    tertiary = Color(0xFF34D399),
    onTertiary = DarkBg,
    background = DarkBg,
    onBackground = DarkTextPrimary,
    surface = DarkSurface,
    onSurface = DarkTextPrimary,
    surfaceVariant = DarkSurfaceSubtle,
    onSurfaceVariant = DarkTextMuted,
    surfaceContainerLowest = DarkBg,
    surfaceContainerLow = DarkSurface,
    surfaceContainer = DarkSurfaceSubtle,
    surfaceContainerHigh = Color(0xFF2E2E32),
    surfaceContainerHighest = Color(0xFF38383D),
    outline = DarkBorder,
    outlineVariant = Color(0xFF26262A),
    error = Color(0xFFF87171),
    onError = Color(0xFF3B0808)
)

val Web2ApkShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun Web2ApkTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    // Clean airy pure-white default matching the user's reference aesthetic
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = Web2ApkShapes,
        content = content
    )
}
