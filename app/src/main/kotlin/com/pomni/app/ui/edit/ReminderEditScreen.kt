package com.pomni.app.ui.edit
import com.pomni.app.ui.description.VoiceNotePlayer
import com.pomni.app.ui.description.DescriptionEditorDialog
import com.pomni.app.ui.description.DescriptionContent
import com.pomni.app.data.DescriptionBlock
import com.pomni.app.data.PhotoStore
import com.pomni.app.data.VoiceNoteStore
import com.pomni.app.ui.PhotoSelectionDialog
import com.pomni.app.ui.PhotoThumbnailView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon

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
import androidx.compose.foundation.layout.size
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
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pomni.app.R
import com.pomni.app.data.TopicIconStorage
import com.pomni.app.data.db.Recurrence
import com.pomni.app.data.db.Urgency
import com.pomni.app.ui.TopicAvatar
import com.pomni.app.ui.dayLabelRes
import com.pomni.app.ui.theme.UrgencyColors
import com.pomni.app.ui.personalization.TopicColors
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
    iconStore: TopicIconStorage,
    onDone: (saved: Boolean) -> Unit,
    allowPastDates: Boolean = false,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val voiceNoteStore = remember(context) { VoiceNoteStore(context) }
    val photoStore = remember(context) { PhotoStore(context) }
    var descriptionEditorOpen by rememberSaveable { mutableStateOf(false) }
    var photoPickerOpen by rememberSaveable { mutableStateOf(false) }
    val sessionCommitted = remember { mutableStateOf(false) }
    val sessionAddedPhotos = remember { mutableSetOf<String>() }
    val latestState by rememberUpdatedState(state)
    DisposableEffect(Unit) {
        onDispose {
            if (!sessionCommitted.value) {
                sessionAddedPhotos.forEach { photoStore.delete(it) }
            }
        }
    }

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
            state.isSaved -> {
                sessionCommitted.value = true
                val filesToDelete = (state.originalCompletionPhotos - state.completionPhotos.toSet())
                    .toMutableSet()
                if (state.uncompletedOnSave) {
                    filesToDelete.addAll(sessionAddedPhotos)
                }
                filesToDelete.forEach { photoStore.delete(it) }
                onDone(true)
            }
            state.isDeleted -> {
                sessionCommitted.value = true
                onDone(false)
            }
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

    var showDatePicker by rememberSaveable { mutableStateOf(false) }
    val dateFormatter = remember { DateTimeFormatter.ofPattern("dd.MM.yyyy", Locale.getDefault()) }
    val density = LocalDensity.current
    val popupOffset = remember(density) { IntOffset(0, with(density) { 56.dp.roundToPx() }) }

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
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(
                        if (state.reminderId == null) R.string.edit_title_new else R.string.edit_title_existing,
                    ),
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.weight(1f),
                )
                if (state.reminderId != null) {
                    IconButton(
                        onClick = { showDeleteDialog = true },
                        modifier = Modifier.testTag("delete_button"),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_close),
                            contentDescription = stringResource(R.string.delete),
                            tint = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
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

                Text(text = stringResource(R.string.description_title), style = MaterialTheme.typography.titleSmall)
                if (state.description.isEmpty()) {
                    FormFieldButton(
                        text = stringResource(R.string.description_add),
                        onClick = { descriptionEditorOpen = true },
                        modifier = Modifier.testTag("description_add_button"),
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.medium)
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .clickable { descriptionEditorOpen = true }
                            .padding(12.dp)
                            .testTag("description_preview"),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        DescriptionContent(
                            blocks = state.description,
                            voiceNoteStore = voiceNoteStore,
                            modifier = Modifier.testTag("description_preview_content"),
                        )
                        Text(
                            text = stringResource(R.string.description_edit),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.testTag("description_edit_button"),
                        )
                    }
                }

                if (state.isCompleted) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.medium)
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = state.returnToActive,
                            onCheckedChange = viewModel::onReturnToActiveChange,
                            enabled = state.returnToActiveAllowed,
                            modifier = Modifier.testTag("return_to_active_checkbox"),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.return_to_active_label),
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (state.returnToActiveAllowed) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                            if (!state.returnToActiveAllowed) {
                                Text(
                                    text = stringResource(R.string.return_to_active_hint),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.testTag("return_to_active_hint"),
                                )
                            }
                        }
                    }
                    if (!state.returnToActive) {
                        Text(
                            text = stringResource(R.string.completion_photos_title),
                            style = MaterialTheme.typography.titleSmall,
                        )
                        if (state.completionPhotos.isEmpty()) {
                            FormFieldButton(
                                text = stringResource(R.string.completion_photos_add),
                                onClick = { photoPickerOpen = true },
                                modifier = Modifier.testTag("completion_photos_add"),
                            )
                        } else {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(MaterialTheme.shapes.medium)
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .padding(10.dp)
                                    .testTag("completion_photos_preview"),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    state.completionPhotos.forEachIndexed { index, path ->
                                        PhotoThumbnailView(
                                            photoStore = photoStore,
                                            relativePath = path,
                                            modifier = Modifier
                                                .size(72.dp)
                                                .clip(MaterialTheme.shapes.medium)
                                                .testTag("completion_photo_$index"),
                                        )
                                    }
                                }
                                TextButton(
                                    onClick = { photoPickerOpen = true },
                                    modifier = Modifier.testTag("completion_photos_edit"),
                                ) {
                                    Text(stringResource(R.string.completion_photos_edit))
                                }
                            }
                        }
                        Text(
                            text = stringResource(R.string.comment_title),
                            style = MaterialTheme.typography.titleSmall,
                        )
                        TextField(
                            value = state.completionComment,
                            onValueChange = viewModel::onCompletionCommentChange,
                            placeholder = {
                                Text(
                                    text = stringResource(R.string.comment_field_placeholder),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            },
                            shape = MaterialTheme.shapes.medium,
                            colors = pomniTextFieldColors(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("completion_comment_field"),
                        )
                    }
                }

                Text(text = dueFieldLabel, style = MaterialTheme.typography.titleSmall)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("due_row"),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(96.dp)
                            .clip(MaterialTheme.shapes.medium)
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .clickable { showDatePicker = true }
                            .testTag("date_field"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = selectedDate.format(dateFormatter),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    Row(
                        modifier = Modifier.testTag("time_wheels"),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        WheelColumn(
                            values = hours24(),
                            selected = selectedTime.hour,
                            onSelect = { hour ->
                                selectedMinuteOfDay = combineHourMinute(hour, selectedTime.minute)
                                hasUserSelection = true
                                viewModel.onDueAtChange(
                                    dueAtMillis(selectedDate, LocalTime.of(hour, selectedTime.minute), zone),
                                )
                            },
                            tagPrefix = "time_hour_",
                        )
                        WheelColumn(
                            values = minutes60(),
                            selected = selectedTime.minute,
                            onSelect = { minute ->
                                selectedMinuteOfDay = combineHourMinute(selectedTime.hour, minute)
                                hasUserSelection = true
                                viewModel.onDueAtChange(
                                    dueAtMillis(selectedDate, LocalTime.of(selectedTime.hour, minute), zone),
                                )
                            },
                            tagPrefix = "time_minute_",
                        )
                    }
                }
                if (state.isCompleted && state.returnToActive) {
                    Text(
                        text = stringResource(R.string.return_to_active_due_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("return_to_active_due_hint"),
                    )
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
                        val urgencySpec = UrgencyColors.spec(urgency)
                        FilterChip(
                            selected = state.urgency == urgency,
                            onClick = { viewModel.onUrgencyChange(urgency) },
                            label = { Text(stringResource(urgencyLabelRes(urgency))) },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                selectedContainerColor = urgencySpec.container,
                                selectedLabelColor = urgencySpec.content,
                            ),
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
                    if (expanded) {
                        ModalBottomSheet(
                            onDismissRequest = { expanded = false },
                            containerColor = MaterialTheme.colorScheme.surface,
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 24.dp)
                                    .testTag("recurrence_popup"),
                            ) {
                                Text(
                                    text = stringResource(R.string.recurrence_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                                )
                                Recurrence.entries.forEach { option ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("recurrence_option_${option.name.lowercase()}")
                                            .clickable {
                                                viewModel.onRecurrenceChange(option)
                                                expanded = false
                                            }
                                            .padding(horizontal = 20.dp, vertical = 14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = stringResource(recurrenceLabelRes(option)),
                                            style = MaterialTheme.typography.bodyLarge,
                                            modifier = Modifier.weight(1f),
                                        )
                                        if (state.recurrence == option) {
                                            Text(
                                                text = stringResource(R.string.topic_color_check),
                                                style = MaterialTheme.typography.titleMedium,
                                            )
                                        }
                                    }
                                }
                            }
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
                val selectedTopics = state.topics.filter { it.id in state.topicIds }
                var topicSheetOpen by remember { mutableStateOf(false) }
                if (selectedTopics.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.testTag("selected_topics"),
                    ) {
                        selectedTopics.forEach { topic ->
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(percent = 50))
                                    .background(TopicColors.container(topic.colorKey))
                                    .padding(start = 4.dp, end = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                TopicAvatar(
                                    iconKey = topic.iconKey,
                                    colorKey = topic.colorKey,
                                    customIconPath = topic.customIconPath,
                                    iconStore = iconStore,
                                    size = 24.dp,
                                )
                                Text(
                                    text = topic.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(start = 8.dp),
                                )
                                Text(
                                    text = stringResource(R.string.topic_clear_symbol),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .testTag("topic_clear_${topic.id}")
                                        .semantics { contentDescription = topicClearDescription }
                                        .minimumInteractiveComponentSize()
                                        .clickable { viewModel.onTopicRemove(topic.id) }
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                }
                FormFieldButton(
                    text = stringResource(R.string.topic_choose),
                    onClick = { topicSheetOpen = true },
                    modifier = Modifier.testTag("topic_selector"),
                )
                if (topicSheetOpen) {
                    ModalBottomSheet(
                        onDismissRequest = { topicSheetOpen = false },
                        containerColor = MaterialTheme.colorScheme.surface,
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 24.dp)
                                .testTag("topic_popup"),
                        ) {
                            Text(
                                text = stringResource(R.string.topic_title),
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("topic_none_option")
                                    .clickable { viewModel.onTopicSelect(null) }
                                    .padding(horizontal = 20.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(
                                    checked = state.topicIds.isEmpty(),
                                    onCheckedChange = null,
                                )
                                Text(
                                    text = stringResource(R.string.topic_none),
                                    style = MaterialTheme.typography.bodyLarge,
                                    modifier = Modifier.padding(start = 8.dp),
                                )
                            }
                            state.topics.forEach { topic ->
                                val checked = topic.id in state.topicIds
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("topic_option_${topic.id}")
                                        .clickable { viewModel.onTopicToggle(topic.id) }
                                        .padding(horizontal = 20.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Checkbox(
                                        checked = checked,
                                        onCheckedChange = null,
                                    )
                                    TopicAvatar(
                                        iconKey = topic.iconKey,
                                        colorKey = topic.colorKey,
                                        customIconPath = topic.customIconPath,
                                        iconStore = iconStore,
                                        size = 28.dp,
                                        modifier = Modifier.padding(start = 8.dp),
                                    )
                                    Text(
                                        text = topic.name,
                                        style = MaterialTheme.typography.bodyLarge,
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(start = 10.dp),
                                    )
                                }
                            }
                            Button(
                                onClick = { topicSheetOpen = false },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 8.dp)
                                    .height(48.dp)
                                    .testTag("topic_done"),
                                shape = MaterialTheme.shapes.medium,
                            ) {
                                Text(stringResource(R.string.filters_done))
                            }
                        }
                    }
                }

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

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(
                        checked = state.alarmEnabled,
                        onCheckedChange = viewModel::onAlarmChange,
                        modifier = Modifier.testTag("alarm_checkbox"),
                    )
                    Text(stringResource(R.string.alarm_label))
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Button(
                        onClick = { onDone(false) },
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                            .testTag("cancel_button"),
                        shape = MaterialTheme.shapes.medium,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                        ),
                    ) {
                        Text(stringResource(R.string.cancel), style = MaterialTheme.typography.labelLarge)
                    }
                    Button(
                        onClick = { viewModel.save() },
                        modifier = Modifier
                            .weight(1f)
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
                }
            }
        }
    }

    if (descriptionEditorOpen) {
        DescriptionEditorDialog(
            initialBlocks = state.description,
            onDismiss = { descriptionEditorOpen = false },
            onSave = { blocks ->
                viewModel.onDescriptionChange(blocks)
                descriptionEditorOpen = false
            },
        )
    }

    if (photoPickerOpen) {
        PhotoSelectionDialog(
            reminderId = state.reminderId ?: 0L,
            initialPhotos = state.completionPhotos,
            photoStore = photoStore,
            onDismiss = { photoPickerOpen = false },
            onConfirm = { paths ->
                val previous = state.completionPhotos.toSet()
                val next = paths.toSet()
                sessionAddedPhotos.addAll(next - previous)
                (previous - next).forEach { removed ->
                    if (sessionAddedPhotos.remove(removed)) {
                        photoStore.delete(removed)
                    }
                }
                viewModel.onCompletionPhotosChange(paths)
                photoPickerOpen = false
            },
        )
    }

    if (showDatePicker) {
        PomniDatePickerDialog(
            initialDate = selectedDate,
            today = today,
            allowPastDates = allowPastDates,
            onSelect = { day ->
                selectedEpochDay = day.toEpochDay()
                hasUserSelection = true
                viewModel.onDueAtChange(dueAtMillis(day, selectedTime, zone))
                showDatePicker = false
            },
            onDismiss = { showDatePicker = false },
        )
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
                        state.description
                            .filterIsInstance<DescriptionBlock.VoiceNote>()
                            .forEach { voiceNoteStore.delete(it.relativePath) }
                        (state.completionPhotos + state.originalCompletionPhotos + sessionAddedPhotos)
                            .toSet()
                            .forEach { photoStore.delete(it) }
                        sessionAddedPhotos.clear()
                        sessionCommitted.value = true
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
