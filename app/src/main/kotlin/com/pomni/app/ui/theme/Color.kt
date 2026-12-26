package com.pomni.app.ui.theme

import androidx.compose.ui.graphics.Color

// ---- Стандартная (Pomni Soft, тёплая бежевая, по умолчанию) ----
val PomniBackground = Color(0xFFF7F0E9)
val PomniSurface = Color(0xFFFFFAF5)
val PomniField = Color(0xFFF1E7DE)
val PomniInk = Color(0xFF35271F)
val PomniTextSecondary = Color(0xFF8B7B70)
val PomniOutline = Color(0xFFB5A396)
val PomniDivider = Color(0xFFE9DED5)
val PomniPrimary = Color(0xFF76513A)
val PomniOnPrimary = Color(0xFFFFFFFF)
val PomniDanger = Color(0xFFB96F5D)
// Совместимое имя: вторичный текст стандартной темы.
val PomniMuted = PomniTextSecondary

// ---- Светлая (Нейтральная) ----
val PomniCoolLightBackground = Color(0xFFFBFAF7)
val PomniCoolLightSurface = Color(0xFFFFFFFF)
val PomniCoolLightField = Color(0xFFF2F0EB)
val PomniCoolLightInk = Color(0xFF292724)
val PomniCoolLightTextSecondary = Color(0xFF77736C)
val PomniCoolLightOutline = Color(0xFFAAA49A)
val PomniCoolLightDivider = Color(0xFFE6E2D9)
val PomniCoolLightPrimary = Color(0xFF4B453F)
val PomniCoolLightOnPrimary = Color(0xFFFFFFFF)
val PomniCoolLightDanger = Color(0xFFB95F54)

// ---- Тёмная ----
val PomniBackgroundDark = Color(0xFF0F1215)
val PomniSurfaceDark = Color(0xFF1A1E24)
val PomniFieldDark = Color(0xFF2A3038)
val PomniInkDark = Color(0xFFEDF0F4)
val PomniTextSecondaryDark = Color(0xFF9AA4B2)
val PomniOutlineDark = Color(0xFF7C8695)
val PomniDividerDark = Color(0xFF2A3038)
val PomniPrimaryDark = Color(0xFFEDF0F4)
val PomniOnPrimaryDark = Color(0xFF0F1215)
val PomniDangerDark = Color(0xFFFF8A80)
val PomniMutedDark = PomniTextSecondaryDark

// Псевдонимы старого тёмного набора (для совместимости имён).
val PomniSurfaceCoolLight = PomniCoolLightSurface
val PomniSurfaceDarkAlias = PomniSurfaceDark

// ---- Тепловая карта аналитики ----
val PomniHeatmapStandard: List<Color> = listOf(
    Color(0xFFF3E9E1), Color(0xFFE8D4C5), Color(0xFFD4B39B), Color(0xFFAD8569), Color(0xFF76513A),
)
val PomniHeatmapLight: List<Color> = listOf(
    Color(0xFFF0EEE9), Color(0xFFE2DCD1), Color(0xFFCDC2B3), Color(0xFF9D8D7B), Color(0xFF5B5148),
)
val PomniHeatmapDark: List<Color> = listOf(
    Color(0xFF1A1E24), Color(0xFF242A32), Color(0xFF2A3038), Color(0xFF7C8695), Color(0xFFA9C6F2),
)
