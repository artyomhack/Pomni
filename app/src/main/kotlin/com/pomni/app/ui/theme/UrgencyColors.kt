package com.pomni.app.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.pomni.app.data.db.Urgency

data class UrgencyColorSpec(
    val accent: Color,
    val container: Color,
    val content: Color,
)

object UrgencyColors {
    fun spec(urgency: Urgency): UrgencyColorSpec = when (urgency) {
        Urgency.NORMAL -> UrgencyColorSpec(
            accent = Color(0xFF2F80ED),
            container = Color(0xFFDDE8FB),
            content = Color(0xFF184E9E),
        )
        Urgency.IMPORTANT -> UrgencyColorSpec(
            accent = Color(0xFFF2C94C),
            container = Color(0xFFF8EDC9),
            content = Color(0xFF5C4500),
        )
        Urgency.URGENT -> UrgencyColorSpec(
            accent = Color(0xFFE5484D),
            container = Color(0xFFF8D9DA),
            content = Color(0xFF8C1D18),
        )
    }

    @Composable
    fun container(urgency: Urgency): Color = spec(urgency).container

    @Composable
    fun content(urgency: Urgency): Color = spec(urgency).content
}
