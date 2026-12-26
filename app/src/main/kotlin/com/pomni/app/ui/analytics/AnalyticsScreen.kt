package com.pomni.app.ui.analytics

import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.foundation.gestures.detectTapGestures

import java.time.temporal.ChronoUnit
import androidx.compose.ui.draw.rotate
import androidx.compose.material3.IconButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Button
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.filter
import androidx.compose.runtime.snapshotFlow
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pomni.app.R
import com.pomni.app.data.TimeFormat
import com.pomni.app.data.db.Reminder
import com.pomni.app.data.db.Topic
import com.pomni.app.data.db.Urgency
import com.pomni.app.data.db.resolvedTopicIds
import com.pomni.app.ui.dayLabelRes
import com.pomni.app.ui.personalization.TopicColors
import com.pomni.app.ui.theme.PomniBackground
import com.pomni.app.ui.theme.PomniCoolLightBackground
import com.pomni.app.ui.formatClockTime
import com.pomni.app.ui.theme.PomniHeatmapDark
import com.pomni.app.ui.theme.PomniHeatmapLight
import com.pomni.app.ui.theme.PomniHeatmapStandard
import com.pomni.app.ui.theme.PomniSpacing
import com.pomni.app.ui.theme.UrgencyColors
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

private val RU = Locale.forLanguageTag("ru")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnalyticsScreen(
    viewModel: AnalyticsViewModel,
    bottomBar: @Composable () -> Unit = {},
    zone: ZoneId = ZoneId.systemDefault(),
    timeFormat: TimeFormat = TimeFormat.HOURS_24,
    nowMillis: Long = System.currentTimeMillis(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val today = remember(zone, nowMillis) {
        Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
    }
    var modeName by rememberSaveable { mutableStateOf(AnalyticsMode.YEAR.name) }
    val mode = AnalyticsMode.valueOf(modeName)
    var selectedYear by rememberSaveable { mutableStateOf(today.year) }
    var yearMenuOpen by remember { mutableStateOf(false) }
    var selectedDayEpoch by rememberSaveable { mutableLongStateOf(today.toEpochDay()) }
    var focusedTopicId by rememberSaveable { mutableStateOf<Long?>(null) }
    // По умолчанию период — текущий месяц: с 1-го числа по сегодня.
    var periodStartEpoch by rememberSaveable { mutableLongStateOf(today.withDayOfMonth(1).toEpochDay()) }
    var periodEndEpoch by rememberSaveable { mutableLongStateOf(today.toEpochDay()) }

    val allReminders = remember(state.active, state.completed) { state.active + state.completed }
    val allCompletions = remember(state.active, state.completed, state.versions, state.topics) {
        analyticsCompletions(state.active, state.completed, state.versions, state.topics)
    }
    val completions = remember(allCompletions, focusedTopicId) {
        if (focusedTopicId == null) allCompletions else allCompletions.filter { it.topicId == focusedTopicId }
    }
    val heatColors = analyticsHeatColors()
    // Состояние горизонтальной ленты активности живёт на уровне экрана, а не элемента LazyColumn:
    // при прокрутке вниз карточка выпадает из композиции, и её позиция не должна сбрасываться.
    val heatmapScrollState = rememberScrollState()
    val barColor = analyticsBarColor()
    val selectedDate = selectedDayEpoch.takeIf { it != Long.MIN_VALUE }?.let(LocalDate::ofEpochDay)
    val periodRange: Pair<LocalDate, LocalDate>? = if (
        periodStartEpoch == Long.MIN_VALUE || periodEndEpoch == Long.MIN_VALUE
    ) {
        null
    } else {
        LocalDate.ofEpochDay(periodStartEpoch) to LocalDate.ofEpochDay(periodEndEpoch)
    }
    val periodStart = periodRange?.first
    val periodEnd = periodRange?.second
    val timeFormatter = remember(timeFormat) {
        if (timeFormat == TimeFormat.HOURS_24) {
            DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)
        } else {
            DateTimeFormatter.ofPattern("h:mm a", Locale.US)
        }
    }

    val activeYears = remember(today, allReminders, completions) {
        val years = (today.year - 3..today.year).toMutableSet()
        allReminders.forEach { years += Instant.ofEpochMilli(it.createdAtUtc).atZone(zone).year }
        completions.forEach { years += Instant.ofEpochMilli(it.completedAtUtc).atZone(zone).year }
        years.filter { it <= today.year }.sortedDescending()
    }


    val yearStart = remember(selectedYear) { LocalDate.of(selectedYear, 1, 1) }
    val yearEnd = remember(selectedYear) { LocalDate.of(selectedYear, 12, 31) }
    val yearHeatmap = remember(selectedYear, today, completions, zone) {
        buildYearHeatmap(selectedYear, today, completions, zone)
    }
    val yearStats = remember(yearStart, yearEnd, nowMillis, state) {
        analyticsStats(yearStart, yearEnd, nowMillis, completions, state.active, allReminders, state.versions, zone)
    }
    val yearShares = remember(yearStart, yearEnd, completions, zone) {
        categoryShares(completions, yearStart, yearEnd, zone)
    }
    val yearInsights = remember(yearStart, yearEnd, completions, zone) {
        computeInsights(yearStart, yearEnd, completions, zone)
    }
    val yearDetail = selectedDate?.let { date ->
        dayDetail(date, completions, allReminders, zone)
    }
    val (weekStart, weekEnd) = remember(today) { weekRange(today) }
    val weekCounts = remember(completions, weekStart, weekEnd, zone) {
        completedCountByDate(completions, weekStart, weekEnd, zone)
    }
    val weekStats = remember(weekStart, weekEnd, nowMillis, state) {
        analyticsStats(weekStart, weekEnd, nowMillis, completions, state.active, allReminders, state.versions, zone)
    }
    val weekShares = remember(completions, weekStart, weekEnd, zone) {
        categoryShares(completions, weekStart, weekEnd, zone)
    }
    val weekInsights = remember(completions, weekStart, weekEnd, zone) {
        computeInsights(weekStart, weekEnd, completions, zone)
    }
    val month = remember(today) { YearMonth.from(today) }
    val monthStart = month.atDay(1)
    val monthEnd = month.atEndOfMonth()
    val monthCounts = remember(completions, monthStart, monthEnd, zone) {
        completedCountByDate(completions, monthStart, monthEnd, zone)
    }
    val monthStats = remember(monthStart, monthEnd, nowMillis, state) {
        analyticsStats(monthStart, monthEnd, nowMillis, completions, state.active, allReminders, state.versions, zone)
    }
    val monthShares = remember(completions, monthStart, monthEnd, zone) {
        categoryShares(completions, monthStart, monthEnd, zone)
    }
    val periodStats = if (periodStart != null && periodEnd != null) {
        remember(periodStart, periodEnd, nowMillis, state) {
            analyticsStats(periodStart, periodEnd, nowMillis, completions, state.active, allReminders, state.versions, zone)
        }
    } else null
    val periodShares = if (periodStart != null && periodEnd != null) {
        remember(completions, periodStart, periodEnd, zone) {
            categoryShares(completions, periodStart, periodEnd, zone)
        }
    } else null
    val periodInsights = if (periodStart != null && periodEnd != null) {
        remember(completions, periodStart, periodEnd, zone) {
            computeInsights(periodStart, periodEnd, completions, zone)
        }
    } else null

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = bottomBar,
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 18.dp, end = 14.dp, top = 6.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.analytics_title),
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("analytics_title"),
                )
                Box {
                    Row(
                        modifier = Modifier
                            .height(36.dp)
                            .clip(RoundedCornerShape(percent = 50))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(percent = 50))
                            .clickable { yearMenuOpen = true }
                            .padding(horizontal = 12.dp)
                            .testTag("analytics_year_chip"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_calendar),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = (if (mode == AnalyticsMode.YEAR) selectedYear else today.year).toString(),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, fontSize = 13.sp),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Icon(
                            painter = painterResource(R.drawable.ic_chevron_right),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .size(16.dp)
                                .clip(CircleShape),
                        )
                    }
                    DropdownMenu(
                        expanded = yearMenuOpen,
                        onDismissRequest = { yearMenuOpen = false },
                    ) {
                        activeYears.forEach { year ->
                            DropdownMenuItem(
                                text = { Text(year.toString()) },
                                onClick = {
                                    yearMenuOpen = false
                                    selectedYear = year
                                    modeName = AnalyticsMode.YEAR.name
                                    selectedDayEpoch = if (year == today.year) today.toEpochDay() else Long.MIN_VALUE
                                },
                            )
                        }
                    }
                }
            }

            ModeTabs(selected = mode, onSelect = { modeName = it.name })

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .testTag("analytics_list"),
                contentPadding = PaddingValues(
                    start = 14.dp,
                    end = 14.dp,
                    top = PomniSpacing.xs,
                    bottom = 96.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (focusedTopicId != null) {
                    item(key = "focus_bar") {
                        val focusName = state.topics.firstOrNull { it.id == focusedTopicId }?.name
                            ?: stringResource(R.string.analytics_no_category)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(percent = 50))
                                .background(MaterialTheme.colorScheme.primaryContainer)
                                .padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.analytics_focus_filter, focusName),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(
                                onClick = { focusedTopicId = null },
                                modifier = Modifier.testTag("analytics_focus_reset"),
                            ) {
                                Text(stringResource(R.string.analytics_focus_reset))
                            }
                        }
                    }
                }
                when (mode) {
                    AnalyticsMode.YEAR -> {
                        item(key = "heatmap") {
                            YearHeatmapCard(
                                heatmap = yearHeatmap,
                                selectedDate = selectedDate,
                                heatColors = heatColors,
                                scrollState = heatmapScrollState,
                                onSelectDate = { selectedDayEpoch = it.toEpochDay() },
                            )
                        }
                        item(key = "stats") { MetricsRow(yearStats) }
                        item(key = "categories") { CategoryCard(yearShares, focusedTopicId, { focusedTopicId = if (focusedTopicId == it) null else it }) }
                        yearDetail?.let { detail ->
                            item(key = "day_detail") {
                                DayDetailCard(detail = detail, zone = zone, timeFormatter = timeFormatter)
                            }
                        }
                        item(key = "insights") { InsightsCard(yearInsights, timeFormat = timeFormat) }
                    }
                    AnalyticsMode.WEEK -> {
                        item(key = "week_bars") {
                            WeekBarsCard(
                                weekStart = weekStart,
                                weekEnd = weekEnd,
                                counts = weekCounts,
                                barColor = barColor,
                            )
                        }
                        item(key = "stats") { MetricsRow(weekStats) }
                        item(key = "week_insights") { InsightsCard(weekInsights, showComparison = false, timeFormat = timeFormat) }
                        item(key = "categories") { CategoryCard(weekShares, focusedTopicId, { focusedTopicId = if (focusedTopicId == it) null else it }) }
                    }
                    AnalyticsMode.MONTH -> {
                        item(key = "month_grid") {
                            MonthGridCard(
                                month = month,
                                counts = monthCounts,
                                heatColors = heatColors,
                                today = today,
                                selectedDate = selectedDate,
                                onSelectDate = { selectedDayEpoch = it.toEpochDay() },
                            )
                        }
                        item(key = "stats") { MetricsRow(monthStats) }
                        item(key = "categories") { CategoryCard(monthShares, focusedTopicId, { focusedTopicId = if (focusedTopicId == it) null else it }) }
                    }
                    AnalyticsMode.PERIOD -> {
                        item(key = "period_picker") {
                            PeriodPickerCard(
                                start = periodStart,
                                end = periodEnd,
                                today = today,
                                onApply = { newStart, newEnd ->
                                    periodStartEpoch = newStart.toEpochDay()
                                    periodEndEpoch = newEnd.toEpochDay()
                                },
                                onClear = {
                                    periodStartEpoch = Long.MIN_VALUE
                                    periodEndEpoch = Long.MIN_VALUE
                                },
                            )
                        }
                        if (periodStats != null && periodShares != null && periodInsights != null) {
                            item(key = "stats") { MetricsRow(periodStats) }
                            item(key = "categories") { CategoryCard(periodShares, focusedTopicId, { focusedTopicId = if (focusedTopicId == it) null else it }) }
                            item(key = "insights") { InsightsCard(periodInsights, timeFormat = timeFormat) }
                        } else {
                            item(key = "period_empty") {
                                AnalyticsCard(modifier = Modifier.testTag("analytics_period_empty")) {
                                    Text(
                                        text = stringResource(R.string.analytics_period_empty_hint),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

}

@Composable
private fun analyticsHeatColors(): List<Color> {
    val background = MaterialTheme.colorScheme.background
    return when {
        background.luminance() < 0.5f -> PomniHeatmapDark
        background == PomniBackground -> PomniHeatmapStandard
        else -> PomniHeatmapLight
    }
}

@Composable
private fun analyticsBarColor(): Color {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    return if (dark) UrgencyColors.accent(Urgency.NORMAL) else MaterialTheme.colorScheme.primary
}

@Composable
private fun categoryColor(colorKey: String?): Color =
    if (colorKey != null) TopicColors.accent(colorKey) else MaterialTheme.colorScheme.outline

@Composable
private fun ModeTabs(selected: AnalyticsMode, onSelect: (AnalyticsMode) -> Unit) {
    val options = listOf(
        AnalyticsMode.WEEK to stringResource(R.string.analytics_mode_week),
        AnalyticsMode.MONTH to stringResource(R.string.analytics_mode_month),
        AnalyticsMode.YEAR to stringResource(R.string.analytics_mode_year),
        AnalyticsMode.PERIOD to stringResource(R.string.analytics_mode_period),
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(percent = 50))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(4.dp)
            .testTag("analytics_mode_tabs"),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        options.forEach { (mode, label) ->
            val isSelected = mode == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(38.dp)
                    .clip(RoundedCornerShape(percent = 50))
                    .background(if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent)
                    .clickable { onSelect(mode) }
                    .testTag("analytics_mode_${mode.name.lowercase()}"),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontSize = 13.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                    ),
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun AnalyticsCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .shadow(1.dp, RoundedCornerShape(21.dp))
            .clip(RoundedCornerShape(21.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(21.dp))
            .padding(13.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        content()
    }
}

@Composable
private fun CardHeader(title: String, trailing: String? = null) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontSize = 15.sp),
            modifier = Modifier.weight(1f),
        )
        if (!trailing.isNullOrEmpty()) {
            Text(
                text = trailing,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun YearHeatmapCard(
    heatmap: YearHeatmap,
    selectedDate: LocalDate?,
    heatColors: List<Color>,
    scrollState: ScrollState,
    onSelectDate: (LocalDate) -> Unit,
) {
    // Прокручиваем к актуальным неделям один раз при смене года/размере ленты,
    // а не при каждом возврате карточки в композицию — иначе лента дёргается.
    LaunchedEffect(heatmap.year, heatmap.weeks.size) {
        snapshotFlow { scrollState.maxValue }.filter { it > 0 }.first()
        scrollState.scrollTo(scrollState.maxValue)
    }
    AnalyticsCard(modifier = Modifier.testTag("analytics_heatmap_card")) {
        CardHeader(
            title = stringResource(R.string.analytics_activity),
            trailing = stringResource(R.string.analytics_swipe_hint),
        )
        Row(modifier = Modifier.fillMaxWidth()) {
            val weekdayLabels = mapOf(
                0 to stringResource(dayLabelRes(DayOfWeek.MONDAY)),
                2 to stringResource(dayLabelRes(DayOfWeek.WEDNESDAY)),
                4 to stringResource(dayLabelRes(DayOfWeek.FRIDAY)),
                6 to stringResource(dayLabelRes(DayOfWeek.SUNDAY)),
            )
            Column(modifier = Modifier.width(24.dp)) {
                Spacer(modifier = Modifier.height(18.dp))
                (0..6).forEach { row ->
                    Box(
                        modifier = Modifier
                            .height(23.dp)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Text(
                            text = weekdayLabels[row].orEmpty(),
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            // Одна Canvas-лента вместо сотен Box-ячеек: при возврате карточки в LazyColumn
            // нет повторного создания 370+ composable-узлов и микрофриза при прокрутке вверх.
            val textMeasurer = rememberTextMeasurer()
            val labelStyle = MaterialTheme.typography.bodySmall.copy(
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val unselectedBorder = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
            val selectedBorder = MaterialTheme.colorScheme.primary
            Box(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(scrollState),
            ) {
                Canvas(
                    modifier = Modifier
                        .width((heatmap.weeks.size * 24).dp)
                        .height(179.dp)
                        .testTag("heatmap_canvas")
                        .pointerInput(heatmap.weeks) {
                            val weekWidthPx = 24.dp.toPx()
                            val headerPx = 18.dp.toPx()
                            val stepPx = 23.dp.toPx()
                            detectTapGestures { pos ->
                                val weekIndex = (pos.x / weekWidthPx).toInt()
                                val row = ((pos.y - headerPx) / stepPx).toInt()
                                val day = heatmap.weeks.getOrNull(weekIndex)?.days?.getOrNull(row)
                                if (day != null) onSelectDate(day.date)
                            }
                        },
                ) {
                    val weekWidthPx = 24.dp.toPx()
                    val headerPx = 18.dp.toPx()
                    val cellPx = 20.dp.toPx()
                    val stepPx = 23.dp.toPx()
                    val xPad = (weekWidthPx - cellPx) / 2f
                    val corner = CornerRadius(5.dp.toPx())
                    heatmap.weeks.forEachIndexed { weekIndex, week ->
                        val x = weekIndex * weekWidthPx
                        week.monthLabel?.let { label ->
                            drawText(
                                textMeasurer = textMeasurer,
                                text = label,
                                topLeft = Offset(x, 0f),
                                style = labelStyle,
                            )
                        }
                        week.days.forEachIndexed { rowIndex, day ->
                            if (day != null) {
                                val y = headerPx + rowIndex * stepPx
                                val level = heatLevel(day.count)
                                val selected = day.date == selectedDate
                                drawRoundRect(
                                    color = heatColors[level],
                                    topLeft = Offset(x + xPad, y),
                                    size = Size(cellPx, cellPx),
                                    cornerRadius = corner,
                                )
                                drawRoundRect(
                                    color = if (selected) selectedBorder else unselectedBorder,
                                    topLeft = Offset(x + xPad, y),
                                    size = Size(cellPx, cellPx),
                                    cornerRadius = corner,
                                    style = Stroke(width = if (selected) 2.dp.toPx() else 1.dp.toPx()),
                                )
                            }
                        }
                    }
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Text(
                text = stringResource(R.string.analytics_less),
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            heatColors.forEach { color ->
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(color)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f), RoundedCornerShape(3.dp)),
                )
            }
            Text(
                text = stringResource(R.string.analytics_more),
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        val dateFormatter = remember { DateTimeFormatter.ofPattern("d MMMM", RU) }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (selectedDate != null) {
                Text(
                    text = selectedDate.format(dateFormatter),
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = stringResource(
                        R.string.analytics_selected_day_count,
                        heatmap.counts[selectedDate] ?: 0,
                    ),
                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                )
            } else {
                Text(
                    text = stringResource(R.string.analytics_select_day),
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Text(
            text = stringResource(R.string.analytics_year_grid_note),
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun DayDetailCard(
    detail: DayAnalyticsDetail,
    zone: ZoneId,
    timeFormatter: DateTimeFormatter,
) {
    val dateFormatter = remember { DateTimeFormatter.ofPattern("d MMMM, EEEE", RU) }
    AnalyticsCard(modifier = Modifier.testTag("analytics_day_detail")) {
        val title = detail.date.format(dateFormatter)
            .replaceFirstChar { it.titlecase(RU) }
        CardHeader(title = title)
        Text(
            text = stringResource(
                R.string.analytics_day_summary,
                detail.completed.size,
                detail.created.size,
            ),
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (detail.completed.isEmpty()) {
            Text(
                text = stringResource(R.string.analytics_day_no_tasks),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            detail.completed.forEach { event ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = event.title.ifBlank { stringResource(R.string.analytics_untitled) },
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = Instant.ofEpochMilli(event.completedAtUtc).atZone(zone)
                            .format(timeFormatter),
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun MetricsRow(stats: AnalyticsStats) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("analytics_metrics"),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        MetricCard(
            iconRes = R.drawable.ic_check,
            value = stats.completed.toString(),
            label = stringResource(R.string.analytics_completed),
            modifier = Modifier.weight(1f),
        )
        MetricCard(
            iconRes = R.drawable.ic_calendar,
            value = stats.created.toString(),
            label = stringResource(R.string.analytics_created),
            modifier = Modifier.weight(1f),
        )
        MetricCard(
            iconRes = R.drawable.ic_analytics,
            value = stats.progressPercent?.let { "$it%" } ?: "—",
            label = stringResource(R.string.analytics_progress),
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun MetricCard(
    @DrawableRes iconRes: Int,
    value: String,
    label: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .shadow(1.dp, RoundedCornerShape(17.dp))
            .clip(RoundedCornerShape(17.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(17.dp))
            .padding(horizontal = 9.dp, vertical = 11.dp),
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(17.dp),
        )
        Spacer(modifier = Modifier.height(5.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge.copy(
                fontSize = 21.sp,
                lineHeight = 24.sp,
                fontWeight = FontWeight.Bold,
            ),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun CategoryCard(
    shares: List<CategoryShare>,
    focusedTopicId: Long? = null,
    onCategoryClick: (Long?) -> Unit = {},
) {
    AnalyticsCard(modifier = Modifier.testTag("analytics_categories")) {
        val total = shares.sumOf { it.count }
        CardHeader(
            title = stringResource(R.string.analytics_categories_title),
            trailing = if (total > 0) stringResource(R.string.analytics_categories_total, total) else null,
        )
        if (shares.isEmpty()) {
            Text(
                text = stringResource(R.string.analytics_no_data),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            val displayShares = shares
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier.size(104.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    val surface = MaterialTheme.colorScheme.surface
                    val colors = displayShares.map { categoryColor(it.colorKey) }
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        var start = -90f
                        displayShares.forEachIndexed { index, share ->
                            val sweep = if (total > 0) 360f * share.count / total.toFloat() else 0f
                            drawArc(
                                color = colors[index],
                                startAngle = start,
                                sweepAngle = sweep,
                                useCenter = true,
                            )
                            start += sweep
                        }
                        drawCircle(color = surface, radius = size.minDimension * 0.31f)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = total.toString(),
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold, fontSize = 19.sp),
                        )
                        Text(
                            text = stringResource(R.string.analytics_deals_short),
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    displayShares.forEach { share ->
                        val isFocused = focusedTopicId != null && focusedTopicId == share.topicId
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onCategoryClick(share.topicId) }
                                .then(
                                    if (isFocused) {
                                        Modifier.background(MaterialTheme.colorScheme.primaryContainer)
                                    } else {
                                        Modifier
                                    },
                                )
                                .padding(horizontal = 4.dp, vertical = 3.dp)
                                .testTag("analytics_category_${share.topicId ?: "none"}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(categoryColor(share.colorKey)),
                            )
                            Text(
                                text = share.name ?: stringResource(R.string.analytics_no_category),
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = "${share.percent}%",
                                style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InsightsCard(
    insights: AnalyticsInsights,
    showComparison: Boolean = true,
    timeFormat: TimeFormat = TimeFormat.HOURS_24,
) {
    AnalyticsCard(modifier = Modifier.testTag("analytics_insights")) {
        CardHeader(title = stringResource(R.string.analytics_insights_title))
        if (!insights.hasEnoughData) {
            InsightRow(
                iconRes = R.drawable.ic_analytics,
                title = stringResource(R.string.analytics_insights_title),
                subtitle = stringResource(R.string.analytics_not_enough),
            )
            return@AnalyticsCard
        }
        insights.peakTimeBucket?.let { bucket ->
            val (nameRes, startHour, endHour) = when (bucket) {
                PeakTimeBucket.NIGHT -> Triple(R.string.analytics_bucket_night_name, 22, 6)
                PeakTimeBucket.MORNING -> Triple(R.string.analytics_bucket_morning_name, 6, 12)
                PeakTimeBucket.DAY -> Triple(R.string.analytics_bucket_day_name, 12, 17)
                PeakTimeBucket.EVENING -> Triple(R.string.analytics_bucket_evening_name, 17, 22)
            }
            val label = stringResource(
                R.string.analytics_bucket_range,
                stringResource(nameRes),
                formatClockTime(startHour, 0, timeFormat),
                formatClockTime(endHour, 0, timeFormat),
            )
            InsightRow(
                iconRes = R.drawable.ic_clock,
                title = stringResource(R.string.analytics_insight_peak_time, label),
                subtitle = stringResource(R.string.analytics_insight_peak_time_sub),
            )
        }
        insights.peakWeekday?.let { day ->
            InsightRow(
                iconRes = R.drawable.ic_calendar,
                title = stringResource(R.string.analytics_insight_peak_day, weekdayFullName(day)),
                subtitle = stringResource(R.string.analytics_insight_peak_day_sub, insights.peakWeekdayCount),
            )
        }
        if (showComparison && insights.comparisonPercent != null) {
            val delta = insights.comparisonPercent
            val title = if (delta >= 0) {
                stringResource(R.string.analytics_insight_growth, delta)
            } else {
                stringResource(R.string.analytics_insight_decline, delta)
            }
            InsightRow(
                iconRes = R.drawable.ic_analytics,
                title = title,
                subtitle = stringResource(R.string.analytics_insight_compare_sub),
            )
        }
    }
}

@Composable
private fun InsightRow(
    @DrawableRes iconRes: Int,
    title: String,
    subtitle: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(15.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .padding(top = 1.dp)
                .size(19.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun weekdayFullName(day: DayOfWeek): String {
    val formatter = remember { DateTimeFormatter.ofPattern("EEEE", RU) }
    // 5 января 2026 — понедельник: используем как опорную дату для названия дня недели.
    val date = remember(day) { LocalDate.of(2026, 1, 5).plusDays((day.value - 1).toLong()) }
    return date.format(formatter).replaceFirstChar { it.titlecase(RU) }
}

@Composable
private fun WeekBarsCard(
    weekStart: LocalDate,
    weekEnd: LocalDate,
    counts: Map<LocalDate, Int>,
    barColor: Color,
) {
    val weekTitle = remember(weekStart, weekEnd) { formatDateRange(weekStart, weekEnd) }
    AnalyticsCard(modifier = Modifier.testTag("analytics_week_bars")) {
        CardHeader(
            title = weekTitle.replaceFirstChar { it.titlecase(RU) },
            trailing = stringResource(R.string.analytics_week_this),
        )
        val maxValue = (counts.values.maxOrNull() ?: 0).coerceAtLeast(1)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(142.dp)
                .padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            (0L..6L).forEach { offset ->
                val day = weekStart.plusDays(offset)
                val count = counts[day] ?: 0
                val barHeight = if (count <= 0) 4.dp else (96f * count / maxValue).dp.coerceAtLeast(6.dp)
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Bottom,
                ) {
                    if (count > 0) {
                        Text(
                            text = count.toString(),
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                    }
                    Box(
                        modifier = Modifier
                            .width(20.dp)
                            .height(barHeight)
                            .clip(RoundedCornerShape(topStart = 7.dp, topEnd = 7.dp, bottomStart = 3.dp, bottomEnd = 3.dp))
                            .background(if (count <= 0) MaterialTheme.colorScheme.surfaceVariant else barColor),
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = dayLabelShort(day.dayOfWeek),
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "0",
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(R.string.analytics_chart_caption),
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = maxValue.toString(),
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun dayLabelShort(day: DayOfWeek): String =
    stringResource(dayLabelRes(day))

@Composable
private fun MonthGridCard(
    month: YearMonth,
    counts: Map<LocalDate, Int>,
    heatColors: List<Color>,
    today: LocalDate,
    selectedDate: LocalDate?,
    onSelectDate: (LocalDate) -> Unit,
) {
    val monthTitle = remember(month) {
        month.format(DateTimeFormatter.ofPattern("LLLL yyyy", RU))
            .replaceFirstChar { it.titlecase(RU) }
    }
    val dayNumbers = remember(month) { buildMonthDays(month) }
    AnalyticsCard(modifier = Modifier.testTag("analytics_month_grid")) {
        CardHeader(
            title = monthTitle,
            trailing = stringResource(R.string.analytics_month_label),
        )
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(modifier = Modifier.fillMaxWidth()) {
                (1..7).forEach { dow ->
                    Text(
                        text = dayLabelShort(DayOfWeek.of(dow)),
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            dayNumbers.chunked(7).forEach { week ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    for (index in 0 until 7) {
                        val date = week.getOrNull(index)
                        if (date == null) {
                            Spacer(modifier = Modifier.weight(1f))
                        } else {
                            val count = counts[date] ?: 0
                            val level = heatLevel(count)
                            val isSelected = date == selectedDate
                            val isToday = date == today
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(34.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(heatColors[level])
                                    .border(
                                        width = if (isSelected) 2.dp else 1.dp,
                                        color = when {
                                            isSelected -> MaterialTheme.colorScheme.primary
                                            isToday -> MaterialTheme.colorScheme.primary
                                            else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                                        },
                                        shape = RoundedCornerShape(9.dp),
                                    )
                                    .clickable { onSelectDate(date) }
                                    .testTag("analytics_month_day_${date.dayOfMonth}"),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = date.dayOfMonth.toString(),
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Text(
                text = stringResource(R.string.analytics_less),
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            heatColors.forEach { color ->
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(color)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f), RoundedCornerShape(3.dp)),
                )
            }
            Text(
                text = stringResource(R.string.analytics_more),
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun PeriodPickerCard(
    start: LocalDate?,
    end: LocalDate?,
    today: LocalDate,
    onApply: (LocalDate, LocalDate) -> Unit,
    onClear: () -> Unit,
) {
    var draftStart by remember(start, end) { mutableStateOf(start) }
    var draftEnd by remember(start, end) { mutableStateOf<LocalDate?>(end) }
    var displayedMonth by remember(start, end) {
        mutableStateOf(YearMonth.from(end ?: start ?: today))
    }
    val dateFormatter = remember { DateTimeFormatter.ofPattern("dd.MM.yyyy", Locale.ROOT) }
    val monthFormatter = remember { DateTimeFormatter.ofPattern("LLLL yyyy", RU) }
    val daysCount = if (draftStart != null && draftEnd != null) {
        ChronoUnit.DAYS.between(draftStart, draftEnd).toInt() + 1
    } else null
    AnalyticsCard(modifier = Modifier.testTag("analytics_period_picker")) {
        CardHeader(
            title = stringResource(R.string.analytics_period_title),
            trailing = when {
                daysCount != null -> stringResource(R.string.analytics_period_selected, daysCount)
                draftEnd == null && draftStart != null -> stringResource(R.string.analytics_period_pick_end)
                else -> stringResource(R.string.analytics_period_pick_start)
            },
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(15.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(4.dp)
                    .testTag("analytics_period_start"),
            ) {
                Text(
                    text = stringResource(R.string.analytics_period_start),
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = draftStart?.format(dateFormatter) ?: stringResource(R.string.analytics_period_empty),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                )
            }
            Icon(
                painter = painterResource(R.drawable.ic_chevron_right),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(4.dp)
                    .testTag("analytics_period_end"),
            ) {
                Text(
                    text = stringResource(R.string.analytics_period_end),
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = draftEnd?.format(dateFormatter) ?: stringResource(R.string.analytics_period_empty),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            listOf(
                7 to stringResource(R.string.analytics_preset_7),
                30 to stringResource(R.string.analytics_preset_30),
                90 to stringResource(R.string.analytics_preset_90),
            ).forEach { (presetDays, label) ->
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .clip(RoundedCornerShape(percent = 50))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .clickable {
                            val range = periodRange(today, presetDays)
                            draftStart = range.first
                            draftEnd = range.second
                            displayedMonth = YearMonth.from(range.second)
                            onApply(range.first, range.second)
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .testTag("analytics_preset_$presetDays"),
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            IconButton(
                onClick = { displayedMonth = displayedMonth.minusMonths(1) },
                modifier = Modifier.testTag("analytics_period_prev_month"),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_chevron_right),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .size(20.dp)
                        .rotate(180f),
                )
            }
            Text(
                text = displayedMonth.format(monthFormatter).replaceFirstChar { it.titlecase(RU) },
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = { displayedMonth = displayedMonth.plusMonths(1) },
                modifier = Modifier.testTag("analytics_period_next_month"),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_chevron_right),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(modifier = Modifier.fillMaxWidth()) {
                (1..7).forEach { dow ->
                    Text(
                        text = dayLabelShort(DayOfWeek.of(dow)),
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            val monthDays = buildMonthDays(displayedMonth)
            monthDays.chunked(7).forEach { week ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    for (index in 0 until 7) {
                        val date = week.getOrNull(index)
                        if (date == null) {
                            Spacer(modifier = Modifier.weight(1f))
                        } else {
                            val rangeStart = draftStart
                            val rangeEnd = draftEnd
                            val isStart = rangeStart != null && date == rangeStart
                            val isEnd = rangeEnd != null && date == rangeEnd
                            val isBoundary = isStart || isEnd
                            val inRange = rangeStart != null && rangeEnd != null &&
                                !date.isBefore(rangeStart) && !date.isAfter(rangeEnd)
                            val isToday = date == today
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(40.dp)
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(
                                        when {
                                            isBoundary -> MaterialTheme.colorScheme.primary
                                            inRange -> MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                            else -> Color.Transparent
                                        },
                                    )
                                    .border(
                                        width = if (isToday && !isBoundary) 1.5.dp else 1.dp,
                                        color = when {
                                            isToday && !isBoundary -> MaterialTheme.colorScheme.primary
                                            !isBoundary && !inRange -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                                            else -> Color.Transparent
                                        },
                                        shape = RoundedCornerShape(11.dp),
                                    )
                                    .clickable {
                                        val startDate = draftStart
                                        if (startDate == null || draftEnd != null) {
                                            draftStart = date
                                            draftEnd = null
                                        } else {
                                            val newStart: LocalDate
                                            val newEnd: LocalDate
                                            if (date.isBefore(startDate)) {
                                                newStart = date
                                                newEnd = startDate
                                            } else {
                                                newStart = startDate
                                                newEnd = date
                                            }
                                            draftStart = newStart
                                            draftEnd = newEnd
                                            onApply(newStart, newEnd)
                                        }
                                    }
                                    .testTag("analytics_period_day_${date}"),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = date.dayOfMonth.toString(),
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontSize = 13.sp,
                                        fontWeight = if (isBoundary) FontWeight.Bold else FontWeight.Medium,
                                    ),
                                    color = if (isBoundary) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }
            }
        }
        TextButton(
            onClick = {
                draftStart = null
                draftEnd = null
                displayedMonth = YearMonth.from(today)
                onClear()
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("analytics_period_clear"),
        ) {
            Text(
                text = stringResource(R.string.analytics_period_clear),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
