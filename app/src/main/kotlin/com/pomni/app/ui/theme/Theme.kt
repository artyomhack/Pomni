package com.pomni.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.pomni.app.data.AppTheme

private fun pomniLightScheme(
    background: Color,
    surface: Color,
    surfaceField: Color,
    text: Color,
    textSecondary: Color,
    outline: Color,
    divider: Color,
    primary: Color,
    onPrimary: Color,
    danger: Color,
): ColorScheme = lightColorScheme(
    primary = primary,
    onPrimary = onPrimary,
    primaryContainer = surfaceField,
    onPrimaryContainer = text,
    inversePrimary = outline,
    secondary = textSecondary,
    onSecondary = surface,
    secondaryContainer = surfaceField,
    onSecondaryContainer = text,
    tertiary = textSecondary,
    onTertiary = surface,
    tertiaryContainer = surfaceField,
    onTertiaryContainer = text,
    background = background,
    onBackground = text,
    surface = surface,
    onSurface = text,
    surfaceVariant = surfaceField,
    onSurfaceVariant = textSecondary,
    surfaceTint = primary,
    inverseSurface = text,
    inverseOnSurface = background,
    error = danger,
    onError = Color.White,
    errorContainer = danger.copy(alpha = 0.16f),
    onErrorContainer = danger,
    outline = outline,
    outlineVariant = divider,
    scrim = Color.Black,
    surfaceBright = surface,
    surfaceDim = surfaceField,
    surfaceContainerLowest = surface,
    surfaceContainerLow = surface,
    surfaceContainer = surfaceField,
    surfaceContainerHigh = surfaceField,
    surfaceContainerHighest = surfaceField,
)

private fun pomniDarkScheme(): ColorScheme = darkColorScheme(
    primary = PomniPrimaryDark,
    onPrimary = PomniOnPrimaryDark,
    primaryContainer = PomniFieldDark,
    onPrimaryContainer = PomniInkDark,
    inversePrimary = PomniOutlineDark,
    secondary = PomniTextSecondaryDark,
    onSecondary = PomniSurfaceDark,
    secondaryContainer = PomniFieldDark,
    onSecondaryContainer = PomniInkDark,
    tertiary = PomniTextSecondaryDark,
    onTertiary = PomniSurfaceDark,
    tertiaryContainer = PomniFieldDark,
    onTertiaryContainer = PomniInkDark,
    background = PomniBackgroundDark,
    onBackground = PomniInkDark,
    surface = PomniSurfaceDark,
    onSurface = PomniInkDark,
    surfaceVariant = PomniFieldDark,
    onSurfaceVariant = PomniTextSecondaryDark,
    surfaceTint = PomniPrimaryDark,
    inverseSurface = PomniInkDark,
    inverseOnSurface = PomniBackgroundDark,
    error = PomniDangerDark,
    onError = PomniBackgroundDark,
    errorContainer = Color(0xFF4A2020),
    onErrorContainer = PomniDangerDark,
    outline = PomniOutlineDark,
    outlineVariant = PomniDividerDark,
    scrim = Color.Black,
    surfaceBright = Color(0xFF242A32),
    surfaceDim = Color(0xFF0C0F12),
    surfaceContainerLowest = Color(0xFF0C0F12),
    surfaceContainerLow = PomniBackgroundDark,
    surfaceContainer = PomniSurfaceDark,
    surfaceContainerHigh = PomniFieldDark,
    surfaceContainerHighest = Color(0xFF343B45),
)

val PomniStandardColorScheme: ColorScheme = pomniLightScheme(
    background = PomniBackground,
    surface = PomniSurface,
    surfaceField = PomniField,
    text = PomniInk,
    textSecondary = PomniTextSecondary,
    outline = PomniOutline,
    divider = PomniDivider,
    primary = PomniPrimary,
    onPrimary = PomniOnPrimary,
    danger = PomniDanger,
)

val PomniCoolLightColorScheme: ColorScheme = pomniLightScheme(
    background = PomniCoolLightBackground,
    surface = PomniCoolLightSurface,
    surfaceField = PomniCoolLightField,
    text = PomniCoolLightInk,
    textSecondary = PomniCoolLightTextSecondary,
    outline = PomniCoolLightOutline,
    divider = PomniCoolLightDivider,
    primary = PomniCoolLightPrimary,
    onPrimary = PomniCoolLightOnPrimary,
    danger = PomniCoolLightDanger,
)

val PomniDarkColorScheme: ColorScheme = pomniDarkScheme()

// Исторический алиас: раньше был только один светлый вариант — стандартный.
val PomniLightColorScheme: ColorScheme = PomniStandardColorScheme

val PomniShapes: Shapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

/** Тёмная палитра для темы (учитывает системный режим для «Как в системе»). */
fun AppTheme.isDark(systemDark: Boolean = false): Boolean = when (this) {
    AppTheme.DARK -> true
    AppTheme.SYSTEM -> systemDark
    AppTheme.STANDARD, AppTheme.LIGHT -> false
}

@Composable
fun PomniTheme(
    theme: AppTheme = AppTheme.STANDARD,
    content: @Composable () -> Unit,
) {
    val series = when (theme) {
        AppTheme.STANDARD -> PomniStandardColorScheme
        AppTheme.LIGHT -> PomniCoolLightColorScheme
        AppTheme.DARK -> PomniDarkColorScheme
        AppTheme.SYSTEM -> if (isSystemInDarkTheme()) PomniDarkColorScheme else PomniCoolLightColorScheme
    }
    MaterialTheme(
        colorScheme = series,
        typography = PomniTypography,
        shapes = PomniShapes,
        content = content,
    )
}
