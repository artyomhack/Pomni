package com.pomni.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private fun pomniTextStyle(fontSize: Int, lineHeight: Int, fontWeight: FontWeight) = TextStyle(
    fontFamily = FontFamily.Default,
    fontWeight = fontWeight,
    fontSize = fontSize.sp,
    lineHeight = lineHeight.sp,
    letterSpacing = 0.sp,
)

val PomniTypography = Typography(
    headlineLarge = pomniTextStyle(32, 38, FontWeight.Bold),
    headlineMedium = pomniTextStyle(28, 34, FontWeight.Bold),
    titleLarge = pomniTextStyle(22, 28, FontWeight.Bold),
    titleMedium = pomniTextStyle(17, 24, FontWeight.Bold),
    bodyLarge = pomniTextStyle(16, 24, FontWeight.Normal),
    bodyMedium = pomniTextStyle(14, 20, FontWeight.Normal),
    bodySmall = pomniTextStyle(12, 16, FontWeight.Normal),
    labelLarge = pomniTextStyle(15, 20, FontWeight.Bold),
    labelMedium = pomniTextStyle(13, 18, FontWeight.Medium),
    labelSmall = pomniTextStyle(11, 14, FontWeight.Medium),
)
