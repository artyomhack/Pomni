package com.pomni.app.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

val PomniLightColorScheme: ColorScheme = lightColorScheme(
    primary = PomniPrimary,
    onPrimary = PomniOnPrimary,
    background = PomniBackground,
    onBackground = PomniInk,
    surface = PomniSurface,
    onSurface = PomniInk,
    surfaceVariant = PomniField,
    onSurfaceVariant = PomniMuted,
    outline = PomniOutline,
)

val PomniDarkColorScheme: ColorScheme = darkColorScheme(
    primary = PomniPrimaryDark,
    onPrimary = PomniOnPrimaryDark,
    background = PomniBackgroundDark,
    onBackground = PomniInkDark,
    surface = PomniSurfaceDark,
    onSurface = PomniInkDark,
    surfaceVariant = PomniFieldDark,
    onSurfaceVariant = PomniMutedDark,
    outline = PomniOutlineDark,
)

val PomniShapes: Shapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun PomniTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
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
