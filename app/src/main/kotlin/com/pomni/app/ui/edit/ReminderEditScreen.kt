package com.pomni.app.ui.edit

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pomni.app.R
import com.pomni.app.data.db.Recurrence
import com.pomni.app.data.db.Urgency
import com.pomni.app.ui.DATE_STRIP_EXTEND_DAYS
import com.pomni.app.ui.dayLabelRes
import com.pomni.app.ui.extendDateStrip
import com.pomni.app.ui.recurrenceLabelRes
import com.pomni.app.ui.urgencyLabelRes
import java.time.Clock
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ReminderEditScreen(
    viewModel: ReminderEditViewModel,
    onDone: (saved: Boolean) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    if (state.isLoading) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                TopAppBar(title = { Text(stringResource(R.string.edit_title_existing)) })
            },
        ) { padding ->
            Box(
                modifier = Modifier
                    .padding(padding)
                    .fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(modifier = Modifier.testTag("edit_loading"))
            }
        }
        return
    }

    LaunchedEffect(state.isSaved, state.isDeleted) {
        when {
            state.isSaved -> onDone(true)
            state.isDeleted -> onDone(false)
        }
    }

    val zone = remember { ZoneId.systemDefault() }
    val today = remember { LocalDate.now(zone) }
    // Подсказка даты/времени для нового напоминания: ближайший будущий слот. Сам dueAtUtc
    // остаётся null до первого тапа по ленте (DUE_REQUIRED), а выбор пользователя хранится
    // в saveable-состоянии, чтобы пережить пересоздание Activity.
    val defaultZoned = remember {
        Instant.ofEpochMilli(firstAllowedSlot(Clock.systemDefaultZone().millis(), zone)).atZone(zone)
    }
    val selectedZoned = state.dueAtUtc?.let { Instant.ofEpochMilli(it).atZone(zone) }
    val initialDate = selectedZoned?.toLocalDate() ?: defaultZoned.toLocalDate()
    val initialTime = selectedZoned?.toLocalTime() ?: defaultZoned.toLocalTime()

    var selectedEpochDay by rememberSaveable { mutableLongStateOf(initialDate.toEpochDay()) }
    var selectedMinuteOfDay by rememberSaveable {
        mutableIntStateOf(initialTime.hour * 60 + initialTime.minute)
    }
    var hasUserSelection by rememberSaveable { mutableStateOf(false) }
    val selectedDate = remember(selectedEpochDay) { LocalDate.ofEpochDay(selectedEpochDay) }
    val selectedTime = remember(selectedMinuteOfDay) {
        LocalTime.of(selectedMinuteOfDay / 60, selectedMinuteOfDay % 60)
    }
    // После пересоздания Activity форма получает новый ViewModel: возвращаем в него
    // сохранённый выбор пользователя, когда загрузка (для существующего напоминания) завершена.
    LaunchedEffect(state.isLoading) {
        if (!state.isLoading && hasUserSelection) {
            val restored = dueAtMillis(selectedDate, selectedTime, zone)
            if (state.dueAtUtc != restored) {
                viewModel.onDueAtChange(restored)
            }
        }
    }

    var extraStripDays by rememberSaveable { mutableIntStateOf(0) }
    val baseStrip = remember(today, selectedDate) { initialDateStrip(today, selectedDate) }
    val strip = remember(baseStrip, extraStripDays) {
        if (extraStripDays > 0) extendDateStrip(baseStrip, extraStripDays) else baseStrip
    }

    val dayTagFormatter = remember { DateTimeFormatter.BASIC_ISO_DATE }
    val slotTagFormatter = remember { DateTimeFormatter.ofPattern("HHmm", Locale.ROOT) }
    val slotLabelFormatter = remember { DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT) }
    val slots = remember { timeSlots() }
    val timeListState = rememberLazyListState(
        initialFirstVisibleItemIndex = remember {
            slots.indexOfFirst { it == selectedTime }.coerceAtLeast(0)
        },
    )

    val textFieldLabel = "${stringResource(R.string.text_field_label)} ${stringResource(R.string.required_mark)}"
    val dueFieldLabel = "${stringResource(R.string.due_field_label)} ${stringResource(R.string.required_mark)}"
    val topicClearDescription = stringResource(R.string.topic_clear)
    val chipColors = FilterChipDefaults.filterChipColors(
        containerColor = MaterialTheme.colorScheme.surfaceVariant,
        labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
        selectedContainerColor = MaterialTheme.colorScheme.primary,
        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
    )

    var showDeleteDialog by remember { mutableStateOf(false) }

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
        ) {
            Text(
                text = stringResource(
                    if (state.reminderId == null) R.string.edit_title_new else R.string.edit_title_existing,
                ),
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.padding(bottom = 12.dp),
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.large)
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                TextField(
                    value = state.text,
                    onValueChange = viewModel::onTextChange,
                    label = { Text(textFieldLabel) },
                    isError = state.textError != null,
                    supportingText = state.textError?.let { error ->
                        { Text(stringResource(errorRes(error))) }
                    },
                    shape = MaterialTheme.shapes.medium,
                    colors = pomniTextFieldColors(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("reminder_text_field"),
                )

                Text(text = dueFieldLabel, style = MaterialTheme.typography.titleSmall)
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("date_strip"),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(strip, key = { "day-${it.toEpochDay()}" }) { day ->
                        val selected = day == selectedDate
                        PillCard(
                            selected = selected,
                            onClick = {
                                selectedEpochDay = day.toEpochDay()
                                hasUserSelection = true
                                viewModel.onDueAtChange(dueAtMillis(day, selectedTime, zone))
                            },
                            modifier = Modifier.testTag("date_strip_day_${dayTagFormatter.format(day)}"),
                        ) {
                            Text(
                                text = stringResource(dayLabelRes(day.dayOfWeek)),
                                style = MaterialTheme.typography.labelMedium,
                                color = pillContentColor(selected),
                            )
                            Text(
                                text = day.dayOfMonth.toString(),
                                style = MaterialTheme.typography.titleMedium,
                                color = pillContentColor(selected),
                            )
                        }
                    }
                    item(key = "more") {
                        PillCard(
                            selected = false,
                            onClick = { extraStripDays += DATE_STRIP_EXTEND_DAYS },
                            modifier = Modifier.testTag("date_strip_more"),
                        ) {
                            Text(
                                text = stringResource(R.string.date_strip_more),
                                style = MaterialTheme.typography.labelLarge,
                                color = pillContentColor(selected = false),
                            )
                        }
                    }
                }
                LazyRow(
                    state = timeListState,
                    flingBehavior = rememberSnapFlingBehavior(
                        lazyListState = timeListState,
                        snapPosition = SnapPosition.Center,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("time_strip"),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(slots, key = { it.toSecondOfDay() }) { slot ->
                        val selected = slot == selectedTime
                        PillCard(
                            selected = selected,
                            onClick = {
                                selectedMinuteOfDay = slot.hour * 60 + slot.minute
                                hasUserSelection = true
                                viewModel.onDueAtChange(dueAtMillis(selectedDate, slot, zone))
                            },
                            modifier = Modifier.testTag("time_slot_${slotTagFormatter.format(slot)}"),
                        ) {
                            Text(
                                text = slot.format(slotLabelFormatter),
                                style = MaterialTheme.typography.labelLarge,
                                color = pillContentColor(selected),
                            )
                        }
                    }
                }
                state.dueAtError?.let { error ->
                    Text(
                        text = stringResource(errorRes(error)),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }

                Text(text = stringResource(R.string.urgency_title), style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Urgency.entries.forEach { urgency ->
                        FilterChip(
                            selected = state.urgency == urgency,
                            onClick = { viewModel.onUrgencyChange(urgency) },
                            label = { Text(stringResource(urgencyLabelRes(urgency))) },
                            colors = chipColors,
                            modifier = Modifier.testTag("urgency_option_${urgency.name.lowercase()}"),
                        )
                    }
                }

                Text(text = stringResource(R.string.recurrence_title), style = MaterialTheme.typography.titleSmall)
                Box {
                    var expanded by remember { mutableStateOf(false) }
                    FormFieldButton(
                        text = stringResource(recurrenceLabelRes(state.recurrence)),
                        onClick = { expanded = true },
                        modifier = Modifier.testTag("recurrence_selector"),
                    )
                    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                        Recurrence.entries.forEach { option ->
                            DropdownMenuItem(
                                text = { Text(stringResource(recurrenceLabelRes(option))) },
                                onClick = {
                                    viewModel.onRecurrenceChange(option)
                                    expanded = false
                                },
                            )
                        }
                    }
                }
                if (state.recurrence == Recurrence.CUSTOM_DAYS) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DayOfWeek.values().forEach { day ->
                            FilterChip(
                                selected = day in state.repeatDays,
                                onClick = { viewModel.onRepeatDayToggle(day) },
                                label = { Text(stringResource(dayLabelRes(day))) },
                                colors = chipColors,
                                modifier = Modifier.testTag("repeat_day_${day.value}"),
                            )
                        }
                    }
                    state.repeatDaysError?.let { error ->
                        Text(
                            text = stringResource(errorRes(error)),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }

                Text(text = stringResource(R.string.topic_title), style = MaterialTheme.typography.titleSmall)
                val selectedTopicName = state.topics.firstOrNull { it.id == state.topicId }?.name
                Box {
                    var expanded by remember { mutableStateOf(false) }
                    FormFieldButton(
                        text = selectedTopicName ?: stringResource(R.string.topic_none),
                        onClick = { expanded = true },
                        modifier = Modifier.testTag("topic_selector"),
                    )
                    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.topic_none)) },
                            onClick = {
                                viewModel.onTopicSelect(null)
                                expanded = false
                            },
                        )
                        state.topics.forEach { topic ->
                            DropdownMenuItem(
                                text = { Text(topic.name) },
                                onClick = {
                                    viewModel.onTopicSelect(topic.id)
                                    expanded = false
                                },
                            )
                        }
                    }
                }
                if (selectedTopicName != null) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(percent = 50))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(start = 12.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = selectedTopicName,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = stringResource(R.string.topic_clear_symbol),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .testTag("topic_clear_button")
                                .semantics { contentDescription = topicClearDescription }
                                .minimumInteractiveComponentSize()
                                .clickable { viewModel.onTopicSelect(null) }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                        )
                    }
                }
                TextField(
                    value = state.newTopicName,
                    onValueChange = viewModel::onNewTopicNameChange,
                    label = { Text(stringResource(R.string.topic_new_label)) },
                    shape = MaterialTheme.shapes.medium,
                    colors = pomniTextFieldColors(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("topic_new_field"),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(
                        checked = state.requirePhotoConfirmation,
                        onCheckedChange = viewModel::onRequirePhotoChange,
                        modifier = Modifier.testTag("require_photo_checkbox"),
                    )
                    Text(stringResource(R.string.require_photo_label))
                }

                Button(
                    onClick = { viewModel.save() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("save_button"),
                    shape = MaterialTheme.shapes.medium,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                ) {
                    Text(stringResource(R.string.save), style = MaterialTheme.typography.labelLarge)
                }

                TextButton(
                    onClick = { onDone(false) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("cancel_button"),
                ) {
                    Text(stringResource(R.string.cancel))
                }

                if (state.reminderId != null) {
                    TextButton(
                        onClick = { showDeleteDialog = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("delete_button"),
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = MaterialTheme.colorScheme.error,
                        ),
                    ) {
                        Text(stringResource(R.string.delete))
                    }
                }
            }
        }
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text(stringResource(R.string.delete_title)) },
            text = { Text(stringResource(R.string.delete_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteDialog = false
                        viewModel.delete()
                    },
                    modifier = Modifier.testTag("delete_confirm_button"),
                ) {
                    Text(stringResource(R.string.confirm_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}

@Composable
private fun PillCard(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val container = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(percent = 50))
            .background(container)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        content()
    }
}

@Composable
private fun pillContentColor(selected: Boolean): Color =
    if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface

@Composable
private fun FormFieldButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
    )
}

@Composable
private fun pomniTextFieldColors(): TextFieldColors = TextFieldDefaults.colors(
    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
    disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
    errorContainerColor = MaterialTheme.colorScheme.surfaceVariant,
    focusedIndicatorColor = Color.Transparent,
    unfocusedIndicatorColor = Color.Transparent,
    disabledIndicatorColor = Color.Transparent,
    errorIndicatorColor = Color.Transparent,
    cursorColor = MaterialTheme.colorScheme.primary,
)

private fun errorRes(error: FormError): Int = when (error) {
    FormError.TEXT_EMPTY -> R.string.text_error_empty
    FormError.TEXT_TOO_LONG -> R.string.text_error_too_long
    FormError.DUE_REQUIRED -> R.string.due_error_required
    FormError.DUE_IN_PAST -> R.string.due_error_in_past
    FormError.REPEAT_DAYS_REQUIRED -> R.string.repeat_days_error
}
