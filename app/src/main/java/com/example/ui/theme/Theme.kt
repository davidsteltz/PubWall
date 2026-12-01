package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val EtchLightColorScheme = lightColorScheme(
    primary = TerracottaPrimary,
    onPrimary = Color.White,
    primaryContainer = TerracottaContainer,
    onPrimaryContainer = OnTerracottaContainer,
    secondary = OchreGold,
    onSecondary = Color.White,
    secondaryContainer = OchreContainer,
    onSecondaryContainer = OnOchreContainer,
    tertiary = SageSync,
    onTertiary = Color.White,
    tertiaryContainer = SageContainer,
    onTertiaryContainer = OnSageContainer,
    background = LimestoneCanvas,
    onBackground = EspressoInk,
    surface = LimestonePaperLight,
    onSurface = EspressoInk,
    surfaceVariant = LimestoneSurface,
    onSurfaceVariant = WarmStoneText,
    outline = LimestoneBorder,
    outlineVariant = LimestoneGridMinor,
    error = AlertCrimson,
    onError = Color.White,
    errorContainer = AlertContainer,
    onErrorContainer = OnAlertContainer
)

private val EtchDarkColorScheme = darkColorScheme(
    primary = TerracottaLight,
    onPrimary = EspressoInk,
    primaryContainer = Color(0xFF5D2114),
    onPrimaryContainer = TerracottaContainer,
    secondary = OchreGold,
    onSecondary = EspressoInk,
    secondaryContainer = Color(0xFF4A340C),
    onSecondaryContainer = OchreContainer,
    tertiary = Color(0xFF7CB29C),
    onTertiary = EspressoInk,
    tertiaryContainer = Color(0xFF1F3E33),
    onTertiaryContainer = SageContainer,
    background = DarkWallBg,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    outline = DarkOutline,
    outlineVariant = Color(0xFF38322C)
)

private val EtchWallShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun EtchWallTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) EtchDarkColorScheme else EtchLightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = EtchWallTypography,
        shapes = EtchWallShapes,
        content = content
    )
}
