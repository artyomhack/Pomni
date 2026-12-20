package com.pomni.app.ui.edit

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.pomni.app.R
import com.pomni.app.ui.calendar.monthGrid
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
                                            !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                                            selected -> MaterialTheme.colorScheme.onPrimary
                                            else -> MaterialTheme.colorScheme.onSurface
                                        },
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier
                                            .padding(2.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                                            )
                                            .then(
                                                if (isToday && !selected) {
                                                    Modifier.border(
                                                        1.5.dp,
                                                        MaterialTheme.colorScheme.primary,
                                                        CircleShape,
                                                    )
                                                } else {
                                                    Modifier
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
            .height(96.dp)
            .width(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
        LazyColumn(
            state = listState,
            flingBehavior = flingBehavior,
            contentPadding = PaddingValues(vertical = 32.dp),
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
                        .height(32.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = String.format(Locale.ROOT, "%02d", value),
                        style = MaterialTheme.typography.titleSmall,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier
                            .testTag(String.format(Locale.ROOT, "%s%02d", tagPrefix, value))
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }
        }
    }
}
