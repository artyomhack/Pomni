package com.pomni.app.ui

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Test

class PhotoZoomClampTest {

    @Test
    fun `offset is zero when scaled photo fits container`() {
        assertEquals(
            Offset.Zero,
            clampZoomOffset(
                candidate = Offset(120f, -80f),
                scale = 1f,
                baseWidthPx = 200f,
                baseHeightPx = 100f,
                containerWidthPx = 400f,
                containerHeightPx = 300f,
            ),
        )
    }

    @Test
    fun `offset is clamped to scaled photo bounds`() {
        val clamped = clampZoomOffset(
            candidate = Offset(500f, 50f),
            scale = 3f,
            baseWidthPx = 200f,
            baseHeightPx = 100f,
            containerWidthPx = 400f,
            containerHeightPx = 300f,
        )
        assertEquals(100f, clamped.x, 0.001f)
        assertEquals(0f, clamped.y, 0.001f)
    }

    @Test
    fun `negative pan is clamped symmetrically`() {
        val clamped = clampZoomOffset(
            candidate = Offset(-999f, -999f),
            scale = 2f,
            baseWidthPx = 300f,
            baseHeightPx = 300f,
            containerWidthPx = 400f,
            containerHeightPx = 300f,
        )
        assertEquals(-100f, clamped.x, 0.001f)
        assertEquals(-150f, clamped.y, 0.001f)
    }
}
