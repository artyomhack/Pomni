package com.pomni.app.ui.edit

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.pomni.app.R
import com.pomni.app.data.TimeFormat
import com.pomni.app.ui.calendar.monthGrid
import com.pomni.app.ui.formatClockTime
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlin.math.abs
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

fun hours24(): List<Int> = (0..23).toList()

fun minutes60(): List<Int> = (0..59).toList()

fun combineHourMinute(hour: Int, minute: Int): Int = hour * 60 + minute

@Composable
fun PomniDatePickerDialog(
    initialDate: LocalDate,
    today: LocalDate,
    onSelect: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
    allowPastDates: Boolean = false,
) {
    var displayedMonth by remember { mutableStateOf(YearMonth.from(initialDate)) }
    val monthFormatter = remember { DateTimeFormatter.ofPattern("LLLL yyyy", Locale("ru")) }
    val dayTagFormatter = remember { DateTimeFormatter.BASIC_ISO_DATE }
    val days = remember(displayedMonth) { monthGrid(displayedMonth) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .testTag("date_dialog"),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(R.string.date_picker_title),
                    style = MaterialTheme.typography.titleLarge,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.calendar_prev_symbol),
                        style = MaterialTheme.typography.headlineMedium,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable { displayedMonth = displayedMonth.minusMonths(1) }
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                            .testTag("date_prev_month"),
                    )
                    Text(
                        text = displayedMonth.atDay(1).format(monthFormatter).replaceFirstChar { it.uppercase() },
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = stringResource(R.string.calendar_next_symbol),
                        style = MaterialTheme.typography.headlineMedium,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable { displayedMonth = displayedMonth.plusMonths(1) }
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                            .testTag("date_next_month"),
                    )
                }
                Row(modifier = Modifier.fillMaxWidth()) {
                    java.time.DayOfWeek.entries.forEach { dow ->
                        Text(
                            text = stringResource(com.pomni.app.ui.dayLabelRes(dow)),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                days.chunked(7).forEach { week ->
                    Row(modifier = Modifier.fillMaxWidth()) {
                        week.forEach { day ->
                            Box(
                                modifier = Modifier.weight(1f),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (day != null) {
                                    val enabled = allowPastDates || !day.isBefore(today)
                                    val selected = day == initialDate
                                    val isToday = day == today
                                    Text(
                                        text = day.dayOfMonth.toString(),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = when {
                                            // Прошедший выбранный день не заливаем тёмным primary:
                                            // в форме старого напоминания он выглядел чёрным пятном.
                                            selected && enabled -> MaterialTheme.colorScheme.onPrimary
                                            selected -> MaterialTheme.colorScheme.onPrimaryContainer
                                            !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                            else -> MaterialTheme.colorScheme.onSurface
                                        },
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier
                                            .padding(2.dp)
                                            .clip(CircleShape)
                                            .background(
                                                when {
                                                    selected && enabled -> MaterialTheme.colorScheme.primary
                                                    selected -> MaterialTheme.colorScheme.primaryContainer
                                                    else -> MaterialTheme.colorScheme.surfaceVariant
                                                },
                                            )
                                            .then(
                                                when {
                                                    isToday && !selected -> Modifier.border(
                                                        1.5.dp,
                                                        MaterialTheme.colorScheme.primary,
                                                        CircleShape,
                                                    )
                                                    selected && !enabled -> Modifier.border(
                                                        1.5.dp,
                                                        MaterialTheme.colorScheme.outline,
                                                        CircleShape,
                                                    )
                                                    else -> Modifier
                                                },
                                            )
                                            .clickable(enabled = enabled) { onSelect(day) }
                                            .padding(horizontal = 8.dp, vertical = 6.dp)
                                            .testTag("date_dialog_day_${dayTagFormatter.format(day)}"),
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

private const val WHEEL_CYCLES = 1000

@Composable
fun WheelColumn(
    values: List<Int>,
    selected: Int,
    onSelect: (Int) -> Unit,
    tagPrefix: String,
) {
    val size = values.size
    val virtualCount = size * WHEEL_CYCLES
    val selectedIndex = values.indexOf(selected).coerceIn(0, size - 1)
    val initialIndex = ((virtualCount / 2) / size) * size + selectedIndex
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = initialIndex)
    val flingBehavior = rememberSnapFlingBehavior(lazyListState = listState, snapPosition = SnapPosition.Center)
    val currentSelected by rememberUpdatedState(selected)
    val currentOnSelect by rememberUpdatedState(onSelect)

    // Центральный элемент определяется по фактическому положению элементов,
    // а не по firstVisibleItemIndex: из-за contentPadding первый видимый элемент
    // может быть выше центрального и выбор «откатывался» к предыдущему значению.
    val centeredIndex by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val viewportCenter = (info.viewportStartOffset + info.viewportEndOffset) / 2
            info.visibleItemsInfo.minByOrNull { item ->
                abs(item.offset + item.size / 2 - viewportCenter)
            }?.index
        }
    }

    LaunchedEffect(listState, size) {
        snapshotFlow { centeredIndex }
            .filterNotNull()
            .distinctUntilChanged()
            .collect { index ->
                val value = values[index % size]
                if (value != currentSelected) currentOnSelect(value)
            }
    }
    LaunchedEffect(selected, size) {
        val centerIndex = centeredIndex ?: return@LaunchedEffect
        val targetIndex = values.indexOf(selected)
        if (targetIndex >= 0 &&
            centerIndex % size != targetIndex &&
            !listState.isScrollInProgress
        ) {
            val forward = (targetIndex - centerIndex % size + size) % size
            val delta = if (forward > size / 2) forward - size else forward
            listState.scrollToItem(centerIndex + delta)
        }
    }

    Box(
        modifier = Modifier
            .height(200.dp)
            .width(72.dp),
    ) {
        LazyColumn(
            state = listState,
            flingBehavior = flingBehavior,
            contentPadding = PaddingValues(vertical = 78.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("${tagPrefix}wheel"),
        ) {
            items(count = virtualCount, key = { it }) { virtualIndex ->
                val value = values[virtualIndex % size]
                val isSelected = value == selected
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = String.format(Locale.ROOT, "%02d", value),
                        style = if (isSelected) {
                            MaterialTheme.typography.headlineMedium.copy(
                                fontSize = 36.sp,
                                lineHeight = 44.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        } else {
                            MaterialTheme.typography.titleLarge.copy(
                                fontSize = 22.sp,
                                lineHeight = 28.sp,
                                fontWeight = FontWeight.Normal,
                            )
                        },
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                        },
                        modifier = Modifier.testTag(String.format(Locale.ROOT, "%s%02d", tagPrefix, value)),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PomniTimePickerSheet(
    date: LocalDate,
    initialHour: Int,
    initialMinute: Int,
    onConfirm: (hour: Int, minute: Int) -> Unit,
    onDismiss: () -> Unit,
    timeFormat: TimeFormat = TimeFormat.HOURS_24,
) {
    var hour by rememberSaveable { mutableIntStateOf(initialHour) }
    var minute by rememberSaveable { mutableIntStateOf(initialMinute) }
    val dateFormatter = remember { DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.forLanguageTag("ru")) }
    val dateLabel = remember(date) { date.format(dateFormatter) }
    val timeLabel = formatClockTime(hour, minute, timeFormat)
    val is12Hour = timeFormat == TimeFormat.HOURS_12
    val isPm = hour >= 12
    val displayHour = ((hour + 11) % 12) + 1
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 10.dp, bottom = 6.dp)
                    .width(40.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(percent = 50))
                    .background(MaterialTheme.colorScheme.outline),
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp)
                .testTag("time_picker_sheet"),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.time_picker_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = dateLabel,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .testTag("time_picker_close"),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_close),
                        contentDescription = stringResource(R.string.close),
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TimePresetChip(
                    label = "${stringResource(R.string.time_period_morning)} ${formatClockTime(9, 0, timeFormat)}",
                    onClick = { hour = 9; minute = 0 },
                    modifier = Modifier.testTag("time_preset_morning"),
                )
                TimePresetChip(
                    label = "${stringResource(R.string.time_period_day)} ${formatClockTime(14, 0, timeFormat)}",
                    onClick = { hour = 14; minute = 0 },
                    modifier = Modifier.testTag("time_preset_day"),
                )
                TimePresetChip(
                    label = "${stringResource(R.string.time_period_evening)} ${formatClockTime(18, 0, timeFormat)}",
                    onClick = { hour = 18; minute = 0 },
                    modifier = Modifier.testTag("time_preset_evening"),
                )
            }
            if (is12Hour) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TimePeriodChip(
                        label = stringResource(R.string.time_period_am),
                        selected = !isPm,
                        onClick = { hour = hour % 12 },
                        modifier = Modifier.testTag("time_period_am"),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    TimePeriodChip(
                        label = stringResource(R.string.time_period_pm),
                        selected = isPm,
                        onClick = { hour = (hour % 12) + 12 },
                        modifier = Modifier.testTag("time_period_pm"),
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(200.dp)
                    .testTag("time_picker_wheels"),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    WheelColumn(
                        values = if (is12Hour) (1..12).toList() else hours24(),
                        selected = if (is12Hour) displayHour else hour,
                        onSelect = { value ->
                            hour = if (is12Hour) {
                                (value % 12) + if (isPm) 12 else 0
                            } else {
                                value
                            }
                        },
                        tagPrefix = "time_hour_",
                    )
                    Text(
                        text = ":",
                        style = MaterialTheme.typography.headlineLarge.copy(
                            fontSize = 36.sp,
                            lineHeight = 44.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 2.dp),
                    )
                    WheelColumn(
                        values = minutes60(),
                        selected = minute,
                        onSelect = { minute = it },
                        tagPrefix = "time_minute_",
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Button(
                onClick = { onConfirm(hour, minute) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .testTag("time_picker_confirm"),
                shape = RoundedCornerShape(percent = 50),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            ) {
                Text(
                    text = stringResource(R.string.time_picker_done, timeLabel),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@Composable
private fun TimePeriodChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp),
        color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
        modifier = modifier
            .clip(RoundedCornerShape(percent = 50))
            .background(
                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primaryContainer,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 8.dp),
    )
}

@Composable
private fun TimePresetChip(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Пресет — быстрая команда, а не индикатор выбранного времени: колесо может
    // остановиться на 09:00, но кнопка «Утро» не должна подсвечиваться.
    Text(
        text = label,
        style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp),
        color = MaterialTheme.colorScheme.onSurface,
        modifier = modifier
            .clip(RoundedCornerShape(percent = 50))
            .background(MaterialTheme.colorScheme.primaryContainer)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
    )
}
