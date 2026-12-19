package com.pomni.app.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Test

class PomniColorSchemeRolesTest {

    @Test
    fun `light color scheme overrides all neutral roles without default purple`() {
        val scheme = PomniLightColorScheme

        assertEquals(Color(0xFFEFECE5), scheme.primaryContainer)
        assertEquals(Color(0xFF111111), scheme.onPrimaryContainer)
        assertEquals(Color(0xFFD9D6CF), scheme.inversePrimary)
        assertEquals(Color(0xFF111111), scheme.inverseSurface)
        assertEquals(Color(0xFFF2EFE9), scheme.inverseOnSurface)

        assertEquals(Color(0xFF5A564F), scheme.secondary)
        assertEquals(Color(0xFFFFFFFF), scheme.onSecondary)
        assertEquals(Color(0xFFEFECE5), scheme.secondaryContainer)
        assertEquals(Color(0xFF111111), scheme.onSecondaryContainer)

        assertEquals(Color(0xFF6B665E), scheme.tertiary)
        assertEquals(Color(0xFFFFFFFF), scheme.onTertiary)
        assertEquals(Color(0xFFEFECE5), scheme.tertiaryContainer)
        assertEquals(Color(0xFF111111), scheme.onTertiaryContainer)

        assertEquals(Color(0xFFB3261E), scheme.error)
        assertEquals(Color(0xFFFFFFFF), scheme.onError)
        assertEquals(Color(0xFFF9DEDC), scheme.errorContainer)
        assertEquals(Color(0xFF410E0B), scheme.onErrorContainer)

        assertEquals(Color(0xFFEAE7E0), scheme.outlineVariant)
        assertEquals(Color(0xFF000000), scheme.scrim)
        assertEquals(Color(0xFF101010), scheme.surfaceTint)
        assertEquals(Color(0xFFFFFFFF), scheme.surfaceBright)
        assertEquals(Color(0xFFD9D6CF), scheme.surfaceDim)
        assertEquals(Color(0xFFFFFFFF), scheme.surfaceContainerLowest)
        assertEquals(Color(0xFFFAF8F4), scheme.surfaceContainerLow)
        assertEquals(Color(0xFFF2EFE9), scheme.surfaceContainer)
        assertEquals(Color(0xFFEAE7E0), scheme.surfaceContainerHigh)
        assertEquals(Color(0xFFE5E2DB), scheme.surfaceContainerHighest)
    }

    @Test
    fun `dark color scheme overrides all neutral roles without default purple`() {
        val scheme = PomniDarkColorScheme

        assertEquals(Color(0xFF35342F), scheme.primaryContainer)
        assertEquals(Color(0xFFF2EFE9), scheme.onPrimaryContainer)
        assertEquals(Color(0xFF111111), scheme.inversePrimary)
        assertEquals(Color(0xFFF2EFE9), scheme.inverseSurface)
        assertEquals(Color(0xFF1B1A18), scheme.inverseOnSurface)

        assertEquals(Color(0xFFC9C5BE), scheme.secondary)
        assertEquals(Color(0xFF111111), scheme.onSecondary)
        assertEquals(Color(0xFF35342F), scheme.secondaryContainer)
        assertEquals(Color(0xFFF2EFE9), scheme.onSecondaryContainer)

        assertEquals(Color(0xFFC9C5BE), scheme.tertiary)
        assertEquals(Color(0xFF111111), scheme.onTertiary)
        assertEquals(Color(0xFF35342F), scheme.tertiaryContainer)
        assertEquals(Color(0xFFF2EFE9), scheme.onTertiaryContainer)

        assertEquals(Color(0xFFF2B8B5), scheme.error)
        assertEquals(Color(0xFF601410), scheme.onError)
        assertEquals(Color(0xFF8C1D18), scheme.errorContainer)
        assertEquals(Color(0xFFF9DEDC), scheme.onErrorContainer)

        assertEquals(Color(0xFF33322F), scheme.outlineVariant)
        assertEquals(Color(0xFF000000), scheme.scrim)
        assertEquals(Color(0xFFF2EFE9), scheme.surfaceTint)
        assertEquals(Color(0xFF2E2D2A), scheme.surfaceBright)
        assertEquals(Color(0xFF161514), scheme.surfaceDim)
        assertEquals(Color(0xFF161514), scheme.surfaceContainerLowest)
        assertEquals(Color(0xFF1F1E1C), scheme.surfaceContainerLow)
        assertEquals(Color(0xFF242320), scheme.surfaceContainer)
        assertEquals(Color(0xFF2C2B28), scheme.surfaceContainerHigh)
        assertEquals(Color(0xFF34332F), scheme.surfaceContainerHighest)
    }
}
