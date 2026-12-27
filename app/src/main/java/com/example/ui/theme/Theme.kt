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

enum class ThemeMode {
    LIGHT,
    DARK,
    SYSTEM;

    companion object {
        fun fromRaw(raw: String?): ThemeMode =
            entries.firstOrNull { it.name == raw } ?: SYSTEM
    }
}

private val DggoDarkColorScheme = darkColorScheme(
    primary = GoldPrimary,
    onPrimary = NavyDeepest,
    primaryContainer = GoldContainerDark,
    onPrimaryContainer = GoldBright,
    secondary = Color(0xFF8AB4F8),
    onSecondary = NavyDeepest,
    secondaryContainer = NavySurfaceVariant,
    onSecondaryContainer = InkPrimaryDark,
    tertiary = Color(0xFF4ADE80),
    onTertiary = NavyDeepest,
    background = NavyDeepest,
    onBackground = InkPrimaryDark,
    surface = NavyPrimary,
    onSurface = InkPrimaryDark,
    surfaceVariant = NavyElevated,
    onSurfaceVariant = InkSecondaryDark,
    surfaceContainerLowest = NavyDeepest,
    surfaceContainerLow = NavyPrimary,
    surfaceContainer = NavyElevated,
    surfaceContainerHigh = Color(0xFF143158),
    surfaceContainerHighest = NavySurfaceVariant,
    outline = NavyBorderDark,
    outlineVariant = Color(0xFF1A3A63),
    error = Color(0xFFF87171),
    onError = NavyDeepest,
    errorContainer = Color(0xFF4C1414),
    onErrorContainer = Color(0xFFFECACA)
)

private val DggoLightColorScheme = lightColorScheme(
    primary = NavyPrimary,
    onPrimary = Color.White,
    primaryContainer = GoldContainerLight,
    onPrimaryContainer = Color(0xFF5C4706),
    secondary = GoldDark,
    onSecondary = Color.White,
    secondaryContainer = SlateVariantLight,
    onSecondaryContainer = NavyPrimary,
    tertiary = StatusCompleted,
    onTertiary = Color.White,
    background = SlateLightBg,
    onBackground = InkPrimaryLight,
    surface = SlateCardLight,
    onSurface = InkPrimaryLight,
    surfaceVariant = SlateVariantLight,
    onSurfaceVariant = InkSecondaryLight,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF9FAFD),
    surfaceContainer = Color(0xFFF2F5FA),
    surfaceContainerHigh = SlateVariantLight,
    surfaceContainerHighest = Color(0xFFE0E7F1),
    outline = SlateBorderLight,
    outlineVariant = Color(0xFFE3E9F2),
    error = StatusBlocked,
    onError = Color.White,
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF7F1D1D)
)

val DggoShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun DggoTaskManagerTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val colorScheme = if (darkTheme) DggoDarkColorScheme else DggoLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = DggoShapes,
        content = content
    )
}
