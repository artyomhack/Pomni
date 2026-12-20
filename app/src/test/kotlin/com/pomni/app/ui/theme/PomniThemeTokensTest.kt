package com.pomni.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pomni.app.data.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Test

class PomniThemeTokensTest {

    @Test
    fun `standard palette tokens match plan colors`() {
        assertEquals(Color(0xFFE2E0D8), PomniBackground)
        assertEquals(Color(0xFFFFFFFF), PomniSurface)
        assertEquals(Color(0xFFF4F3EF), PomniField)
        assertEquals(Color(0xFF111111), PomniInk)
        assertEquals(Color(0xFF5F5D56), PomniTextSecondary)
        assertEquals(Color(0xFF8A877F), PomniOutline)
        assertEquals(Color(0xFFD4D1C7), PomniDivider)
        assertEquals(Color(0xFF111111), PomniPrimary)
        assertEquals(Color(0xFFFFFFFF), PomniOnPrimary)
        assertEquals(Color(0xFFD32F2F), PomniDanger)
    }

    @Test
    fun `cool light palette tokens match plan colors`() {
        assertEquals(Color(0xFFEEF1F4), PomniCoolLightBackground)
        assertEquals(Color(0xFFFFFFFF), PomniCoolLightSurface)
        assertEquals(Color(0xFFE4E8EE), PomniCoolLightField)
        assertEquals(Color(0xFF14181F), PomniCoolLightInk)
        assertEquals(Color(0xFF5B6573), PomniCoolLightTextSecondary)
        assertEquals(Color(0xFF8791A0), PomniCoolLightOutline)
        assertEquals(Color(0xFFC9D0DA), PomniCoolLightDivider)
        assertEquals(Color(0xFF14181F), PomniCoolLightPrimary)
        assertEquals(Color(0xFFFFFFFF), PomniCoolLightOnPrimary)
        assertEquals(Color(0xFFD32F2F), PomniCoolLightDanger)
    }

    @Test
    fun `dark palette tokens match plan colors`() {
        assertEquals(Color(0xFF0F1215), PomniBackgroundDark)
        assertEquals(Color(0xFF1A1E24), PomniSurfaceDark)
        assertEquals(Color(0xFF2A3038), PomniFieldDark)
        assertEquals(Color(0xFFEDF0F4), PomniInkDark)
        assertEquals(Color(0xFF9AA4B2), PomniTextSecondaryDark)
        assertEquals(Color(0xFF7C8695), PomniOutlineDark)
        assertEquals(Color(0xFF2A3038), PomniDividerDark)
        assertEquals(Color(0xFFEDF0F4), PomniPrimaryDark)
        assertEquals(Color(0xFF0F1215), PomniOnPrimaryDark)
        assertEquals(Color(0xFFFF8A80), PomniDangerDark)
    }

    @Test
    fun `standard color scheme wires tokens`() {
        val scheme = PomniStandardColorScheme
        assertEquals(PomniBackground, scheme.background)
        assertEquals(PomniSurface, scheme.surface)
        assertEquals(PomniInk, scheme.onSurface)
        assertEquals(PomniField, scheme.surfaceVariant)
        assertEquals(PomniTextSecondary, scheme.onSurfaceVariant)
        assertEquals(PomniPrimary, scheme.primary)
        assertEquals(PomniOnPrimary, scheme.onPrimary)
        assertEquals(PomniOutline, scheme.outline)
        assertEquals(PomniDivider, scheme.outlineVariant)
        assertEquals(PomniDanger, scheme.error)
    }

    @Test
    fun `cool light and dark schemes wire their tokens`() {
        val light = PomniCoolLightColorScheme
        assertEquals(PomniCoolLightBackground, light.background)
        assertEquals(PomniCoolLightInk, light.onSurface)
        assertEquals(PomniCoolLightField, light.surfaceVariant)
        assertEquals(PomniCoolLightDivider, light.outlineVariant)

        val dark = PomniDarkColorScheme
        assertEquals(PomniBackgroundDark, dark.background)
        assertEquals(PomniSurfaceDark, dark.surface)
        assertEquals(PomniInkDark, dark.onSurface)
        assertEquals(PomniFieldDark, dark.surfaceVariant)
        assertEquals(PomniTextSecondaryDark, dark.onSurfaceVariant)
        assertEquals(PomniPrimaryDark, dark.primary)
        assertEquals(PomniOnPrimaryDark, dark.onPrimary)
        assertEquals(PomniOutlineDark, dark.outline)
        assertEquals(PomniDividerDark, dark.outlineVariant)
        assertEquals(PomniDangerDark, dark.error)
    }

    @Test
    fun `theme dark resolution respects system mode only for system option`() {
        assertEquals(false, AppTheme.STANDARD.isDark(systemDark = true))
        assertEquals(false, AppTheme.LIGHT.isDark(systemDark = true))
        assertEquals(true, AppTheme.DARK.isDark(systemDark = false))
        assertEquals(true, AppTheme.SYSTEM.isDark(systemDark = true))
        assertEquals(false, AppTheme.SYSTEM.isDark(systemDark = false))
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
