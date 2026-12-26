package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val ColorCompatSoft = androidx.compose.ui.graphics.Color(0xFFF6F1E9)

private val DecoyColorScheme = lightColorScheme(
    primary = TerracottaPrimary,
    onPrimary = PurePaper,
    primaryContainer = TerracottaSoft,
    onPrimaryContainer = TerracottaDark,
    secondary = BotanicalSage,
    onSecondary = PurePaper,
    secondaryContainer = SageSoft,
    onSecondaryContainer = BotanicalSage,
    tertiary = AmberHighlight,
    onTertiary = EspressoInk,
    background = WarmIvory,
    onBackground = EspressoInk,
    surface = WarmIvory,
    onSurface = EspressoInk,
    surfaceVariant = SoftLinen,
    onSurfaceVariant = MutedSepia,
    surfaceContainerLowest = PurePaper,
    surfaceContainerLow = ColorCompatSoft,
    surfaceContainer = SoftLinen,
    outline = WarmDivider,
    outlineVariant = WarmDivider
)

private val VaultColorScheme = darkColorScheme(
    primary = VaultMint,
    onPrimary = VaultBg,
    primaryContainer = VaultMintContainer,
    onPrimaryContainer = VaultMint,
    secondary = VaultReadBlue,
    onSecondary = VaultBg,
    tertiary = VaultWarning,
    onTertiary = VaultBg,
    error = VaultUnreadRed,
    onError = VaultUnreadOnRed,
    background = VaultBg,
    onBackground = VaultTextPrimary,
    surface = VaultSurface,
    onSurface = VaultTextPrimary,
    surfaceVariant = VaultSurfaceElevated,
    onSurfaceVariant = VaultTextSecondary,
    surfaceContainerLowest = VaultBg,
    surfaceContainerLow = VaultSurface,
    surfaceContainer = VaultSurfaceElevated,
    outline = VaultDivider,
    outlineVariant = VaultDivider
)

val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

@Composable
fun DatoDiaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DecoyColorScheme,
        typography = DatoDiaTypography,
        shapes = AppShapes,
        content = content
    )
}

@Composable
fun VaultTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = VaultColorScheme,
        typography = DatoDiaTypography,
        shapes = AppShapes,
        content = content
    )
}
