package com.pomni.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.pomni.app.ui.edit.PomniDatePickerDialog
import com.pomni.app.ui.edit.PomniTimePickerSheet
import com.pomni.app.ui.edit.combineHourMinute
import com.pomni.app.ui.edit.dueAtMillis
import com.pomni.app.ui.theme.PomniSpacing
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pomni.app.R
import com.pomni.app.data.PhotoStore
import com.pomni.app.data.TimeFormat
import com.pomni.app.data.TopicIconStorage
import com.pomni.app.data.VoiceNoteStore
import com.pomni.app.data.DescriptionBlock
import com.pomni.app.data.db.Reminder
import com.pomni.app.data.db.resolvedTopicIds
import com.pomni.app.data.db.Topic
import com.pomni.app.data.db.Urgency
import com.pomni.app.data.decodeReminderDescription
import com.pomni.app.ui.calendar.CalendarDetailSheet
import com.pomni.app.ui.list.ReminderListViewModel
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private const val NO_REMINDER_ID = 0L

/**
 * Общий экран просмотра напоминания (только чтение) для главного списка, календаря,
 * блока «Пропущено» и архива. Единственное редактируемое поле — комментарий выполнения.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReminderViewHost(
    reminderId: Long,
    viewModel: ReminderListViewModel,
    iconStore: TopicIconStorage,
    photoStore: PhotoStore,
    topics: List<Topic>,
    zone: ZoneId,
    timeFormat: TimeFormat,
    nowMillis: Long,
    onEdit: (Long) -> Unit,
    onClose: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val reminder = state.active.firstOrNull { it.id == reminderId }
        ?: state.completed.firstOrNull { it.id == reminderId }
    if (reminder == null) {
        LaunchedEffect(reminderId) { onClose() }
        return
    }
    val context = LocalContext.current
    val voiceNoteStore = remember(context) { VoiceNoteStore(context) }
    val timeFormatter = remember(timeFormat) {
        if (timeFormat == TimeFormat.HOURS_24) {
            DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)
        } else {
            DateTimeFormatter.ofPattern("h:mm a", Locale.US)
        }
    }
    val topicById = remember(topics) { topics.associateBy { it.id } }
    val reminderTopics = reminder.resolvedTopicIds.mapNotNull { topicById[it] }

    var photoPickerReminderId by rememberSaveable { mutableLongStateOf(NO_REMINDER_ID) }
    var pendingSubtaskReminderId by rememberSaveable { mutableLongStateOf(NO_REMINDER_ID) }
    var pendingCommentReminderId by rememberSaveable { mutableLongStateOf(NO_REMINDER_ID) }
    var markSubtasks by rememberSaveable { mutableStateOf(false) }
    var showRescheduleSheet by rememberSaveable { mutableStateOf(false) }
    var rescheduleDateEpoch by rememberSaveable { mutableLongStateOf(Long.MIN_VALUE) }
    var showRescheduleDatePicker by rememberSaveable { mutableStateOf(false) }
    var showRescheduleTimePicker by rememberSaveable { mutableStateOf(false) }
    val today = remember(nowMillis, zone) { Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate() }

    val startCompletion: (Reminder, Boolean) -> Unit = { target, mark ->
        markSubtasks = mark
        if (target.requirePhotoConfirmation) {
            photoPickerReminderId = target.id
        } else {
            pendingCommentReminderId = target.id
        }
    }

    CalendarDetailSheet(
        reminder = reminder,
        isCompleted = reminder.isCompleted,
        photoStore = photoStore,
        voiceNoteStore = voiceNoteStore,
        zone = zone,
        timeFormatter = timeFormatter,
        topics = reminderTopics,
        iconStore = iconStore,
        timeFormat = timeFormat,
        onSaveComment = { text -> viewModel.updateCompletionComment(reminder.id, text) },
        onDescriptionChange = { /* В просмотре поля описания и подзадачи не редактируются. */ },
        onEdit = { onEdit(reminder.id) },
        onDelete = {
            viewModel.softDeleteReminder(reminder.id)
            onClose()
        },
        onComplete = {
            val hasOpenSubtasks = decodeReminderDescription(reminder)
                .filterIsInstance<DescriptionBlock.ChecklistItem>()
                .any { !it.checked }
            if (hasOpenSubtasks) {
                pendingSubtaskReminderId = reminder.id
            } else {
                startCompletion(reminder, false)
            }
        },
        onReschedule = if (!reminder.isCompleted) {
            { showRescheduleSheet = true }
        } else {
            null
        },
        onSavePhoto = { path -> photoStore.saveToGallery(path) },
        onDismiss = onClose,
        onReturnToActive = { viewModel.setCompleted(reminder.id, false) },
        versions = state.versionsByReminder[reminder.id].orEmpty(),
        onRestoreVersion = viewModel::restoreVersion,
        onDeleteVersion = viewModel::deleteVersion,
        onClearHistory = { viewModel.clearVersionHistory(reminder.id) },
        nowMillis = nowMillis,
    )

    if (photoPickerReminderId != NO_REMINDER_ID) {
        val pickerReminder = state.active.firstOrNull { it.id == photoPickerReminderId }
            ?: state.completed.firstOrNull { it.id == photoPickerReminderId }
        val pickerTopic = pickerReminder?.resolvedTopicIds?.mapNotNull { topicById[it] }?.firstOrNull()
        PhotoSelectionDialog(
            reminderId = photoPickerReminderId,
            initialPhotos = emptyList(),
            photoStore = photoStore,
            showComment = true,
            reminderTitle = pickerReminder?.text.orEmpty(),
            reminderDueAtUtc = pickerReminder?.dueAtUtc,
            topic = pickerTopic,
            iconStore = iconStore,
            timeFormat = timeFormat,
            allowSkipPhoto = pickerReminder?.urgency == Urgency.URGENT &&
                pickerReminder.requirePhotoConfirmation,
            onDismiss = {
                photoPickerReminderId = NO_REMINDER_ID
                markSubtasks = false
            },
            onConfirm = { paths, comment ->
                val id = photoPickerReminderId
                val completed = viewModel.completeWithPhoto(id, paths)
                if (completed) {
                    if (markSubtasks) viewModel.markSubtasksDone(id)
                    if (comment.isNotBlank()) viewModel.updateCompletionComment(id, comment)
                } else {
                    paths.forEach { photoStore.delete(it) }
                }
                markSubtasks = false
                photoPickerReminderId = NO_REMINDER_ID
            },
        )
    }

    if (pendingSubtaskReminderId != NO_REMINDER_ID) {
        val pendingReminder = state.active.firstOrNull { it.id == pendingSubtaskReminderId }
        if (pendingReminder == null) {
            LaunchedEffect(pendingSubtaskReminderId) { pendingSubtaskReminderId = NO_REMINDER_ID }
        } else {
            val subtasks = remember(pendingReminder.description, pendingReminder.descriptionVoicePath) {
                decodeReminderDescription(pendingReminder).filterIsInstance<DescriptionBlock.ChecklistItem>()
            }
            SubtasksCompletionDialog(
                done = subtasks.count { it.checked },
                total = subtasks.size,
                onMarkAllAndComplete = {
                    pendingSubtaskReminderId = NO_REMINDER_ID
                    startCompletion(pendingReminder, true)
                },
                onCompleteAsIs = {
                    pendingSubtaskReminderId = NO_REMINDER_ID
                    startCompletion(pendingReminder, false)
                },
                onDismiss = { pendingSubtaskReminderId = NO_REMINDER_ID },
            )
        }
    }

    if (pendingCommentReminderId != NO_REMINDER_ID) {
        val id = pendingCommentReminderId
        val mark = markSubtasks
        CompletionCommentDialog(
            initialText = "",
            skipLabel = stringResource(R.string.comment_skip),
            onDismiss = { pendingCommentReminderId = NO_REMINDER_ID },
            onSkip = {
                pendingCommentReminderId = NO_REMINDER_ID
                viewModel.completeReminder(id, mark, null)
            },
            onSave = { text ->
                pendingCommentReminderId = NO_REMINDER_ID
                viewModel.completeReminder(id, mark, text)
            },
        )
    }

    if (showRescheduleSheet && !reminder.isCompleted) {
        val now = nowMillis
        val eveningMillis = today.atTime(18, 0).atZone(zone).toInstant().toEpochMilli()
        val eveningDate = if (eveningMillis > now) today else today.plusDays(1)
        val evening = eveningDate.atTime(18, 0).atZone(zone).toInstant().toEpochMilli()
        val tomorrow = today.plusDays(1).atTime(9, 0).atZone(zone).toInstant().toEpochMilli()
        fun applyReschedule(newDue: Long) {
            viewModel.reschedule(reminder.id, newDue)
            showRescheduleSheet = false
        }
        ModalBottomSheet(
            onDismissRequest = { showRescheduleSheet = false },
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = PomniSpacing.lg)
                    .padding(bottom = PomniSpacing.xl)
                    .testTag("view_reschedule_sheet"),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = stringResource(R.string.reschedule_title),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = PomniSpacing.sm, vertical = PomniSpacing.sm),
                )
                ViewRescheduleRow(
                    label = stringResource(R.string.reschedule_in_hour),
                    tag = "view_reschedule_in_hour",
                    onClick = { applyReschedule(now + 60L * 60L * 1000L) },
                )
                ViewRescheduleRow(
                    label = stringResource(R.string.reschedule_evening),
                    tag = "view_reschedule_evening",
                    onClick = { applyReschedule(evening) },
                )
                ViewRescheduleRow(
                    label = stringResource(R.string.reschedule_tomorrow),
                    tag = "view_reschedule_tomorrow",
                    onClick = { applyReschedule(tomorrow) },
                )
                ViewRescheduleRow(
                    label = stringResource(R.string.reschedule_pick_datetime),
                    tag = "view_reschedule_pick",
                    onClick = {
                        showRescheduleSheet = false
                        showRescheduleDatePicker = true
                    },
                )
            }
        }
    }

    if (showRescheduleDatePicker) {
        val currentDate = reminder.dueAtUtc.takeIf { it > 0 }?.let {
            Instant.ofEpochMilli(it).atZone(zone).toLocalDate()
        } ?: today
        PomniDatePickerDialog(
            initialDate = currentDate,
            today = today,
            allowPastDates = false,
            onSelect = { date ->
                rescheduleDateEpoch = date.toEpochDay()
                showRescheduleDatePicker = false
                showRescheduleTimePicker = true
            },
            onDismiss = { showRescheduleDatePicker = false },
        )
    }

    if (showRescheduleTimePicker) {
        val selectedDate = rescheduleDateEpoch
            .takeIf { it != Long.MIN_VALUE }
            ?.let { LocalDate.ofEpochDay(it) }
            ?: today
        val currentTime = remember(reminder.dueAtUtc, zone) {
            Instant.ofEpochMilli(reminder.dueAtUtc).atZone(zone).toLocalTime()
        }
        PomniTimePickerSheet(
            date = selectedDate,
            initialHour = currentTime.hour,
            initialMinute = currentTime.minute,
            timeFormat = timeFormat,
            onConfirm = { hour, minute ->
                viewModel.reschedule(
                    reminder.id,
                    dueAtMillis(selectedDate, LocalTime.of(hour, minute), zone),
                )
                rescheduleDateEpoch = Long.MIN_VALUE
                showRescheduleTimePicker = false
            },
            onDismiss = { showRescheduleTimePicker = false },
        )
    }
}

@Composable
private fun ViewRescheduleRow(
    label: String,
    tag: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = PomniSpacing.sm)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}
