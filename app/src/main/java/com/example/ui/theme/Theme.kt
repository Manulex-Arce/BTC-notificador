package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class MarketColors(
    val bull: Color,
    val bear: Color,
    val bullText: Color,
    val bearText: Color,
    val btcAccent: Color,
    val onBtcAccent: Color
)

val LocalMarketColors = staticCompositionLocalOf {
    MarketColors(
        bull = BullGreen,
        bear = BearRed,
        bullText = BullGreenLight,
        bearText = ErrorSoft,
        btcAccent = BitcoinOrange,
        onBtcAccent = OnBitcoinOrange
    )
}

private val AmoledDarkColorScheme = darkColorScheme(
    primary = PrimaryAmber,
    onPrimary = OnPrimaryDark,
    primaryContainer = BitcoinOrange,
    onPrimaryContainer = OnBitcoinOrange,
    secondary = BullGreenLight,
    onSecondary = OnSecondaryDark,
    secondaryContainer = BullGreen,
    onSecondaryContainer = OnBullGreen,
    tertiary = TertiarySky,
    onTertiary = OnTertiaryDark,
    error = ErrorSoft,
    onError = OnErrorDark,
    errorContainer = ErrorContainerDark,
    onErrorContainer = OnErrorContainerDark,
    background = SurfaceAmoled,
    onBackground = OnSurfaceDark,
    surface = SurfaceAmoled,
    onSurface = OnSurfaceDark,
    surfaceVariant = SurfaceContainerHigh,
    onSurfaceVariant = OnSurfaceVariantDark,
    surfaceContainerLowest = SurfaceContainerLowest,
    surfaceContainerLow = SurfaceContainerLow,
    surfaceContainer = SurfaceContainer,
    surfaceContainerHigh = SurfaceContainerHigh,
    surfaceContainerHighest = SurfaceContainerHighest,
    outline = OutlineDark,
    outlineVariant = OutlineVariantDark
)

private val CleanLightColorScheme = lightColorScheme(
    primary = BitcoinOrange,
    onPrimary = OnBitcoinOrange,
    primaryContainer = BitcoinOrange,
    onPrimaryContainer = OnBitcoinOrange,
    secondary = BullGreenOnLight,
    onSecondary = Color.White,
    secondaryContainer = BullGreen,
    onSecondaryContainer = OnBullGreen,
    tertiary = OnTertiaryDark,
    onTertiary = Color.White,
    error = BearRedOnLight,
    onError = Color.White,
    errorContainer = OnErrorContainerDark,
    onErrorContainer = OnErrorDark,
    background = SurfaceLight,
    onBackground = OnSurfaceLight,
    surface = SurfaceLight,
    onSurface = OnSurfaceLight,
    surfaceVariant = SurfaceContainerHighLight,
    onSurfaceVariant = OnSurfaceVariantLight,
    surfaceContainerLowest = SurfaceContainerLowestLight,
    surfaceContainerLow = SurfaceContainerLowLight,
    surfaceContainer = SurfaceContainerLight,
    surfaceContainerHigh = SurfaceContainerHighLight,
    surfaceContainerHighest = SurfaceContainerHighestLight,
    outline = OutlineLight,
    outlineVariant = OutlineVariantLight
)

val BtcRadarShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun BtcRadarTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) AmoledDarkColorScheme else CleanLightColorScheme
    val marketColors = if (darkTheme) {
        MarketColors(
            bull = BullGreen,
            bear = BearRed,
            bullText = BullGreenLight,
            bearText = ErrorSoft,
            btcAccent = BitcoinOrange,
            onBtcAccent = OnBitcoinOrange
        )
    } else {
        MarketColors(
            bull = BullGreen,
            bear = BearRedOnLight,
            bullText = BullGreenOnLight,
            bearText = BearRedOnLight,
            btcAccent = BitcoinOrange,
            onBtcAccent = OnBitcoinOrange
        )
    }

    CompositionLocalProvider(LocalMarketColors provides marketColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = BtcRadarTypography,
            shapes = BtcRadarShapes,
            content = content
        )
    }
}
