package com.pomni.app.ui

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
}
