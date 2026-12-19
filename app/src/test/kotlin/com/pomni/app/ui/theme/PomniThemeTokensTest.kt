package com.pomni.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.junit.Assert.assertEquals
import org.junit.Test

class PomniThemeTokensTest {

    @Test
    fun `light palette tokens match reference colors`() {
        assertEquals(Color(0xFFE5E2DB), PomniBackground)
        assertEquals(Color(0xFFFFFFFF), PomniSurface)
        assertEquals(Color(0xFF111111), PomniInk)
        assertEquals(Color(0xFFF8F8F8), PomniField)
        assertEquals(Color(0xFF101010), PomniPrimary)
        assertEquals(Color(0xFFFFFFFF), PomniOnPrimary)
        assertEquals(Color(0xFF8A8A8A), PomniMuted)
        assertEquals(Color(0xFFD9D6CF), PomniOutline)
    }

    @Test
    fun `light color scheme wires reference tokens`() {
        val scheme = PomniLightColorScheme
        assertEquals(PomniBackground, scheme.background)
        assertEquals(PomniSurface, scheme.surface)
        assertEquals(PomniInk, scheme.onSurface)
        assertEquals(PomniInk, scheme.onBackground)
        assertEquals(PomniField, scheme.surfaceVariant)
        assertEquals(PomniMuted, scheme.onSurfaceVariant)
        assertEquals(PomniPrimary, scheme.primary)
        assertEquals(PomniOnPrimary, scheme.onPrimary)
        assertEquals(PomniOutline, scheme.outline)
    }

    @Test
    fun `dark palette tokens match derived colors`() {
        assertEquals(Color(0xFF1B1A18), PomniBackgroundDark)
        assertEquals(Color(0xFF242320), PomniSurfaceDark)
        assertEquals(Color(0xFFF2EFE9), PomniInkDark)
        assertEquals(Color(0xFF2C2B28), PomniFieldDark)
        assertEquals(Color(0xFFF2EFE9), PomniPrimaryDark)
        assertEquals(Color(0xFF111111), PomniOnPrimaryDark)
        assertEquals(Color(0xFFA8A59F), PomniMutedDark)
        assertEquals(Color(0xFF3A3936), PomniOutlineDark)
    }

    @Test
    fun `dark color scheme wires derived tokens`() {
        val scheme = PomniDarkColorScheme
        assertEquals(PomniBackgroundDark, scheme.background)
        assertEquals(PomniSurfaceDark, scheme.surface)
        assertEquals(PomniInkDark, scheme.onSurface)
        assertEquals(PomniInkDark, scheme.onBackground)
        assertEquals(PomniFieldDark, scheme.surfaceVariant)
        assertEquals(PomniMutedDark, scheme.onSurfaceVariant)
        assertEquals(PomniPrimaryDark, scheme.primary)
        assertEquals(PomniOnPrimaryDark, scheme.onPrimary)
        assertEquals(PomniOutlineDark, scheme.outline)
    }

    @Test
    fun `shapes use reference corner sizes`() {
        assertEquals(RoundedCornerShape(12.dp), PomniShapes.small)
        assertEquals(RoundedCornerShape(16.dp), PomniShapes.medium)
        assertEquals(RoundedCornerShape(24.dp), PomniShapes.large)
        assertEquals(RoundedCornerShape(32.dp), PomniShapes.extraLarge)
    }

    @Test
    fun `headline and title typography styles match reference`() {
        assertStyle("headlineLarge", PomniTypography.headlineLarge, 32, 38, FontWeight.Bold)
        assertStyle("headlineMedium", PomniTypography.headlineMedium, 28, 34, FontWeight.Bold)
        assertStyle("titleLarge", PomniTypography.titleLarge, 22, 28, FontWeight.Bold)
        assertStyle("titleMedium", PomniTypography.titleMedium, 17, 24, FontWeight.Bold)
    }

    @Test
    fun `body and label typography styles match reference`() {
        assertStyle("bodyLarge", PomniTypography.bodyLarge, 16, 24, FontWeight.Normal)
        assertStyle("bodyMedium", PomniTypography.bodyMedium, 14, 20, FontWeight.Normal)
        assertStyle("bodySmall", PomniTypography.bodySmall, 12, 16, FontWeight.Normal)
        assertStyle("labelLarge", PomniTypography.labelLarge, 15, 20, FontWeight.Bold)
        assertStyle("labelMedium", PomniTypography.labelMedium, 13, 18, FontWeight.Medium)
        assertStyle("labelSmall", PomniTypography.labelSmall, 11, 14, FontWeight.Medium)
    }

    private fun assertStyle(
        name: String,
        style: TextStyle,
        fontSize: Int,
        lineHeight: Int,
        fontWeight: FontWeight,
    ) {
        assertEquals("$name fontSize", fontSize.sp, style.fontSize)
        assertEquals("$name lineHeight", lineHeight.sp, style.lineHeight)
        assertEquals("$name fontWeight", fontWeight, style.fontWeight)
        assertEquals("$name fontFamily", FontFamily.Default, style.fontFamily)
        assertEquals("$name letterSpacing", 0.sp, style.letterSpacing)
    }
}
