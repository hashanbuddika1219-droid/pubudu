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
import com.example.data.model.ThemeMode

private val LightColorScheme = lightColorScheme(
    primary = BrandBlue,
    onPrimary = Color.White,
    primaryContainer = BrandBlueSoft,
    onPrimaryContainer = BrandBlueDark,
    secondary = InkSecondaryLight,
    onSecondary = Color.White,
    secondaryContainer = NeutralSecondaryLight,
    onSecondaryContainer = InkPrimaryLight,
    tertiary = SuccessGreen,
    onTertiary = Color.White,
    tertiaryContainer = SuccessGreenContainer,
    onTertiaryContainer = SuccessGreen,
    background = NeutralCanvasLight,
    onBackground = InkPrimaryLight,
    surface = NeutralSurfaceLight,
    onSurface = InkPrimaryLight,
    surfaceVariant = NeutralSecondaryLight,
    onSurfaceVariant = InkSecondaryLight,
    outline = NeutralBorderLight,
    outlineVariant = NeutralBorderStrongLight,
    error = ErrorRed,
    onError = Color.White,
    errorContainer = ErrorRedContainer,
    onErrorContainer = ErrorRed,
)

private val DarkColorScheme = darkColorScheme(
    primary = BrandBlueNight,
    onPrimary = Color(0xFF0A192F),
    primaryContainer = BrandBlueNightContainer,
    onPrimaryContainer = BrandBlueMuted,
    secondary = InkSecondaryDark,
    onSecondary = NeutralSurfaceDark,
    secondaryContainer = NeutralSecondaryDark,
    onSecondaryContainer = InkPrimaryDark,
    tertiary = Color(0xFF34D399),
    onTertiary = Color(0xFF064E3B),
    tertiaryContainer = Color(0xFF065F46),
    onTertiaryContainer = Color(0xFFD1FAE5),
    background = NeutralCanvasDark,
    onBackground = InkPrimaryDark,
    surface = NeutralSurfaceDark,
    onSurface = InkPrimaryDark,
    surfaceVariant = NeutralSecondaryDark,
    onSurfaceVariant = InkSecondaryDark,
    outline = NeutralBorderDark,
    outlineVariant = Color(0xFF334155),
    error = Color(0xFFF87171),
    onError = Color(0xFF450A0A),
    errorContainer = Color(0xFF7F1D1D),
    onErrorContainer = Color(0xFFFEE2E2),
)

val AppShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(20.dp),
)

@Composable
fun PubuduSweetsTheme(
    themeMode: ThemeMode = ThemeMode.LIGHT,
    content: @Composable () -> Unit,
) {
    val darkTheme = when (themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val view = androidx.compose.ui.platform.LocalView.current
    if (!view.isInEditMode) {
        androidx.compose.runtime.SideEffect {
            val window = (view.context as? android.app.Activity)?.window ?: return@SideEffect
            val controller = androidx.core.view.WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !darkTheme
            controller.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        shapes = AppShapes,
        content = content,
    )
}
