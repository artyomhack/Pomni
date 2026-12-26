package com.pomni.app.ui.edit

import androidx.annotation.DrawableRes
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pomni.app.R
import com.pomni.app.data.DescriptionBlock
import com.pomni.app.data.PhotoStore
import com.pomni.app.data.TimeFormat
import com.pomni.app.data.addChecklistItem
import com.pomni.app.data.descriptionNotes
import com.pomni.app.data.removeDescriptionBlock
import com.pomni.app.data.setChecklistItemText
import com.pomni.app.data.toggleChecklistItem
import com.pomni.app.data.TopicIconStorage
import com.pomni.app.data.VoiceNoteStore
import com.pomni.app.data.db.Recurrence
import com.pomni.app.data.db.Topic
import com.pomni.app.data.db.Urgency
import com.pomni.app.ui.PhotoSelectionDialog
import com.pomni.app.ui.PhotoThumbnailView
import com.pomni.app.ui.dayLabelRes
import com.pomni.app.ui.description.DescriptionEditorDialog
import com.pomni.app.ui.formatClockTime
import com.pomni.app.ui.formatShortDate
import com.pomni.app.ui.list.VoiceInputViewModel
import com.pomni.app.ui.personalization.TopicColors
import com.pomni.app.ui.recurrenceLabelRes
import com.pomni.app.ui.theme.PomniFormMaxWidth
import com.pomni.app.ui.theme.PomniSpacing
import com.pomni.app.ui.theme.UrgencyColors
import com.pomni.app.ui.urgencyLabelRes
import java.time.Clock
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ReminderEditScreen(
    viewModel: ReminderEditViewModel,
    iconStore: TopicIconStorage,
    onDone: (saved: Boolean) -> Unit,
    allowPastDates: Boolean = false,
    timeFormat: TimeFormat = TimeFormat.HOURS_24,
    defaultAdvanceReminderMinutes: List<Int> = emptyList(),
    voiceViewModel: VoiceInputViewModel? = null,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showUnsavedDialog by remember { mutableStateOf(false) }
    val attemptClose: () -> Unit = {
        if (viewModel.hasUnsavedChanges()) {
            showUnsavedDialog = true
        } else {
            onDone(false)
        }
    }
    BackHandler { attemptClose() }
    val context = LocalContext.current
    val voiceNoteStore = remember(context) { VoiceNoteStore(context) }
    val photoStore = remember(context) { PhotoStore(context) }
    var descriptionEditorOpen by rememberSaveable { mutableStateOf(false) }
    var photoPickerOpen by rememberSaveable { mutableStateOf(false) }
    val sessionCommitted = remember { mutableStateOf(false) }
    val sessionAddedPhotos = remember { mutableSetOf<String>() }
    DisposableEffect(Unit) {
        onDispose {
            if (!sessionCommitted.value) {
                sessionAddedPhotos.forEach { photoStore.delete(it) }
            }
        }
    }

    if (state.isLoading) {
        ReminderEditLoadingScreen(onCancel = { onDone(false) })
        return
    }

    LaunchedEffect(state.isSaved, state.isDeleted) {
        when {
            state.isSaved -> {
                sessionCommitted.value = true
                // Фото, оставшиеся в сохранённом результате, не удаляем: при возврате
                // в активные они живут в версии выполнения (включая добавленные в сессии).
                val filesToDelete = state.originalCompletionPhotos - state.completionPhotos.toSet()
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
    var showTimePicker by rememberSaveable { mutableStateOf(false) }
    var recurrenceSheetOpen by rememberSaveable { mutableStateOf(false) }
    var advanceSheetOpen by rememberSaveable { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var newSubtaskText by rememberSaveable { mutableStateOf("") }
    val timeText = remember(selectedTime, timeFormat) {
        formatClockTime(selectedTime.hour, selectedTime.minute, timeFormat)
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            EditBottomBar(
                showDelete = state.reminderId != null,
                onDelete = { showDeleteDialog = true },
                onSave = { viewModel.save() },
            )
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
            contentAlignment = Alignment.TopCenter,
        ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .widthIn(max = PomniFormMaxWidth)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = PomniSpacing.lg)
                .padding(top = PomniSpacing.md, bottom = PomniSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(PomniSpacing.md),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(
                        if (state.reminderId == null) R.string.edit_title_new else R.string.edit_title_existing,
                    ),
                    style = MaterialTheme.typography.headlineLarge,
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = { attemptClose() },
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surface)
                        .testTag("cancel_button"),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_close),
                        contentDescription = stringResource(R.string.close),
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }

            EditCard {
                FieldLabelRow(
                    label = stringResource(R.string.text_field_label),
                    hasText = state.text.isNotEmpty(),
                    onClear = { viewModel.onTextChange("") },
                    clearContentDescription = stringResource(R.string.title_clear_action),
                    clearTag = "reminder_text_clear",
                )
                PomniInputField(
                    value = state.text,
                    onValueChange = viewModel::onTextChange,
                    placeholder = stringResource(R.string.title_field_placeholder),
                    isError = state.textError != null,
                    fieldTag = "reminder_text_field",
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val error = state.textError
                    if (error != null) {
                        Text(
                            text = stringResource(errorRes(error)),
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("reminder_text_error"),
                        )
                    } else {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                    val overLimit = state.text.length > ReminderEditViewModel.MAX_TEXT_LENGTH
                    Text(
                        text = stringResource(
                            R.string.text_counter,
                            state.text.length,
                            ReminderEditViewModel.MAX_TEXT_LENGTH,
                        ),
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                        color = if (error != null || overLimit) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.testTag("reminder_text_counter"),
                    )
                }
            }

            val notesText = descriptionNotes(state.description)
            EditCard {
                FieldLabelRow(
                    label = stringResource(R.string.notes_title),
                    hasText = notesText.isNotEmpty(),
                    onClear = { viewModel.onNotesChange("") },
                    clearContentDescription = stringResource(R.string.notes_clear_action),
                    clearTag = "notes_clear",
                    onExpand = { descriptionEditorOpen = true },
                    expandContentDescription = stringResource(R.string.notes_expand_action),
                    expandTag = "notes_expand",
                )
                PomniInputField(
                    value = notesText,
                    onValueChange = viewModel::onNotesChange,
                    placeholder = stringResource(R.string.notes_placeholder),
                    fieldTag = "notes_field",
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("due_row"),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                DueCard(
                    label = stringResource(R.string.date_field_label),
                    iconRes = R.drawable.ic_calendar,
                    value = formatShortDate(selectedDate),
                    onClick = { showDatePicker = true },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("date_field"),
                )
                DueCard(
                    label = stringResource(R.string.time_field_label),
                    iconRes = R.drawable.ic_clock,
                    value = timeText,
                    onClick = { showTimePicker = true },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("time_field"),
                )
            }
            if (state.isCompleted && state.returnToActive) {
                Text(
                    text = stringResource(R.string.return_to_active_due_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp).testTag("return_to_active_due_hint"),
                )
            }
            state.dueAtError?.let { error ->
                Text(
                    text = stringResource(errorRes(error)),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }

            val effectiveAdvance = state.advanceReminderMinutes ?: defaultAdvanceReminderMinutes
            EditCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("advance_reminder_row")
                        .clickable { advanceSheetOpen = true },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_bell),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.advance_title),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = advanceSummaryText(effectiveAdvance),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("advance_reminder_summary"),
                        )
                    }
                    Icon(
                        painter = painterResource(R.drawable.ic_chevron_right),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            EditCard {
                SectionLabel(stringResource(R.string.urgency_title))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Urgency.entries.forEach { urgency ->
                        UrgencyOptionPill(
                            urgency = urgency,
                            selected = state.urgency == urgency,
                            onClick = { viewModel.onUrgencyChange(urgency) },
                            modifier = Modifier.testTag("urgency_option_${urgency.name.lowercase()}"),
                        )
                    }
                }
            }

            EditCard {
                SectionLabel(stringResource(R.string.topic_title))
                if (state.topics.isEmpty()) {
                    Text(
                        text = stringResource(R.string.filters_no_topics),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.testTag("selected_topics"),
                    ) {
                        state.topics.forEach { topic ->
                            TopicOptionChip(
                                topic = topic,
                                selected = topic.id in state.topicIds,
                                onClick = { viewModel.onTopicToggle(topic.id) },
                                modifier = Modifier.testTag("topic_chip_${topic.id}"),
                            )
                        }
                    }
                }
            }

            EditCard {
                val subtaskEntries = state.description.withIndex().mapNotNull { (index, block) ->
                    (block as? DescriptionBlock.ChecklistItem)?.let { index to it }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SectionLabel(
                        text = stringResource(R.string.subtasks_title),
                        modifier = Modifier.weight(1f),
                    )
                    if (subtaskEntries.isNotEmpty()) {
                        Text(
                            text = stringResource(
                                R.string.subtasks_progress,
                                subtaskEntries.count { it.second.checked },
                                subtaskEntries.size,
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("subtasks_progress"),
                        )
                    }
                }
                subtaskEntries.forEach { (index, item) ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = item.checked,
                            onCheckedChange = { checked ->
                                viewModel.onDescriptionChange(
                                    toggleChecklistItem(state.description, index, checked),
                                )
                            },
                            modifier = Modifier.testTag("subtask_checkbox_$index"),
                        )
                        TextField(
                            value = item.text,
                            onValueChange = { text ->
                                viewModel.onDescriptionChange(
                                    setChecklistItemText(state.description, index, text),
                                )
                            },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyLarge.copy(
                                textDecoration = if (item.checked) TextDecoration.LineThrough else null,
                                color = if (item.checked) {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                            ),
                            colors = pomniInlineTextFieldColors(),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("subtask_text_$index"),
                        )
                        IconButton(
                            onClick = {
                                viewModel.onDescriptionChange(
                                    removeDescriptionBlock(state.description, index),
                                )
                            },
                            modifier = Modifier
                                .size(36.dp)
                                .testTag("subtask_delete_$index"),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_close),
                                contentDescription = stringResource(R.string.subtasks_delete),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TextField(
                        value = newSubtaskText,
                        onValueChange = { if (it.length <= SUBTASK_MAX_LENGTH) newSubtaskText = it },
                        placeholder = {
                            Text(
                                text = stringResource(R.string.subtasks_add_hint),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyLarge,
                        colors = pomniFieldTextFieldColors(),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("subtask_add_field"),
                    )
                    val canAddSubtask = newSubtaskText.isNotBlank()
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(
                                if (canAddSubtask) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.primaryContainer
                                },
                            )
                            .clickable(enabled = canAddSubtask) {
                                viewModel.onDescriptionChange(
                                    addChecklistItem(state.description, newSubtaskText),
                                )
                                newSubtaskText = ""
                            }
                            .testTag("subtask_add_button"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(R.string.add_symbol),
                            style = MaterialTheme.typography.titleLarge,
                            color = if (canAddSubtask) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(MaterialTheme.colorScheme.surface),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("recurrence_selector")
                        .clickable { recurrenceSheetOpen = true }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_repeat),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = stringResource(R.string.recurrence_title),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = stringResource(recurrenceLabelRes(state.recurrence)),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        painter = painterResource(R.drawable.ic_chevron_right),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
                if (state.recurrence == Recurrence.CUSTOM_DAYS) {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        thickness = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    ) {
                        DayOfWeek.values().forEach { day ->
                            RepeatDayChip(
                                label = stringResource(dayLabelRes(day)),
                                selected = day in state.repeatDays,
                                onClick = { viewModel.onRepeatDayToggle(day) },
                                modifier = Modifier.testTag("repeat_day_${day.value}"),
                            )
                        }
                    }
                    state.repeatDaysError?.let { error ->
                        Text(
                            text = stringResource(errorRes(error)),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                        )
                    }
                }
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    thickness = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant,
                )
                SwitchRow(
                    iconRes = R.drawable.ic_bell,
                    label = stringResource(R.string.alarm_label),
                    checked = state.alarmEnabled,
                    onCheckedChange = viewModel::onAlarmChange,
                    switchModifier = Modifier.testTag("alarm_checkbox"),
                )
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    thickness = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant,
                )
                SwitchRow(
                    iconRes = R.drawable.ic_camera,
                    label = stringResource(R.string.require_photo_label),
                    checked = state.requirePhotoConfirmation,
                    onCheckedChange = viewModel::onRequirePhotoChange,
                    switchModifier = Modifier.testTag("require_photo_checkbox"),
                )
            }

            if (state.isCompleted) {
                EditCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = state.returnToActive,
                            onCheckedChange = viewModel::onReturnToActiveChange,
                            enabled = state.returnToActiveAllowed,
                            modifier = Modifier.testTag("return_to_active_checkbox"),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.return_to_active_label),
                                style = MaterialTheme.typography.bodyLarge,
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
                }
                if (!state.returnToActive) {
                    EditCard {
                        SectionLabel(stringResource(R.string.completion_photos_title))
                        if (state.completionPhotos.isEmpty()) {
                            PillButton(
                                text = stringResource(R.string.completion_photos_add),
                                onClick = { photoPickerOpen = true },
                                modifier = Modifier.testTag("completion_photos_add"),
                            )
                        } else {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("completion_photos_preview"),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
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
                                                .clip(RoundedCornerShape(16.dp))
                                                .testTag("completion_photo_$index"),
                                        )
                                    }
                                }
                                PillButton(
                                    text = stringResource(R.string.completion_photos_edit),
                                    onClick = { photoPickerOpen = true },
                                    modifier = Modifier.testTag("completion_photos_edit"),
                                )
                            }
                        }
                    }
                    EditCard {
                        SectionLabel(stringResource(R.string.comment_title))
                        TextField(
                            value = state.completionComment,
                            onValueChange = viewModel::onCompletionCommentChange,
                            placeholder = {
                                Text(
                                    text = stringResource(R.string.comment_field_placeholder),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            },
                            shape = RoundedCornerShape(16.dp),
                            colors = pomniFieldTextFieldColors(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("completion_comment_field"),
                        )
                    }
                }
            }
        }
        }
    }

    if (recurrenceSheetOpen) {
        ModalBottomSheet(
            onDismissRequest = { recurrenceSheetOpen = false },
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
                                recurrenceSheetOpen = false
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
                            Icon(
                                painter = painterResource(R.drawable.ic_check),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    if (advanceSheetOpen) {
        ModalBottomSheet(
            onDismissRequest = { advanceSheetOpen = false },
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            val currentSelection = state.advanceReminderMinutes ?: defaultAdvanceReminderMinutes
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp)
                    .testTag("advance_reminder_sheet"),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(R.string.advance_title),
                    style = MaterialTheme.typography.titleMedium,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    com.pomni.app.data.AppSettings.ADVANCE_REMINDER_OPTIONS.forEach { minutes ->
                        val selected = minutes in currentSelection
                        val updated = if (selected) {
                            currentSelection - minutes
                        } else {
                            (currentSelection + minutes).sorted()
                        }
                        RepeatDayChip(
                            label = advanceIntervalLabel(minutes),
                            selected = selected,
                            onClick = { viewModel.onAdvanceReminderMinutesChange(updated) },
                            modifier = Modifier.testTag("advance_option_$minutes"),
                        )
                    }
                }
                TextButton(
                    onClick = {
                        viewModel.onAdvanceReminderMinutesReset()
                        advanceSheetOpen = false
                    },
                    modifier = Modifier.testTag("advance_reset_default"),
                ) {
                    Text(
                        text = stringResource(R.string.advance_reset_default),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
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
            voiceViewModel = voiceViewModel,
        )
    }

    if (photoPickerOpen) {
        PhotoSelectionDialog(
            reminderId = state.reminderId ?: 0L,
            initialPhotos = state.completionPhotos,
            photoStore = photoStore,
            reminderTitle = state.text,
            reminderDueAtUtc = state.dueAtUtc,
            topic = state.topics.firstOrNull { it.id in state.topicIds },
            iconStore = iconStore,
            timeFormat = timeFormat,
            onDismiss = { photoPickerOpen = false },
            onConfirm = { paths, _ ->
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

    if (showTimePicker) {
        PomniTimePickerSheet(
            date = selectedDate,
            initialHour = selectedTime.hour,
            initialMinute = selectedTime.minute,
            timeFormat = timeFormat,
            onConfirm = { hour, minute ->
                selectedMinuteOfDay = combineHourMinute(hour, minute)
                hasUserSelection = true
                viewModel.onDueAtChange(dueAtMillis(selectedDate, LocalTime.of(hour, minute), zone))
                showTimePicker = false
            },
            onDismiss = { showTimePicker = false },
        )
    }

    if (showUnsavedDialog) {
        AlertDialog(
            onDismissRequest = { showUnsavedDialog = false },
            title = { Text(stringResource(R.string.edit_unsaved_title)) },
            text = { Text(stringResource(R.string.edit_unsaved_text)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showUnsavedDialog = false
                        viewModel.save()
                    },
                    modifier = Modifier.testTag("unsaved_save_button"),
                ) {
                    Text(stringResource(R.string.save))
                }
            },
            dismissButton = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        onClick = {
                            showUnsavedDialog = false
                            onDone(false)
                        },
                        modifier = Modifier.testTag("unsaved_discard_button"),
                    ) {
                        Text(stringResource(R.string.edit_unsaved_discard))
                    }
                    TextButton(
                        onClick = { showUnsavedDialog = false },
                        modifier = Modifier.testTag("unsaved_cancel_button"),
                    ) {
                        Text(stringResource(R.string.cancel))
                    }
                }
            },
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

/** Экран загрузки формы в том же оформлении, что и сама форма (без смены фона/шапки). */
@Composable
internal fun ReminderEditLoadingScreen(
    onCancel: () -> Unit,
    title: String = stringResource(R.string.edit_title_existing),
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(top = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineLarge,
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = onCancel,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface)
                    .testTag("cancel_button"),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_close),
                    contentDescription = stringResource(R.string.close),
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
        CircularProgressIndicator(
            modifier = Modifier
                .align(Alignment.Center)
                .testTag("edit_loading"),
        )
    }
}

@Composable
private fun EditBottomBar(
    showDelete: Boolean,
    onDelete: () -> Unit,
    onSave: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (showDelete) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface)
                    .clickable(onClick = onDelete)
                    .testTag("delete_button"),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_delete),
                    contentDescription = stringResource(R.string.delete),
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
        Button(
            onClick = onSave,
            modifier = Modifier
                .weight(1f)
                .height(56.dp)
                .testTag("save_button"),
            shape = RoundedCornerShape(percent = 50),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
        ) {
            Text(stringResource(R.string.save), style = MaterialTheme.typography.labelLarge)
        }
    }
}


@Composable
private fun advanceIntervalLabel(minutes: Int): String =
    if (minutes >= 60 && minutes % 60 == 0) {
        stringResource(R.string.advance_interval_hours, minutes / 60)
    } else {
        stringResource(R.string.advance_interval_minutes, minutes)
    }

@Composable
private fun advanceSummaryText(minutes: List<Int>): String {
    if (minutes.isEmpty()) return stringResource(R.string.advance_off)
    val labels = minutes.sortedDescending().map { advanceIntervalLabel(it) }
    return stringResource(R.string.advance_summary, labels.joinToString(" и за "))
}

@Composable
private fun EditCard(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        content()
    }
}

@Composable
private fun SectionLabel(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}

@Composable
private fun DueCard(
    label: String,
    @DrawableRes iconRes: Int,
    value: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surface)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontSize = 18.sp,
                    lineHeight = 24.sp,
                    fontWeight = FontWeight.Bold,
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun UrgencyOptionPill(
    urgency: Urgency,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Text(
        text = stringResource(urgencyLabelRes(urgency)),
        style = MaterialTheme.typography.labelLarge,
        color = if (selected) UrgencyColors.content(urgency) else MaterialTheme.colorScheme.onSurface,
        modifier = modifier
            .clip(RoundedCornerShape(percent = 50))
            .background(if (selected) UrgencyColors.container(urgency) else MaterialTheme.colorScheme.primaryContainer)
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 11.dp),
    )
}

@Composable
private fun TopicOptionChip(
    topic: Topic,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val container = if (selected) TopicColors.container(topic.colorKey) else MaterialTheme.colorScheme.primaryContainer
    val content = if (selected) TopicColors.accent(topic.colorKey) else MaterialTheme.colorScheme.onSurface
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(percent = 50))
            .background(container)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (selected) {
            Icon(
                painter = painterResource(R.drawable.ic_check),
                contentDescription = null,
                tint = content,
                modifier = Modifier.size(16.dp),
            )
        }
        Text(
            text = topic.name,
            style = MaterialTheme.typography.labelLarge,
            color = content,
        )
    }
}

@Composable
private fun PillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = modifier
            .clip(RoundedCornerShape(percent = 50))
            .background(MaterialTheme.colorScheme.primaryContainer)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
    )
}

@Composable
private fun RepeatDayChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelLarge,
        color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
        modifier = modifier
            .clip(RoundedCornerShape(percent = 50))
            .background(
                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primaryContainer,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    )
}

@Composable
private fun SwitchRow(
    @DrawableRes iconRes: Int,
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    switchModifier: Modifier = Modifier,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(22.dp),
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = switchModifier,
            colors = SwitchDefaults.colors(
                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                checkedTrackColor = MaterialTheme.colorScheme.primary,
                checkedBorderColor = Color.Transparent,
                uncheckedThumbColor = MaterialTheme.colorScheme.surface,
                uncheckedTrackColor = MaterialTheme.colorScheme.outline,
                uncheckedBorderColor = Color.Transparent,
            ),
        )
    }
}

private const val SUBTASK_MAX_LENGTH = 200

@Composable
private fun pomniInlineTextFieldColors(): TextFieldColors = TextFieldDefaults.colors(
    focusedContainerColor = Color.Transparent,
    unfocusedContainerColor = Color.Transparent,
    disabledContainerColor = Color.Transparent,
    errorContainerColor = Color.Transparent,
    focusedIndicatorColor = Color.Transparent,
    unfocusedIndicatorColor = Color.Transparent,
    disabledIndicatorColor = Color.Transparent,
    errorIndicatorColor = Color.Transparent,
    cursorColor = MaterialTheme.colorScheme.primary,
)

@Composable
private fun pomniFieldTextFieldColors(): TextFieldColors = TextFieldDefaults.colors(
    focusedContainerColor = MaterialTheme.colorScheme.primaryContainer,
    unfocusedContainerColor = MaterialTheme.colorScheme.primaryContainer,
    disabledContainerColor = MaterialTheme.colorScheme.primaryContainer,
    errorContainerColor = MaterialTheme.colorScheme.primaryContainer,
    focusedIndicatorColor = Color.Transparent,
    unfocusedIndicatorColor = Color.Transparent,
    disabledIndicatorColor = Color.Transparent,
    errorIndicatorColor = Color.Transparent,
    cursorColor = MaterialTheme.colorScheme.primary,
)

@Composable
private fun FieldLabelRow(
    label: String,
    hasText: Boolean,
    onClear: () -> Unit,
    clearContentDescription: String,
    clearTag: String,
    onExpand: (() -> Unit)? = null,
    expandContentDescription: String? = null,
    expandTag: String? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        if (onExpand != null) {
            // Значок раскрытия — как у фото: белый/поверхностный круг с иконкой fullscreen.
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onExpand)
                    .semantics { contentDescription = expandContentDescription ?: "" }
                    .testTag(expandTag ?: "expand_action"),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_fullscreen),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
        if (hasText) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onClear)
                    .semantics { contentDescription = clearContentDescription }
                    .testTag(clearTag),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_close),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
        }
    }
}

/**
 * Поле ввода по дизайн-холсту: surfaceField на белой карточке, радиус 16 dp,
 * покой — контур 1 dp, фокус/ошибка — 2 dp, высота 96–176 dp (до 6 строк, дальше
 * внутренняя прокрутка), микрофон 48 dp внутри справа внизу.
 */
@Composable
private fun PomniInputField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    fieldTag: String,
    modifier: Modifier = Modifier,
    isError: Boolean = false,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val focusManager = LocalFocusManager.current
    val shape = RoundedCornerShape(16.dp)
    val borderColor = when {
        isError -> MaterialTheme.colorScheme.error
        focused -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.outline
    }
    val borderWidth = if (isError || focused) 2.dp else 1.dp
    val textStyle = TextStyle(
        color = MaterialTheme.colorScheme.onSurface,
        fontSize = 17.sp,
        lineHeight = 24.sp,
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 96.dp, max = 176.dp)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .border(borderWidth, borderColor, shape),
    ) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 96.dp, max = 176.dp)
                .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 16.dp)
                .testTag(fieldTag),
            textStyle = textStyle,
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            interactionSource = interactionSource,
            maxLines = 6,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
            decorationBox = { innerTextField ->
                Box {
                    if (value.isEmpty()) {
                        Text(
                            text = placeholder,
                            style = textStyle.copy(
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                                fontStyle = FontStyle.Italic,
                            ),
                        )
                    }
                    innerTextField()
                }
            },
        )
    }
}

private fun errorRes(error: FormError): Int = when (error) {
    FormError.TEXT_EMPTY -> R.string.text_error_empty
    FormError.TEXT_TOO_LONG -> R.string.text_error_too_long
    FormError.DUE_REQUIRED -> R.string.due_error_required
    FormError.DUE_IN_PAST -> R.string.due_error_in_past
    FormError.REPEAT_DAYS_REQUIRED -> R.string.repeat_days_error
}
