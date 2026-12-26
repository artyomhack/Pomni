package com.pomni.app.ui.theme

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Шкала отступов Pomni: базовая единица 4 dp.
 * В новых и изменяемых экранах отступы берутся отсюда, а не хардкодятся.
 */
object PomniSpacing {
    val xs: Dp = 4.dp
    val sm: Dp = 8.dp
    val md: Dp = 12.dp
    val lg: Dp = 16.dp
    val xl: Dp = 24.dp
    val xxl: Dp = 32.dp
}

enum class PomniWindowClass { COMPACT, MEDIUM, EXPANDED }

data class PomniGridMetrics(
    val columns: Int,
    val margin: Dp,
    val gutter: Dp,
)

fun pomniGridMetrics(width: Dp): PomniGridMetrics = when {
    width < 600.dp -> PomniGridMetrics(columns = 4, margin = PomniSpacing.lg, gutter = PomniSpacing.md)
    width < 840.dp -> PomniGridMetrics(columns = 8, margin = PomniSpacing.xl, gutter = PomniSpacing.lg)
    else -> PomniGridMetrics(columns = 12, margin = PomniSpacing.xl, gutter = PomniSpacing.lg)
}

fun pomniWindowClass(width: Dp): PomniWindowClass = when {
    width < 600.dp -> PomniWindowClass.COMPACT
    width < 840.dp -> PomniWindowClass.MEDIUM
    else -> PomniWindowClass.EXPANDED
}

@Composable
fun rememberPomniWindowClass(): PomniWindowClass =
    pomniWindowClass(LocalConfiguration.current.screenWidthDp.dp)

@Composable
fun rememberPomniGridMetrics(): PomniGridMetrics =
    pomniGridMetrics(LocalConfiguration.current.screenWidthDp.dp)

/** Максимальная ширина контента форм (просмотр, редактирование, персонализация). */
val PomniFormMaxWidth: Dp = 640.dp

/** Центрирует контент формы и ограничивает его ширину 640 dp на больших экранах. */
@Composable
fun PomniFormWidth(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        Box(modifier = Modifier.widthIn(max = PomniFormMaxWidth).fillMaxWidth()) {
            content()
        }
    }
}
