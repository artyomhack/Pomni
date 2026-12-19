package com.pomni.app.ui.personalization

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.pomni.app.data.TopicColorKeys

data class TopicColorSpec(
    val accentLight: Color,
    val containerLight: Color,
    val accentDark: Color,
    val containerDark: Color,
)

object TopicColors {
    val ALL: List<String> = TopicColorKeys.ALL

    fun spec(key: String): TopicColorSpec = when (key) {
        TopicColorKeys.TEAL -> TopicColorSpec(
            accentLight = Color(0xFF1F8A7A),
            containerLight = Color(0xFFD5EFEA),
            accentDark = Color(0xFF7FD6C8),
            containerDark = Color(0xFF17332F),
        )
        TopicColorKeys.GREEN -> TopicColorSpec(
            accentLight = Color(0xFF3C8A52),
            containerLight = Color(0xFFDDEFDF),
            accentDark = Color(0xFF8BD39D),
            containerDark = Color(0xFF1B3323),
        )
        TopicColorKeys.OLIVE -> TopicColorSpec(
            accentLight = Color(0xFF75803D),
            containerLight = Color(0xFFEAEDD5),
            accentDark = Color(0xFFC4CE8E),
            containerDark = Color(0xFF2B2F1C),
        )
        TopicColorKeys.AMBER -> TopicColorSpec(
            accentLight = Color(0xFFC28A12),
            containerLight = Color(0xFFF7EACB),
            accentDark = Color(0xFFEDC56B),
            containerDark = Color(0xFF3A2E16),
        )
        TopicColorKeys.ORANGE -> TopicColorSpec(
            accentLight = Color(0xFFCC6A2E),
            containerLight = Color(0xFFF8E1D1),
            accentDark = Color(0xFFF2A878),
            containerDark = Color(0xFF3D2418),
        )
        TopicColorKeys.RED -> TopicColorSpec(
            accentLight = Color(0xFFCC4B43),
            containerLight = Color(0xFFF7DBD8),
            accentDark = Color(0xFFF08E88),
            containerDark = Color(0xFF3D1D1B),
        )
        TopicColorKeys.TAUPE -> TopicColorSpec(
            accentLight = Color(0xFF806756),
            containerLight = Color(0xFFECE0D7),
            accentDark = Color(0xFFCDB3A3),
            containerDark = Color(0xFF332A25),
        )
        else -> TopicColorSpec(
            accentLight = Color(0xFF2F6FDE),
            containerLight = Color(0xFFDDE8FB),
            accentDark = Color(0xFF9BBCFF),
            containerDark = Color(0xFF1E2A44),
        )
    }

    @Composable
    fun accent(key: String): Color {
        val spec = spec(key)
        return if (isDarkTheme()) spec.accentDark else spec.accentLight
    }

    @Composable
    fun container(key: String): Color {
        val spec = spec(key)
        return if (isDarkTheme()) spec.containerDark else spec.containerLight
    }

    @Composable
    private fun isDarkTheme(): Boolean = MaterialTheme.colorScheme.background.luminance() < 0.5f
}
