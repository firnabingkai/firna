package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

@Immutable
data class AutoposColors(
    val shopeeOrange: Color,
    val shopeeOrangeBright: Color,
    val darkOrangeText: Color,
    val softOrangeChipBg: Color,
    val softOrangeChipText: Color,
    val subtleDivider: Color,
    val successText: Color,
    val successBg: Color,
    val warningText: Color,
    val warningBg: Color,
    val errorText: Color
)

val LocalAutoposColors = staticCompositionLocalOf {
    AutoposColors(
        shopeeOrange = ShopeeOrange,
        shopeeOrangeBright = ShopeeOrangeBright,
        darkOrangeText = ShopeeOrangeDarkText,
        softOrangeChipBg = ShopeeOrangeSoftLight,
        softOrangeChipText = ShopeeOrangeDarkText,
        subtleDivider = LightOutline,
        successText = Color(0xFF065F46),
        successBg = EmeraldContainer,
        warningText = Color(0xFF92400E),
        warningBg = AmberContainer,
        errorText = CoralError
    )
}

private val LightColors = lightColorScheme(
    primary = ShopeeOrange,
    onPrimary = Color.White,
    primaryContainer = ShopeeOrangeSoftLight,
    onPrimaryContainer = ShopeeOrangeDarkText,
    secondary = ShopeeOrangeBright,
    onSecondary = Color.White,
    secondaryContainer = ShopeeOrangeSoftLight,
    onSecondaryContainer = ShopeeOrangeDarkText,
    tertiary = ShopeeOrangeDarkText,
    onTertiary = Color.White,
    tertiaryContainer = ShopeeOrangeSoftLight,
    onTertiaryContainer = ShopeeOrangeDarkText,
    background = LightBackground,
    onBackground = LightOnBackground,
    surface = LightSurface,
    onSurface = LightOnSurfaceVariant,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    outline = LightOutline,
    outlineVariant = LightOutline,
    error = CoralError,
    onError = Color.White,
    errorContainer = CoralContainer,
    onErrorContainer = Color(0xFF7F1D1D)
).copy(
    onSurface = LightOnBackground
)

private val DarkColors = darkColorScheme(
    primary = ShopeeOrange,
    onPrimary = Color.White,
    primaryContainer = ShopeeOrangeSoftDark,
    onPrimaryContainer = ShopeeOrangeChipTextDark,
    secondary = ShopeeOrangeBright,
    onSecondary = Color.White,
    secondaryContainer = ShopeeOrangeSoftDark,
    onSecondaryContainer = ShopeeOrangeChipTextDark,
    tertiary = ShopeeOrangeDarkModeText,
    onTertiary = Color.Black,
    tertiaryContainer = ShopeeOrangeSoftDark,
    onTertiaryContainer = ShopeeOrangeChipTextDark,
    background = DarkBackground,
    onBackground = DarkOnBackground,
    surface = DarkSurface,
    onSurface = DarkOnBackground,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    outline = DarkOutline,
    outlineVariant = DarkOutline,
    error = Color(0xFFF87171),
    onError = Color(0xFF450A0A),
    errorContainer = CoralContainerDark,
    onErrorContainer = Color(0xFFFEE2E2)
)

@Composable
fun TapFlowTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColors
        else -> LightColors
    }

    val autoposColors = if (darkTheme) {
        AutoposColors(
            shopeeOrange = ShopeeOrange,
            shopeeOrangeBright = ShopeeOrangeBright,
            darkOrangeText = ShopeeOrangeDarkModeText,
            softOrangeChipBg = ShopeeOrangeSoftDark,
            softOrangeChipText = ShopeeOrangeChipTextDark,
            subtleDivider = DarkOutline,
            successText = Color(0xFF6EE7B7),
            successBg = EmeraldContainerDark,
            warningText = Color(0xFFFCD34D),
            warningBg = AmberContainerDark,
            errorText = Color(0xFFFCA5A5)
        )
    } else {
        AutoposColors(
            shopeeOrange = ShopeeOrange,
            shopeeOrangeBright = ShopeeOrangeBright,
            darkOrangeText = ShopeeOrangeDarkText,
            softOrangeChipBg = ShopeeOrangeSoftLight,
            softOrangeChipText = ShopeeOrangeDarkText,
            subtleDivider = LightOutline,
            successText = Color(0xFF065F46),
            successBg = EmeraldContainer,
            warningText = Color(0xFF92400E),
            warningBg = AmberContainer,
            errorText = CoralError
        )
    }

    CompositionLocalProvider(LocalAutoposColors provides autoposColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = TapFlowTypography,
            content = content
        )
    }
}
