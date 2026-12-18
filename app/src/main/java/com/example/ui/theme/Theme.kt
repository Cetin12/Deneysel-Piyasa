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
data class FinanceColors(
    val bullish: Color,
    val bullishContainer: Color,
    val bearish: Color,
    val bearishContainer: Color,
    val neutral: Color,
    val neutralContainer: Color,
    val accentCyan: Color,
    val accentCyanContainer: Color,
    val cardBorder: Color,
    val elevatedSurface: Color
)

val LocalFinanceColors = staticCompositionLocalOf {
    FinanceColors(
        bullish = EmeraldPrimary,
        bullishContainer = EmeraldContainer,
        bearish = CoralDanger,
        bearishContainer = CoralContainer,
        neutral = AmberWarning,
        neutralContainer = AmberContainer,
        accentCyan = CyanAccent,
        accentCyanContainer = CyanContainer,
        cardBorder = ObsidianBorder,
        elevatedSurface = ObsidianSurfaceElevated
    )
}

private val DarkColorScheme = darkColorScheme(
    primary = EmeraldPrimary,
    onPrimary = ObsidianBg,
    primaryContainer = EmeraldContainer,
    onPrimaryContainer = EmeraldPrimary,
    secondary = CyanAccent,
    onSecondary = ObsidianBg,
    secondaryContainer = CyanContainer,
    onSecondaryContainer = CyanAccent,
    tertiary = AmberWarning,
    onTertiary = ObsidianBg,
    tertiaryContainer = AmberContainer,
    onTertiaryContainer = AmberWarning,
    error = CoralDanger,
    onError = Color.White,
    errorContainer = CoralContainer,
    onErrorContainer = CoralDanger,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = ObsidianSurface,
    onSurface = TextPrimary,
    surfaceVariant = ObsidianSurfaceElevated,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurfaceElevated,
    surfaceContainerHigh = ObsidianSurfaceHigh,
    outline = ObsidianBorder,
    outlineVariant = ObsidianBorder.copy(alpha = 0.5f)
)

private val LightColorScheme = lightColorScheme(
    primary = LightPrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD1FAE5),
    onPrimaryContainer = Color(0xFF065F46),
    secondary = LightSecondary,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE0F2FE),
    onSecondaryContainer = Color(0xFF075985),
    tertiary = Color(0xFFD97706),
    error = Color(0xFFDC2626),
    background = LightBg,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightTextSecondary,
    outline = Color(0xFFCBD5E1)
)

val AppShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(26.dp)
)

@Composable
fun VarantRadarTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val financeColors = if (darkTheme) {
        FinanceColors(
            bullish = EmeraldPrimary,
            bullishContainer = EmeraldContainer,
            bearish = CoralDanger,
            bearishContainer = CoralContainer,
            neutral = AmberWarning,
            neutralContainer = AmberContainer,
            accentCyan = CyanAccent,
            accentCyanContainer = CyanContainer,
            cardBorder = ObsidianBorder,
            elevatedSurface = ObsidianSurfaceElevated
        )
    } else {
        FinanceColors(
            bullish = Color(0xFF059669),
            bullishContainer = Color(0xFFD1FAE5),
            bearish = Color(0xFFDC2626),
            bearishContainer = Color(0xFFFEE2E2),
            neutral = Color(0xFFD97706),
            neutralContainer = Color(0xFFFEF3C7),
            accentCyan = Color(0xFF0284C7),
            accentCyanContainer = Color(0xFFE0F2FE),
            cardBorder = Color(0xFFE2E8F0),
            elevatedSurface = Color(0xFFF8FAFC)
        )
    }

    CompositionLocalProvider(LocalFinanceColors provides financeColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = AppShapes,
            content = content
        )
    }
}
