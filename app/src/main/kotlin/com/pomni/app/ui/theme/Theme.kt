package com.pomni.app.ui.theme

import android.os.Build
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

// Every Material 3 role is overridden with the warm Pomni palette: default M3 roles are purple
// (primaryContainer #EADDFF, secondaryContainer #E8DEF8, surfaceContainerHighest #E6E0E9, ...).
val PomniLightColorScheme: ColorScheme = lightColorScheme(
    primary = PomniPrimary,
    onPrimary = PomniOnPrimary,
    primaryContainer = Color(0xFFEFECE5),
    onPrimaryContainer = PomniInk,
    inversePrimary = PomniOutline,
    secondary = Color(0xFF5A564F),
    onSecondary = PomniOnPrimary,
    secondaryContainer = Color(0xFFEFECE5),
    onSecondaryContainer = PomniInk,
    tertiary = Color(0xFF6B665E),
    onTertiary = PomniOnPrimary,
    tertiaryContainer = Color(0xFFEFECE5),
    onTertiaryContainer = PomniInk,
    background = PomniBackground,
    onBackground = PomniInk,
    surface = PomniSurface,
    onSurface = PomniInk,
    surfaceVariant = PomniField,
    onSurfaceVariant = PomniMuted,
    surfaceTint = PomniPrimary,
    inverseSurface = PomniInk,
    inverseOnSurface = Color(0xFFF2EFE9),
    error = Color(0xFFB3261E),
    onError = PomniOnPrimary,
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B),
    outline = PomniOutline,
    outlineVariant = Color(0xFFEAE7E0),
    scrim = Color(0xFF000000),
    surfaceBright = PomniSurface,
    surfaceDim = PomniOutline,
    surfaceContainerLowest = PomniSurface,
    surfaceContainerLow = Color(0xFFFAF8F4),
    surfaceContainer = Color(0xFFF2EFE9),
    surfaceContainerHigh = Color(0xFFEAE7E0),
    surfaceContainerHighest = PomniBackground,
)

val PomniDarkColorScheme: ColorScheme = darkColorScheme(
    primary = PomniPrimaryDark,
    onPrimary = PomniOnPrimaryDark,
    primaryContainer = Color(0xFF35342F),
    onPrimaryContainer = PomniInkDark,
    inversePrimary = PomniOnPrimaryDark,
    secondary = Color(0xFFC9C5BE),
    onSecondary = PomniOnPrimaryDark,
    secondaryContainer = Color(0xFF35342F),
    onSecondaryContainer = PomniInkDark,
    tertiary = Color(0xFFC9C5BE),
    onTertiary = PomniOnPrimaryDark,
    tertiaryContainer = Color(0xFF35342F),
    onTertiaryContainer = PomniInkDark,
    background = PomniBackgroundDark,
    onBackground = PomniInkDark,
    surface = PomniSurfaceDark,
    onSurface = PomniInkDark,
    surfaceVariant = PomniFieldDark,
    onSurfaceVariant = PomniMutedDark,
    surfaceTint = PomniPrimaryDark,
    inverseSurface = PomniPrimaryDark,
    inverseOnSurface = PomniBackgroundDark,
    error = Color(0xFFF2B8B5),
    onError = Color(0xFF601410),
    errorContainer = Color(0xFF8C1D18),
    onErrorContainer = Color(0xFFF9DEDC),
    outline = PomniOutlineDark,
    outlineVariant = Color(0xFF33322F),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFF2E2D2A),
    surfaceDim = Color(0xFF161514),
    surfaceContainerLowest = Color(0xFF161514),
    surfaceContainerLow = Color(0xFF1F1E1C),
    surfaceContainer = PomniSurfaceDark,
    surfaceContainerHigh = PomniFieldDark,
    surfaceContainerHighest = Color(0xFF34332F),
)

val PomniShapes: Shapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun PomniTheme(
    // Приложение всегда использует светлую палитру Pomni (бежевый фон, белые карточки, тёмный
    // текст) независимо от системной тёмной темы — прежний стиль приложения.
    darkTheme: Boolean = false,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> PomniDarkColorScheme
        else -> PomniLightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = PomniTypography,
        shapes = PomniShapes,
        content = content,
    )
}
