package com.pomni.app.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Test

class PomniColorSchemeRolesTest {

    @Test
    fun `standard light scheme has no default purple roles`() {
        val scheme = PomniStandardColorScheme
        assertEquals(PomniField, scheme.primaryContainer)
        assertEquals(PomniInk, scheme.onPrimaryContainer)
        assertEquals(PomniOutline, scheme.inversePrimary)
        assertEquals(PomniInk, scheme.inverseSurface)
        assertEquals(PomniBackground, scheme.inverseOnSurface)
        assertEquals(PomniTextSecondary, scheme.secondary)
        assertEquals(PomniSurface, scheme.onSecondary)
        assertEquals(PomniTextSecondary, scheme.tertiary)
        assertEquals(PomniDivider, scheme.outlineVariant)
        assertEquals(Color.Black, scheme.scrim)
    }

    @Test
    fun `cool light scheme overrides neutral roles`() {
        val scheme = PomniCoolLightColorScheme
        assertEquals(PomniCoolLightField, scheme.primaryContainer)
        assertEquals(PomniCoolLightInk, scheme.onPrimaryContainer)
        assertEquals(PomniCoolLightBackground, scheme.background)
        assertEquals(PomniCoolLightSurface, scheme.surface)
        assertEquals(PomniCoolLightTextSecondary, scheme.onSurfaceVariant)
        assertEquals(PomniCoolLightDivider, scheme.outlineVariant)
    }

    @Test
    fun `dark scheme overrides neutral roles`() {
        val scheme = PomniDarkColorScheme
        assertEquals(PomniFieldDark, scheme.primaryContainer)
        assertEquals(PomniInkDark, scheme.onPrimaryContainer)
        assertEquals(PomniOutlineDark, scheme.inversePrimary)
        assertEquals(PomniInkDark, scheme.inverseSurface)
        assertEquals(PomniBackgroundDark, scheme.inverseOnSurface)
        assertEquals(PomniTextSecondaryDark, scheme.secondary)
        assertEquals(PomniSurfaceDark, scheme.onSecondary)
        assertEquals(PomniTextSecondaryDark, scheme.tertiary)
        assertEquals(PomniDividerDark, scheme.outlineVariant)
        assertEquals(Color.Black, scheme.scrim)
    }
}
