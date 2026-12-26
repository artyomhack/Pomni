package com.pomni.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.pomni.app.data.db.Urgency

data class UrgencyColorSpec(
    val accent: Color,
    val container: Color,
    val content: Color,
)

object UrgencyColors {
    /** Светлые палитры (стандартная и светлая): цвета меток общие. */
    fun spec(urgency: Urgency): UrgencyColorSpec = when (urgency) {
        Urgency.NORMAL -> UrgencyColorSpec(
            accent = Color(0xFF5B7180),
            container = Color(0xFFE2E8EB),
            content = Color(0xFF5B7180),
        )
        Urgency.IMPORTANT -> UrgencyColorSpec(
            accent = Color(0xFFB8860B),
            container = Color(0xFFF7E08A),
            content = Color(0xFF7A5E00),
        )
        Urgency.URGENT -> UrgencyColorSpec(
            accent = Color(0xFF985B4A),
            container = Color(0xFFF2DED6),
            content = Color(0xFF985B4A),
        )
    }

    fun darkSpec(urgency: Urgency): UrgencyColorSpec = when (urgency) {
        Urgency.NORMAL -> UrgencyColorSpec(
            accent = Color(0xFFA9C6F2),
            container = Color(0xFF1E3050),
            content = Color(0xFFA9C6F2),
        )
        Urgency.IMPORTANT -> UrgencyColorSpec(
            accent = Color(0xFFE6D27F),
            container = Color(0xFF3D3410),
            content = Color(0xFFE6D27F),
        )
        Urgency.URGENT -> UrgencyColorSpec(
            accent = Color(0xFFF4B8B8),
            container = Color(0xFF4A2323),
            content = Color(0xFFF4B8B8),
        )
    }

    @Composable
    fun accent(urgency: Urgency): Color = if (isDarkTheme()) darkSpec(urgency).accent else spec(urgency).accent

    @Composable
    fun container(urgency: Urgency): Color = if (isDarkTheme()) darkSpec(urgency).container else spec(urgency).container

    @Composable
    fun content(urgency: Urgency): Color = if (isDarkTheme()) darkSpec(urgency).content else spec(urgency).content

    @Composable
    private fun isDarkTheme(): Boolean = MaterialTheme.colorScheme.background.luminance() < 0.5f
}
