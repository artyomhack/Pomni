package com.pomni.app.ui.calendar

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pomni.app.R
import com.pomni.app.data.DescriptionBlock
import com.pomni.app.data.DescriptionCodec
import com.pomni.app.data.PhotoStore
import com.pomni.app.data.TimeFormat
import com.pomni.app.data.TopicIconStorage
import com.pomni.app.data.VoiceNoteStore
import com.pomni.app.data.db.CompletionVersion
import com.pomni.app.data.db.Recurrence
import com.pomni.app.data.db.Reminder
import com.pomni.app.data.db.Topic
import com.pomni.app.data.db.Urgency
import com.pomni.app.data.db.resolvedCompletionPhotoPaths
import com.pomni.app.data.db.resolvedTopicIds
import com.pomni.app.data.decodeReminderDescription
import com.pomni.app.data.toggleChecklistItem
import com.pomni.app.ui.CompletionCommentDialog
import com.pomni.app.ui.PhotoFullscreenViewer
import com.pomni.app.ui.PhotoSelectionDialog
import com.pomni.app.ui.PhotoThumbnailView
import com.pomni.app.ui.SubtasksCompletionDialog
import com.pomni.app.ui.TopicAvatar
import com.pomni.app.ui.TopicChip
import com.pomni.app.ui.ZoomablePhotoView
import com.pomni.app.ui.dayLabelRes
import com.pomni.app.ui.description.DescriptionContent
import com.pomni.app.ui.formatClockMain
import com.pomni.app.ui.formatClockPeriod
import com.pomni.app.ui.formatClockTime
import com.pomni.app.ui.personalization.TopicColors
import com.pomni.app.ui.recurrenceLabelRes
import com.pomni.app.ui.theme.UrgencyColors
import com.pomni.app.ui.UrgencyLevelBars
import com.pomni.app.ui.urgencyLabelRes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private const val NO_REMINDER_ID = 0L

@Composable
fun CalendarScreen(
    viewModel: CalendarViewModel,
    photoStore: PhotoStore,
    iconStore: TopicIconStorage,
    topics: List<Topic>,
    bottomBar: @Composable () -> Unit = {},
    zone: ZoneId = ZoneId.systemDefault(),
    timeFormat: TimeFormat = TimeFormat.HOURS_24,
    onPlannedClick: (Long) -> Unit = {},
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val voiceNoteStore = remember(context) { VoiceNoteStore(context) }
    val dayFormatter = remember { DateTimeFormatter.BASIC_ISO_DATE }
    val timeFormatter = remember(timeFormat) {
        if (timeFormat == TimeFormat.HOURS_24) {
            DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)
        } else {
            DateTimeFormatter.ofPattern("h:mm a", Locale.US)
        }
    }
    val monthFormatter = remember { DateTimeFormatter.ofPattern("LLLL yyyy", Locale.forLanguageTag("ru")) }
    val topicById = remember(topics) { topics.associateBy { it.id } }
    var detailReminderId by rememberSaveable { mutableLongStateOf(NO_REMINDER_ID) }
    var photoPickerReminderId by rememberSaveable { mutableLongStateOf(NO_REMINDER_ID) }
    var pendingSubtaskReminderId by rememberSaveable { mutableLongStateOf(NO_REMINDER_ID) }
    var photoPickerMarkSubtasks by rememberSaveable { mutableStateOf(false) }
    var pendingCommentReminderId by rememberSaveable { mutableLongStateOf(NO_REMINDER_ID) }
    var pendingCommentMarkSubtasks by rememberSaveable { mutableStateOf(false) }

    val startCompletion: (Reminder, Boolean) -> Unit = { reminder, markSubtasksDone ->
        detailReminderId = NO_REMINDER_ID
        if (reminder.requirePhotoConfirmation) {
            photoPickerMarkSubtasks = markSubtasksDone
            photoPickerReminderId = reminder.id
        } else {
            pendingCommentMarkSubtasks = markSubtasksDone
            pendingCommentReminderId = reminder.id
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = bottomBar,
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .imePadding()
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.calendar_title),
                    style = MaterialTheme.typography.headlineLarge,
                    modifier = Modifier.weight(1f),
                )
                if (state.month != java.time.YearMonth.from(state.today) || state.selectedDay != state.today) {
                    TextButton(
                        onClick = viewModel::goToToday,
                        modifier = Modifier.testTag("calendar_today_button"),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.calendar_today),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val prevDescription = stringResource(R.string.calendar_prev_month)
                TextButton(
                    onClick = viewModel::showPreviousMonth,
                    modifier = Modifier
                        .testTag("calendar_prev_month")
                        .semantics { contentDescription = prevDescription },
                ) {
                    Text(
                        text = stringResource(R.string.calendar_prev_symbol),
                        style = MaterialTheme.typography.headlineMedium,
                    )
                }
                Text(
                    text = state.month.format(monthFormatter)
                        .replaceFirstChar { it.titlecase(Locale.forLanguageTag("ru")) },
                    style = MaterialTheme.typography.titleLarge,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
                val nextDescription = stringResource(R.string.calendar_next_month)
                TextButton(
                    onClick = viewModel::showNextMonth,
                    modifier = Modifier
                        .testTag("calendar_next_month")
                        .semantics { contentDescription = nextDescription },
                ) {
                    Text(
                        text = stringResource(R.string.calendar_next_symbol),
                        style = MaterialTheme.typography.headlineMedium,
                    )
                }
            }
            Column(modifier = Modifier.testTag("calendar_grid")) {
                Row(modifier = Modifier.fillMaxWidth()) {
                    DayOfWeek.values().forEach { day ->
                        Text(
                            text = stringResource(dayLabelRes(day)),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .weight(1f)
                                .padding(vertical = 6.dp),
                        )
                    }
                }
                monthGrid(state.month).chunked(7).forEach { week ->
                    Row(modifier = Modifier.fillMaxWidth()) {
                        week.forEach { date ->
                            if (date == null) {
                                Spacer(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp),
                                )
                            } else {
                                val hasCompleted = state.completedByDay.containsKey(date)
                                val hasActive = state.activeByDay.containsKey(date)
                                val selected = date == state.selectedDay
                                val isToday = date == state.today
                                val dayTag = dayFormatter.format(date)
                                val markerColor = if (selected) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.primary
                                }
                                val pillShape = RoundedCornerShape(percent = 50)
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .testTag("calendar_day_$dayTag")
                                            .clip(pillShape)
                                            .then(
                                                if (isToday && !selected) {
                                                    Modifier.border(
                                                        width = 1.5.dp,
                                                        color = MaterialTheme.colorScheme.primary,
                                                        shape = pillShape,
                                                    )
                                                } else {
                                                    Modifier
                                                },
                                            )
                                            .background(
                                                if (selected) {
                                                    MaterialTheme.colorScheme.primary
                                                } else {
                                                    Color.Transparent
                                                },
                                            )
                                            .clickable { viewModel.selectDay(date) }
                                            .padding(horizontal = 10.dp, vertical = 4.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) {
                                        Text(
                                            text = date.dayOfMonth.toString(),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = if (selected) {
                                                MaterialTheme.colorScheme.onPrimary
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
                                            },
                                        )
                                        if (hasCompleted || hasActive) {
                                            Row(
                                                modifier = Modifier.padding(top = 2.dp),
                                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                if (hasCompleted) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(4.dp)
                                                            .clip(pillShape)
                                                            .background(markerColor)
                                                            .testTag("calendar_completed_marker_$dayTag"),
                                                    )
                                                }
                                                if (hasActive) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(5.dp)
                                                            .border(1.dp, markerColor, pillShape)
                                                            .testTag("calendar_active_marker_$dayTag"),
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
            }
            Spacer(modifier = Modifier.height(8.dp))
            val selectedDay = state.selectedDay
            val plannedItems = selectedDay?.let { state.activeByDay[it] }.orEmpty()
            val completedItems = selectedDay?.let { state.completedByDay[it] }.orEmpty()
            when {
                state.activeByDay.isEmpty() && state.completedByDay.isEmpty() -> Text(
                    text = stringResource(R.string.calendar_empty_all),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp)
                        .testTag("calendar_empty"),
                )
                plannedItems.isEmpty() && completedItems.isEmpty() -> Text(
                    text = stringResource(R.string.calendar_empty_day),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp)
                        .testTag("calendar_empty"),
                )
                else -> Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("calendar_day_list"),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (plannedItems.isNotEmpty()) {
                        Text(
                            text = stringResource(R.string.calendar_section_planned),
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                        plannedItems.forEach { reminder ->
                            PlannedCalendarItem(
                                reminder = reminder,
                                zone = zone,
                                timeFormatter = timeFormatter,
                                topics = reminder.resolvedTopicIds.mapNotNull { topicById[it] },
                                iconStore = iconStore,
                                onClick = { onPlannedClick(reminder.id) },
                            )
                        }
                    }
                    if (completedItems.isNotEmpty()) {
                        Text(
                            text = stringResource(R.string.calendar_section_completed),
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                        completedItems.forEach { reminder ->
                            CalendarItem(
                                reminder = reminder,
                                zone = zone,
                                timeFormatter = timeFormatter,
                                topics = reminder.resolvedTopicIds.mapNotNull { topicById[it] },
                                iconStore = iconStore,
                                photoStore = photoStore,
                                onSaveComment = { text -> viewModel.updateCompletionComment(reminder.id, text) },
                                onClick = { onPlannedClick(reminder.id) },
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(96.dp))
        }
    }

    if (detailReminderId != NO_REMINDER_ID) {
        val reminderId = detailReminderId
        val reminder = state.completedByDay.values
            .asSequence()
            .flatten()
            .firstOrNull { it.id == reminderId }
            ?: state.activeByDay.values
                .asSequence()
                .flatten()
                .firstOrNull { it.id == reminderId }
        if (reminder == null) {
            LaunchedEffect(reminderId) { detailReminderId = NO_REMINDER_ID }
        } else {
            CalendarDetailSheet(
                reminder = reminder,
                isCompleted = reminder.isCompleted,
                photoStore = photoStore,
                voiceNoteStore = voiceNoteStore,
                zone = zone,
                timeFormatter = timeFormatter,
                topics = reminder.resolvedTopicIds.mapNotNull { topicById[it] },
                iconStore = iconStore,
                timeFormat = timeFormat,
                onSaveComment = { text -> viewModel.updateCompletionComment(reminderId, text) },
                onDescriptionChange = { description -> viewModel.updateDescription(reminderId, description) },
                onEdit = {
                    detailReminderId = NO_REMINDER_ID
                    onPlannedClick(reminderId)
                },
                onComplete = {
                    val hasOpenSubtasks = decodeReminderDescription(reminder)
                        .filterIsInstance<DescriptionBlock.ChecklistItem>()
                        .any { !it.checked }
                    if (hasOpenSubtasks) {
                        pendingSubtaskReminderId = reminderId
                    } else {
                        startCompletion(reminder, false)
                    }
                },
                onDelete = {
                    // Мягкое удаление: файлы и версии сохраняются для восстановления из корзины.
                    viewModel.softDeleteReminder(reminderId)
                    detailReminderId = NO_REMINDER_ID
                },
                onReturnToActive = { viewModel.setCompleted(reminderId, false) },
                onSavePhoto = { path ->
                    withContext(Dispatchers.IO) { photoStore.saveToGallery(path) }
                },
                versions = state.versionsByReminder[reminderId].orEmpty(),
                onRestoreVersion = viewModel::restoreVersion,
                onDeleteVersion = viewModel::deleteVersion,
                onClearHistory = { viewModel.clearVersionHistory(reminderId) },
                onDismiss = { detailReminderId = NO_REMINDER_ID },
            )
        }
    }

    if (photoPickerReminderId != NO_REMINDER_ID) {
        val reminderId = photoPickerReminderId
        val pickerReminder = state.activeByDay.values
            .asSequence()
            .flatten()
            .firstOrNull { it.id == reminderId }
            ?: state.completedByDay.values
                .asSequence()
                .flatten()
                .firstOrNull { it.id == reminderId }
        val pickerTopic = pickerReminder?.resolvedTopicIds?.mapNotNull { topicById[it] }?.firstOrNull()
        PhotoSelectionDialog(
            reminderId = reminderId,
            initialPhotos = emptyList(),
            photoStore = photoStore,
            showComment = true,
            reminderTitle = pickerReminder?.text.orEmpty(),
            reminderDueAtUtc = pickerReminder?.dueAtUtc,
            topic = pickerTopic,
            iconStore = iconStore,
            timeFormat = timeFormat,
            allowSkipPhoto = pickerReminder?.urgency == Urgency.URGENT && pickerReminder.requirePhotoConfirmation,
            onDismiss = {
                photoPickerReminderId = NO_REMINDER_ID
                photoPickerMarkSubtasks = false
            },
            onConfirm = { paths, comment ->
                val completed = viewModel.completeWithPhoto(reminderId, paths)
                if (completed) {
                    if (photoPickerMarkSubtasks) viewModel.markSubtasksDone(reminderId)
                    if (comment.isNotBlank()) viewModel.updateCompletionComment(reminderId, comment)
                } else {
                    // Напоминание удалено, пока выбирали фото: не оставляем файлы-сироты.
                    paths.forEach { photoStore.delete(it) }
                }
                photoPickerMarkSubtasks = false
                photoPickerReminderId = NO_REMINDER_ID
            },
        )
    }

    if (pendingSubtaskReminderId != NO_REMINDER_ID) {
        val reminderId = pendingSubtaskReminderId
        val pendingReminder = state.activeByDay.values
            .asSequence()
            .flatten()
            .firstOrNull { it.id == reminderId }
            ?: state.completedByDay.values
                .asSequence()
                .flatten()
                .firstOrNull { it.id == reminderId }
        if (pendingReminder == null) {
            LaunchedEffect(reminderId) { pendingSubtaskReminderId = NO_REMINDER_ID }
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
        val reminderId = pendingCommentReminderId
        val markSubtasks = pendingCommentMarkSubtasks
        CompletionCommentDialog(
            initialText = "",
            skipLabel = stringResource(R.string.comment_skip),
            onDismiss = { pendingCommentReminderId = NO_REMINDER_ID },
            onSkip = {
                pendingCommentReminderId = NO_REMINDER_ID
                viewModel.completeReminder(reminderId, markSubtasks, null)
            },
            onSave = { text ->
                pendingCommentReminderId = NO_REMINDER_ID
                viewModel.completeReminder(reminderId, markSubtasks, text)
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlannedCalendarItem(
    reminder: Reminder,
    zone: ZoneId,
    timeFormatter: DateTimeFormatter,
    topics: List<Topic>,
    iconStore: TopicIconStorage,
    onClick: () -> Unit,
) {
    val urgencyLabel = stringResource(urgencyLabelRes(reminder.urgency))
    val timeText = Instant.ofEpochMilli(reminder.dueAtUtc).atZone(zone).format(timeFormatter)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("calendar_planned_item_${reminder.id}")
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = timeText,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = reminder.text,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                StatusPill(
                    text = urgencyLabel,
                    emphasized = reminder.urgency == Urgency.URGENT,
                    containerColor = UrgencyColors.container(reminder.urgency),
                    contentColor = UrgencyColors.content(reminder.urgency),
                )
                topics.forEach { topic ->
                    TopicChip(topic = topic, iconStore = iconStore)
                }
            }
            val subtaskItems = remember(reminder.description, reminder.descriptionVoicePath) {
                decodeReminderDescription(reminder).filterIsInstance<DescriptionBlock.ChecklistItem>()
            }
            if (subtaskItems.isNotEmpty()) {
                StatusPill(
                    text = "${stringResource(R.string.subtasks_title)} · ${
                        stringResource(R.string.subtasks_progress, subtaskItems.count { it.checked }, subtaskItems.size)
                    }",
                    emphasized = false,
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CalendarItem(
    reminder: Reminder,
    zone: ZoneId,
    timeFormatter: DateTimeFormatter,
    topics: List<Topic>,
    iconStore: TopicIconStorage,
    photoStore: PhotoStore,
    onSaveComment: (String) -> Unit,
    onClick: () -> Unit,
) {
    val urgencyLabel = stringResource(urgencyLabelRes(reminder.urgency))
    val timeText = Instant.ofEpochMilli(completionTime(reminder)).atZone(zone).format(timeFormatter)
    val commentDescription = stringResource(R.string.comment_edit)
    val photoPaths = reminder.resolvedCompletionPhotoPaths
    var editingComment by rememberSaveable(reminder.id) { mutableStateOf(false) }
    var commentDraft by rememberSaveable(reminder.id) { mutableStateOf(reminder.completionComment.orEmpty()) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("calendar_item_${reminder.id}")
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = timeText,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = reminder.text,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                StatusPill(
                    text = urgencyLabel,
                    emphasized = reminder.urgency == Urgency.URGENT,
                    containerColor = UrgencyColors.container(reminder.urgency),
                    contentColor = UrgencyColors.content(reminder.urgency),
                )
                topics.forEach { topic ->
                    TopicChip(topic = topic, iconStore = iconStore)
                }
                StatusPill(
                    text = stringResource(R.string.completed_mark),
                    emphasized = false,
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (reminder.requirePhotoConfirmation && photoPaths.isEmpty()) {
                    StatusPill(
                        text = stringResource(R.string.no_photo_confirmation_mark),
                        emphasized = false,
                        containerColor = UrgencyColors.container(Urgency.IMPORTANT),
                        contentColor = UrgencyColors.content(Urgency.IMPORTANT),
                    )
                }
            }
            val subtaskItems = remember(reminder.description, reminder.descriptionVoicePath) {
                decodeReminderDescription(reminder).filterIsInstance<DescriptionBlock.ChecklistItem>()
            }
            if (subtaskItems.isNotEmpty()) {
                StatusPill(
                    text = "${stringResource(R.string.subtasks_title)} · ${
                        stringResource(R.string.subtasks_progress, subtaskItems.count { it.checked }, subtaskItems.size)
                    }",
                    emphasized = false,
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                )
            }
            if (photoPaths.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.testTag("calendar_item_photos_${reminder.id}"),
                ) {
                    photoPaths.forEachIndexed { index, path ->
                        PhotoThumbnailView(
                            photoStore = photoStore,
                            relativePath = path,
                            maxSidePx = 384,
                            modifier = Modifier
                                .size(96.dp)
                                .clip(MaterialTheme.shapes.small)
                                .testTag(
                                    if (index == 0) {
                                        "photo_thumbnail_${reminder.id}"
                                    } else {
                                        "photo_thumbnail_${reminder.id}_$index"
                                    },
                                ),
                        )
                    }
                }
            }
            val comment = reminder.completionComment
            if (editingComment) {
                TextField(
                    value = commentDraft,
                    onValueChange = { commentDraft = it },
                    placeholder = {
                        Text(
                            text = stringResource(R.string.comment_field_placeholder),
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                            fontStyle = FontStyle.Italic,
                        )
                    },
                    minLines = 2,
                    maxLines = 5,
                    shape = RoundedCornerShape(16.dp),
                    colors = commentFieldColors(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("comment_edit_field_${reminder.id}"),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        onClick = {
                            editingComment = false
                            commentDraft = reminder.completionComment.orEmpty()
                        },
                        modifier = Modifier.testTag("comment_cancel_button_${reminder.id}"),
                    ) {
                        Text(stringResource(R.string.cancel))
                    }
                    Button(
                        onClick = {
                            onSaveComment(commentDraft)
                            editingComment = false
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("comment_save_button_${reminder.id}"),
                        shape = RoundedCornerShape(percent = 50),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                    ) {
                        Text(stringResource(R.string.comment_save), style = MaterialTheme.typography.labelLarge)
                    }
                }
            } else {
                if (!comment.isNullOrBlank()) {
                    Text(
                        text = comment,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.testTag("comment_text_${reminder.id}"),
                    )
                }
                TextButton(
                    onClick = {
                        commentDraft = reminder.completionComment.orEmpty()
                        editingComment = true
                    },
                    modifier = Modifier
                        .testTag("comment_edit_button_${reminder.id}")
                        .semantics { contentDescription = commentDescription },
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_edit),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(
                            if (comment.isNullOrBlank()) R.string.comment_add else R.string.comment_edit,
                        ),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}

@Composable
private fun commentFieldColors() = TextFieldDefaults.colors(
    focusedContainerColor = MaterialTheme.colorScheme.primaryContainer,
    unfocusedContainerColor = MaterialTheme.colorScheme.primaryContainer,
    disabledContainerColor = MaterialTheme.colorScheme.primaryContainer,
    focusedIndicatorColor = Color.Transparent,
    unfocusedIndicatorColor = Color.Transparent,
    disabledIndicatorColor = Color.Transparent,
    cursorColor = MaterialTheme.colorScheme.primary,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CalendarDetailSheet(
    reminder: Reminder,
    isCompleted: Boolean,
    photoStore: PhotoStore,
    voiceNoteStore: VoiceNoteStore,
    zone: ZoneId,
    timeFormatter: DateTimeFormatter,
    topics: List<Topic>,
    iconStore: TopicIconStorage,
    timeFormat: TimeFormat = TimeFormat.HOURS_24,
    onSaveComment: (String) -> Unit,
    onDescriptionChange: (String?) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onComplete: () -> Unit,
    onReschedule: (() -> Unit)? = null,
    onSavePhoto: suspend (String) -> Boolean,
    onDismiss: () -> Unit,
    onReturnToActive: () -> Unit = {},
    versions: List<CompletionVersion> = emptyList(),
    onRestoreVersion: (Long) -> Unit = {},
    onDeleteVersion: (Long) -> Unit = {},
    onClearHistory: () -> Unit = {},
    nowMillis: Long = System.currentTimeMillis(),
) {
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var viewedVersionId by rememberSaveable(reminder.id) { mutableStateOf<Long?>(null) }
    var pendingRestoreVersionId by remember { mutableStateOf<Long?>(null) }
    var pendingDeleteVersionId by remember { mutableStateOf<Long?>(null) }
    var showClearHistoryConfirm by remember { mutableStateOf(false) }
    LaunchedEffect(versions) {
        if (viewedVersionId != null && versions.none { it.id == viewedVersionId }) {
            viewedVersionId = null
        }
    }
    val photoPaths = reminder.resolvedCompletionPhotoPaths
    val showNoPhotoWarning = isCompleted && reminder.requirePhotoConfirmation && photoPaths.isEmpty()
    val timeMillis = if (isCompleted) completionTime(reminder) else reminder.dueAtUtc
    val timeZoned = remember(timeMillis, zone) { Instant.ofEpochMilli(timeMillis).atZone(zone) }
    val timeText = remember(timeMillis, zone, timeFormat) {
        formatClockMain(timeZoned.hour, timeZoned.minute, timeFormat)
    }
    val timePeriod = formatClockPeriod(timeZoned.hour, timeFormat)
    val dateFormatter = remember { DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.forLanguageTag("ru")) }
    val dateText = remember(timeMillis, zone, dateFormatter) {
        Instant.ofEpochMilli(timeMillis)
            .atZone(zone)
            .toLocalDate()
            .format(dateFormatter)
            .replaceFirstChar { it.titlecase(Locale.forLanguageTag("ru")) }
    }
    val statusLabel = stringResource(
        if (isCompleted) R.string.calendar_detail_completed_at else R.string.calendar_detail_planned_for,
    )
    val relativeLabel = if (isCompleted) {
        val lateBy = completionTime(reminder) - reminder.dueAtUtc
        if (lateBy <= 0L) {
            stringResource(R.string.calendar_detail_on_time)
        } else {
            val duration = formatRelativeDuration(lateBy)
            if (duration == null) {
                stringResource(R.string.calendar_detail_late)
            } else {
                stringResource(R.string.calendar_detail_late_for, duration)
            }
        }
    } else {
        val diff = reminder.dueAtUtc - nowMillis
        if (diff >= 0L) {
            val duration = formatRelativeDuration(diff)
            if (duration == null) {
                stringResource(R.string.calendar_detail_due_now)
            } else {
                stringResource(R.string.calendar_detail_due_soon, duration)
            }
        } else {
            val duration = formatRelativeDuration(-diff)
            if (duration == null) {
                stringResource(R.string.overdue)
            } else {
                stringResource(R.string.calendar_detail_overdue_for, duration)
            }
        }
    }
    var visible by remember { mutableStateOf(false) }
    var closing by remember { mutableStateOf(false) }
    val closeScope = rememberCoroutineScope()
    val contentScrollState = rememberScrollState()
    val commentScope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    fun requestClose() {
        if (closing) return
        closing = true
        visible = false
        closeScope.launch {
            delay(200)
            onDismiss()
        }
    }
    LaunchedEffect(Unit) { visible = true }
    val view = LocalView.current
    SideEffect {
        (view.parent as? DialogWindowProvider)?.window?.setDimAmount(0f)
    }

    Dialog(
        onDismissRequest = { requestClose() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            val scrimAlpha by animateFloatAsState(
                targetValue = if (visible) 0.42f else 0f,
                animationSpec = tween(durationMillis = 200),
                label = "calendar_detail_scrim",
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = scrimAlpha))
                    .pointerInput(Unit) { detectTapGestures { requestClose() } },
            )
            AnimatedVisibility(
                visible = visible,
                enter = slideInVertically(
                    animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
                    initialOffsetY = { fullHeight -> fullHeight },
                ) + fadeIn(animationSpec = tween(durationMillis = 200)),
                exit = slideOutVertically(
                    animationSpec = tween(durationMillis = 200, easing = FastOutLinearInEasing),
                    targetOffsetY = { fullHeight -> fullHeight },
                ) + fadeOut(animationSpec = tween(durationMillis = 200)),
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(),
                    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    val viewedVersion = viewedVersionId?.let { id -> versions.firstOrNull { it.id == id } }
                    if (viewedVersion != null) {
                        VersionDetailView(
                            version = viewedVersion,
                            photoStore = photoStore,
                            zone = zone,
                            timeFormat = timeFormat,
                            onBack = { viewedVersionId = null },
                            onRestore = { pendingRestoreVersionId = viewedVersion.id },
                            onDelete = { pendingDeleteVersionId = viewedVersion.id },
                        )
                    } else {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                            .navigationBarsPadding()
                            .imePadding(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                modifier = Modifier
                                    .shadow(1.dp, RoundedCornerShape(percent = 50))
                                    .clip(RoundedCornerShape(percent = 50))
                                    .background(MaterialTheme.colorScheme.surface)
                                    .padding(horizontal = 16.dp, vertical = 11.dp)
                                    .testTag("calendar_detail_status"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.onSurface),
                                )
                                Text(
                                    text = statusLabel,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.testTag("calendar_detail_status_text"),
                                )
                            }
                            if (showNoPhotoWarning) {
                                Spacer(modifier = Modifier.width(8.dp))
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(percent = 50))
                                        .background(UrgencyColors.container(Urgency.IMPORTANT))
                                        .padding(horizontal = 12.dp, vertical = 8.dp)
                                        .testTag("calendar_detail_no_photo_mark"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_camera),
                                        contentDescription = null,
                                        tint = UrgencyColors.content(Urgency.IMPORTANT),
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Text(
                                        text = stringResource(R.string.no_photo_confirmation_mark),
                                        style = MaterialTheme.typography.labelMedium.copy(fontSize = 13.sp),
                                        color = UrgencyColors.content(Urgency.IMPORTANT),
                                        maxLines = 2,
                                    )
                                }
                            } else {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                            if (!isCompleted) {
                                DetailCircleButton(
                                    iconRes = R.drawable.ic_edit,
                                    contentDescription = stringResource(R.string.calendar_detail_edit),
                                    onClick = onEdit,
                                    modifier = Modifier.testTag("calendar_detail_edit"),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                DetailCircleButton(
                                    iconRes = R.drawable.ic_delete,
                                    contentDescription = stringResource(R.string.calendar_detail_delete),
                                    onClick = { showDeleteConfirm = true },
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.testTag("calendar_detail_delete"),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                            }
                            IconButton(
                                onClick = { requestClose() },
                                modifier = Modifier
                                    .size(48.dp)
                                    .shadow(1.dp, CircleShape)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surface)
                                    .testTag("calendar_detail_close"),
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_close),
                                    contentDescription = stringResource(R.string.close),
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .verticalScroll(contentScrollState)
                                .padding(horizontal = 20.dp)
                                .testTag("calendar_detail_sheet"),
                        ) {
                            // Без большого пустого отступа сверху: информация начинается сразу под
                            // верхней панелью и не висит посередине экрана.
                            Spacer(modifier = Modifier.height(16.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_calendar),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp),
                                )
                                Text(
                                    text = dateText,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.testTag("calendar_detail_date"),
                                )
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Row(verticalAlignment = Alignment.Bottom) {
                                Text(
                                    text = timeText,
                                    style = MaterialTheme.typography.headlineLarge.copy(
                                        fontSize = if (timePeriod != null) 56.sp else 64.sp,
                                        lineHeight = if (timePeriod != null) 60.sp else 68.sp,
                                        letterSpacing = (-2).sp,
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.testTag("calendar_detail_time"),
                                )
                                if (timePeriod != null) {
                                    Text(
                                        text = timePeriod,
                                        style = MaterialTheme.typography.titleLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier
                                            .padding(start = 6.dp, bottom = 8.dp)
                                            .testTag("calendar_detail_time_period"),
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Box(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = relativeLabel,
                                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp),
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(percent = 50))
                                            .background(MaterialTheme.colorScheme.primary)
                                            .padding(horizontal = 14.dp, vertical = 9.dp)
                                            .testTag("calendar_detail_relative"),
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(24.dp))

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .shadow(1.dp, RoundedCornerShape(28.dp))
                                    .clip(RoundedCornerShape(28.dp))
                                    .background(MaterialTheme.colorScheme.surface)
                                    .padding(20.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                Text(
                                    text = reminder.text,
                                    style = MaterialTheme.typography.titleLarge.copy(
                                        fontSize = 24.sp,
                                        lineHeight = 30.sp,
                                    ),
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.testTag("calendar_detail_title"),
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .heightIn(min = 32.dp)
                                            .semantics(mergeDescendants = true) {}
                                            .testTag("calendar_detail_urgency_level"),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        UrgencyLevelBars(urgency = reminder.urgency)
                                        Text(
                                            text = stringResource(urgencyLabelRes(reminder.urgency)),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                    topics.forEach { topic ->
                                        DetailTopicChip(topic = topic, iconStore = iconStore)
                                    }
                                }
                                HorizontalDivider(
                                    thickness = 1.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant,
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    DetailMetaItem(
                                        iconRes = R.drawable.ic_repeat,
                                        text = stringResource(recurrenceLabelRes(reminder.recurrence)),
                                    )
                                    if (reminder.alarmEnabled) {
                                        DetailMetaItem(
                                            iconRes = R.drawable.ic_bell,
                                            text = stringResource(R.string.alarm_label),
                                        )
                                    }
                                    if (reminder.requirePhotoConfirmation) {
                                        DetailMetaItem(
                                            iconRes = R.drawable.ic_camera,
                                            text = stringResource(R.string.calendar_detail_need_photo),
                                        )
                                    }
                                }
                            }

                            if (isCompleted && photoPaths.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(16.dp))
                                DetailSectionCard(title = stringResource(R.string.completion_photos_title)) {
                                    DetailPhotoGallery(
                                        photoPaths = photoPaths,
                                        photoStore = photoStore,
                                        onSavePhoto = onSavePhoto,
                                    )
                                }
                            }

                            val descBlocks = remember(reminder.description, reminder.descriptionVoicePath) {
                                decodeReminderDescription(reminder)
                            }
                            val checklistEntries = remember(descBlocks) {
                                descBlocks.withIndex().mapNotNull { (index, block) ->
                                    (block as? DescriptionBlock.ChecklistItem)?.let { index to it }
                                }
                            }
                            val otherBlocks = remember(descBlocks) {
                                descBlocks.filterNot { it is DescriptionBlock.ChecklistItem }
                            }
                            if (checklistEntries.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(16.dp))
                                val doneCount = checklistEntries.count { it.second.checked }
                                DetailSectionCard(
                                    title = "${stringResource(R.string.subtasks_title)} · ${
                                        stringResource(R.string.subtasks_progress, doneCount, checklistEntries.size)
                                    }",
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("calendar_detail_subtasks"),
                                    ) {
                                        checklistEntries.forEach { (index, item) ->
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .padding(vertical = 2.dp)
                                                    .testTag("calendar_detail_subtask_$index"),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Checkbox(
                                                    checked = item.checked,
                                                    onCheckedChange = null,
                                                    modifier = Modifier.testTag("calendar_detail_subtask_checkbox_$index"),
                                                )
                                                Text(
                                                    text = item.text,
                                                    style = MaterialTheme.typography.bodyLarge,
                                                    textDecoration = if (item.checked) TextDecoration.LineThrough else null,
                                                    color = if (item.checked) {
                                                        MaterialTheme.colorScheme.onSurfaceVariant
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurface
                                                    },
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .padding(end = 4.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            if (otherBlocks.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(16.dp))
                                DetailSectionCard(title = stringResource(R.string.description_title)) {
                                    DescriptionContent(
                                        blocks = otherBlocks,
                                        voiceNoteStore = voiceNoteStore,
                                        modifier = Modifier.testTag("calendar_detail_description"),
                                    )
                                }
                            }

                            if (isCompleted) {
                                Spacer(modifier = Modifier.height(16.dp))
                                DetailSectionCard(title = stringResource(R.string.comment_title)) {
                                    val savedComment = reminder.completionComment.orEmpty()
                                    var commentText by rememberSaveable(reminder.id) {
                                        mutableStateOf(savedComment)
                                    }
                                    var justSaved by rememberSaveable(reminder.id) {
                                        mutableStateOf(false)
                                    }
                                    TextField(
                                        value = commentText,
                                        onValueChange = {
                                            commentText = it
                                            justSaved = false
                                        },
                                        placeholder = {
                                            Text(
                                                text = stringResource(R.string.comment_field_placeholder),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        },
                                        minLines = 2,
                                        maxLines = 6,
                                        shape = RoundedCornerShape(16.dp),
                                        colors = commentFieldColors(),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .onFocusChanged { focusState ->
                                                if (focusState.isFocused) {
                                                    commentScope.launch {
                                                        delay(250)
                                                        contentScrollState.animateScrollTo(contentScrollState.maxValue)
                                                    }
                                                }
                                            }
                                            .testTag("calendar_detail_comment"),
                                    )
                                    Button(
                                        onClick = {
                                            onSaveComment(commentText)
                                            justSaved = true
                                            // Сохранение завершает ввод: снимаем фокус и убираем клавиатуру.
                                            focusManager.clearFocus()
                                            keyboardController?.hide()
                                        },
                                        enabled = commentText.trim() != savedComment.trim(),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("calendar_detail_comment_save"),
                                        shape = RoundedCornerShape(percent = 50),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.primary,
                                            contentColor = MaterialTheme.colorScheme.onPrimary,
                                            disabledContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f),
                                            disabledContentColor = MaterialTheme.colorScheme.onPrimary,
                                        ),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.comment_save),
                                            style = MaterialTheme.typography.labelLarge,
                                        )
                                    }
                                    if (justSaved && commentText.trim() == savedComment.trim()) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("calendar_detail_comment_saved"),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Icon(
                                                painter = painterResource(R.drawable.ic_check),
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(16.dp),
                                            )
                                            Text(
                                                text = stringResource(R.string.comment_saved),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.primary,
                                            )
                                        }
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(16.dp))
                            VersionHistorySection(
                                versions = versions,
                                recurrence = reminder.recurrence,
                                photoStore = photoStore,
                                zone = zone,
                                timeFormat = timeFormat,
                                today = remember(nowMillis, zone) {
                                    Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
                                },
                                onVersionClick = { viewedVersionId = it.id },
                                onClearClick = { showClearHistoryConfirm = true },
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                        }

                        if (!isCompleted) {
                            DetailActionBar(
                                requirePhoto = reminder.requirePhotoConfirmation,
                                onComplete = onComplete,
                                onReschedule = onReschedule,
                            )
                        } else {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Button(
                                    onClick = onReturnToActive,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(56.dp)
                                        .testTag("calendar_detail_return_active"),
                                    shape = RoundedCornerShape(percent = 50),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary,
                                    ),
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_repeat),
                                        contentDescription = null,
                                        modifier = Modifier.size(22.dp),
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = stringResource(R.string.calendar_detail_return_active),
                                        style = MaterialTheme.typography.labelLarge,
                                        maxLines = 1,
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

    val pendingRestoreVersion = pendingRestoreVersionId?.let { id -> versions.firstOrNull { it.id == id } }
    if (pendingRestoreVersion != null) {
        VersionRestoreConfirmDialog(
            version = pendingRestoreVersion,
            photoStore = photoStore,
            zone = zone,
            timeFormat = timeFormat,
            onDismiss = { pendingRestoreVersionId = null },
            onConfirm = {
                pendingRestoreVersionId = null
                viewedVersionId = null
                onRestoreVersion(pendingRestoreVersion.id)
            },
        )
    }
    val pendingDeleteVersion = pendingDeleteVersionId?.let { id -> versions.firstOrNull { it.id == id } }
    if (pendingDeleteVersion != null) {
        VersionDeleteConfirmDialog(
            onDismiss = { pendingDeleteVersionId = null },
            onConfirm = {
                pendingDeleteVersionId = null
                viewedVersionId = null
                onDeleteVersion(pendingDeleteVersion.id)
            },
        )
    }
    if (showClearHistoryConfirm) {
        val removableCount = run {
            val current = versions.firstOrNull { it.isCurrent } ?: versions.firstOrNull()
            versions.count { it.id != current?.id }
        }
        val removableLabel = pluralStringResource(R.plurals.versions_count, removableCount, removableCount)
        AlertDialog(
            onDismissRequest = { showClearHistoryConfirm = false },
            title = { Text(stringResource(R.string.version_clear_confirm_title)) },
            text = { Text(stringResource(R.string.version_clear_confirm_text, removableLabel)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearHistoryConfirm = false
                        onClearHistory()
                    },
                    modifier = Modifier.testTag("version_clear_confirm"),
                ) {
                    Text(stringResource(R.string.version_clear_confirm_action))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showClearHistoryConfirm = false },
                    modifier = Modifier.testTag("version_clear_cancel"),
                ) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(stringResource(R.string.delete_title)) },
            text = { Text(stringResource(R.string.delete_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete()
                    },
                    modifier = Modifier.testTag("calendar_detail_delete_confirm"),
                ) {
                    Text(stringResource(R.string.confirm_delete))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDeleteConfirm = false },
                    modifier = Modifier.testTag("calendar_detail_delete_cancel"),
                ) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}

private fun formatVersionDateTime(
    millis: Long,
    zone: ZoneId,
    timeFormat: TimeFormat,
    withYear: Boolean,
): String {
    val zoned = Instant.ofEpochMilli(millis).atZone(zone)
    val pattern = if (withYear) "d MMMM yyyy" else "d MMMM"
    val date = zoned.format(DateTimeFormatter.ofPattern(pattern, Locale.forLanguageTag("ru")))
    return "$date, ${formatClockTime(zoned.hour, zoned.minute, timeFormat)}"
}

private fun versionNotePreview(version: CompletionVersion): String? =
    version.completionComment?.lineSequence()?.firstOrNull()?.trim()?.takeIf { it.isNotBlank() }

@Composable
private fun VersionHistorySection(
    versions: List<CompletionVersion>,
    recurrence: Recurrence,
    photoStore: PhotoStore,
    zone: ZoneId,
    timeFormat: TimeFormat,
    today: LocalDate,
    onVersionClick: (CompletionVersion) -> Unit,
    onClearClick: () -> Unit,
) {
    if (versions.isEmpty()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(1.dp, RoundedCornerShape(22.dp))
                .clip(RoundedCornerShape(22.dp))
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 16.dp, vertical = 14.dp)
                .testTag("version_history_empty"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_clock),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = stringResource(R.string.version_history_empty),
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }
    val isRecurring = recurrence != Recurrence.NONE
    val subtitle = if (isRecurring) {
        stringResource(R.string.version_history_sub_recurring)
    } else {
        pluralStringResource(R.plurals.versions_count, versions.size, versions.size)
    }
    val grouped = remember(versions, isRecurring, zone) {
        if (!isRecurring) {
            emptyList()
        } else {
            versions.groupBy { version ->
                Instant.ofEpochMilli(version.dueAtUtc).atZone(zone).toLocalDate()
            }.entries.sortedByDescending { it.key }
        }
    }
    val currentId = versions.firstOrNull { it.isCurrent }?.id ?: versions.first().id
    val removableCount = versions.count { it.id != currentId }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("version_history"),
    ) {
        Text(
            text = stringResource(R.string.version_history_title),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag("version_history_subtitle"),
        )
        Spacer(modifier = Modifier.height(10.dp))
        if (isRecurring) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                grouped.forEach { (day, dayVersions) ->
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 2.dp)
                                .testTag("version_group_${DateTimeFormatter.BASIC_ISO_DATE.format(day)}"),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val dayText = day.format(
                                DateTimeFormatter.ofPattern("d MMMM", Locale.forLanguageTag("ru")),
                            )
                            val groupLabel = when (day) {
                                today -> stringResource(R.string.version_group_today, dayText)
                                today.minusDays(1) -> stringResource(R.string.version_group_yesterday, dayText)
                                else -> dayText
                            }
                            Text(
                                text = groupLabel,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = pluralStringResource(
                                    R.plurals.versions_count,
                                    dayVersions.size,
                                    dayVersions.size,
                                ),
                                style = MaterialTheme.typography.labelMedium.copy(fontSize = 13.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                            )
                        }
                        dayVersions.forEach { version ->
                            VersionHistoryCard(
                                version = version,
                                isCurrent = version.id == currentId,
                                photoStore = photoStore,
                                zone = zone,
                                timeFormat = timeFormat,
                                onClick = { onVersionClick(version) },
                            )
                        }
                    }
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                versions.forEach { version ->
                    VersionHistoryCard(
                        version = version,
                        isCurrent = version.id == currentId,
                        photoStore = photoStore,
                        zone = zone,
                        timeFormat = timeFormat,
                        onClick = { onVersionClick(version) },
                    )
                }
            }
        }
        if (removableCount > 0) {
            Spacer(modifier = Modifier.height(8.dp))
            ClearHistoryRow(onClick = onClearClick)
        }
    }
}

@Composable
private fun VersionHistoryCard(
    version: CompletionVersion,
    isCurrent: Boolean,
    photoStore: PhotoStore,
    zone: ZoneId,
    timeFormat: TimeFormat,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(20.dp)
    val note = versionNotePreview(version)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(1.dp, shape)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface)
            .then(
                if (isCurrent) Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary, shape) else Modifier,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 9.dp)
            .testTag("version_card_${version.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(11.dp),
    ) {
        VersionThumbnail(
            version = version,
            photoStore = photoStore,
            size = 56.dp,
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = formatVersionDateTime(version.completedAtUtc, zone, timeFormat, withYear = false),
                style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = note ?: stringResource(R.string.version_no_note),
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (isCurrent) {
            Text(
                text = stringResource(R.string.version_current_badge),
                style = MaterialTheme.typography.labelMedium.copy(fontSize = 13.sp),
                color = MaterialTheme.colorScheme.onPrimary,
                maxLines = 1,
                modifier = Modifier
                    .clip(RoundedCornerShape(percent = 50))
                    .background(MaterialTheme.colorScheme.primary)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
                    .testTag("version_current_badge"),
            )
        } else {
            Icon(
                painter = painterResource(R.drawable.ic_chevron_right),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun VersionThumbnail(
    version: CompletionVersion,
    photoStore: PhotoStore,
    size: androidx.compose.ui.unit.Dp,
) {
    val shape = RoundedCornerShape(14.dp)
    val firstPhoto = version.completionPhotoPaths.firstOrNull()
    if (firstPhoto != null) {
        PhotoThumbnailView(
            photoStore = photoStore,
            relativePath = firstPhoto,
            maxSidePx = 256,
            modifier = Modifier
                .size(size)
                .clip(shape),
        )
    } else {
        val empty = version.completionComment.isNullOrBlank()
        Box(
            modifier = Modifier
                .size(size)
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(if (empty) R.drawable.ic_clock else R.drawable.ic_edit),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
private fun ClearHistoryRow(onClick: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(1.dp, shape)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 9.dp)
            .testTag("version_clear_history"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(11.dp),
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .shadow(1.dp, RoundedCornerShape(14.dp))
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_delete),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(22.dp),
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = stringResource(R.string.version_clear_row_title),
                style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp),
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(R.string.version_clear_row_subtitle),
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(
            painter = painterResource(R.drawable.ic_chevron_right),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun VersionDetailView(
    version: CompletionVersion,
    photoStore: PhotoStore,
    zone: ZoneId,
    timeFormat: TimeFormat,
    onBack: () -> Unit,
    onRestore: () -> Unit,
    onDelete: () -> Unit,
) {
    val photos = version.completionPhotoPaths
    val comment = version.completionComment?.takeIf { it.isNotBlank() }
    val emptyResult = photos.isEmpty() && comment == null
    val heading = when {
        emptyResult -> stringResource(R.string.version_view_heading_empty)
        photos.isEmpty() -> stringResource(R.string.version_view_heading_no_photo)
        else -> stringResource(R.string.version_view_title)
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("version_view"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DetailCircleButton(
                iconRes = R.drawable.ic_arrow_back,
                contentDescription = stringResource(R.string.version_back),
                onClick = onBack,
                modifier = Modifier.testTag("version_view_back"),
            )
            Text(
                text = heading,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp)
                    .testTag("version_view_heading"),
            )
            Spacer(modifier = Modifier.width(48.dp))
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Spacer(modifier = Modifier.height(4.dp))
            if (photos.isNotEmpty()) {
                val pagerState = rememberPagerState(initialPage = 0) { photos.size }
                HorizontalPager(
                    state = pagerState,
                    pageSpacing = 8.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("version_view_photos"),
                ) { page ->
                    ZoomablePhotoView(
                        photoStore = photoStore,
                        relativePath = photos[page],
                        clipShape = RoundedCornerShape(24.dp),
                        modifier = Modifier.testTag("version_view_photo_$page"),
                    )
                }
                if (photos.size > 1) {
                    Text(
                        text = "${pagerState.currentPage + 1} / ${photos.size}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else if (emptyResult) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .shadow(1.dp, RoundedCornerShape(24.dp))
                        .clip(RoundedCornerShape(24.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(horizontal = 18.dp, vertical = 26.dp)
                        .testTag("version_view_empty"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_camera),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(30.dp),
                    )
                    Text(
                        text = stringResource(R.string.version_empty_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = stringResource(R.string.version_empty_subtitle),
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .padding(horizontal = 2.dp)
                        .testTag("version_view_no_photo"),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_camera),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(17.dp),
                    )
                    Text(
                        text = stringResource(R.string.version_no_photo_note),
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (!emptyResult) {
                DetailSectionCard(title = stringResource(R.string.version_comment_label)) {
                    Text(
                        text = comment ?: stringResource(R.string.version_no_note),
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (comment == null) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        modifier = Modifier.testTag("version_view_comment"),
                    )
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(1.dp, RoundedCornerShape(22.dp))
                    .clip(RoundedCornerShape(22.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 14.dp, vertical = 13.dp)
                    .testTag("version_view_time"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_clock),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp),
                )
                Column {
                    Text(
                        text = stringResource(R.string.version_completed_at_label),
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = formatVersionDateTime(version.completedAtUtc, zone, timeFormat, withYear = true),
                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            DetailCircleButton(
                iconRes = R.drawable.ic_delete,
                contentDescription = stringResource(R.string.version_delete_button),
                onClick = onDelete,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.testTag("version_view_delete"),
            )
            Button(
                onClick = onRestore,
                modifier = Modifier
                    .weight(1f)
                    .height(56.dp)
                    .testTag("version_view_restore"),
                shape = RoundedCornerShape(percent = 50),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                contentPadding = PaddingValues(horizontal = 16.dp),
            ) {
                Text(
                    text = stringResource(R.string.version_restore_button),
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun VersionRestoreConfirmDialog(
    version: CompletionVersion,
    photoStore: PhotoStore,
    zone: ZoneId,
    timeFormat: TimeFormat,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.version_restore_confirm_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.version_restore_confirm_text))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    VersionThumbnail(version = version, photoStore = photoStore, size = 44.dp)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = formatVersionDateTime(version.completedAtUtc, zone, timeFormat, withYear = false),
                            style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = versionNotePreview(version) ?: stringResource(R.string.version_no_note),
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                modifier = Modifier.testTag("version_restore_confirm"),
            ) {
                Text(stringResource(R.string.version_restore_confirm_action))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("version_restore_cancel"),
            ) {
                Text(stringResource(R.string.cancel))
            }
        },
    )
}

@Composable
private fun VersionDeleteConfirmDialog(
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.version_delete_confirm_title)) },
        text = { Text(stringResource(R.string.version_delete_confirm_text)) },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                modifier = Modifier.testTag("version_delete_confirm"),
            ) {
                Text(stringResource(R.string.version_delete_button))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("version_delete_cancel"),
            ) {
                Text(stringResource(R.string.cancel))
            }
        },
    )
}

@Composable
private fun DetailChip(
    text: String,
    containerColor: Color,
    contentColor: Color,
) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium.copy(fontSize = 14.sp),
        color = contentColor,
        modifier = Modifier
            .clip(RoundedCornerShape(percent = 50))
            .background(containerColor)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    )
}

@Composable
private fun DetailTopicChip(
    topic: Topic,
    iconStore: TopicIconStorage,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(percent = 50))
            .background(TopicColors.container(topic.colorKey))
            .padding(start = 8.dp, end = 14.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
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
            style = MaterialTheme.typography.labelMedium.copy(fontSize = 14.sp),
            color = TopicColors.accent(topic.colorKey),
        )
    }
}

@Composable
private fun DetailMetaItem(
    @DrawableRes iconRes: Int,
    text: String,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun DetailActionBar(
    requirePhoto: Boolean,
    onComplete: () -> Unit,
    onReschedule: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Button(
            onClick = onComplete,
            modifier = Modifier
                .weight(1f)
                .height(56.dp)
                .testTag("calendar_detail_complete"),
            shape = RoundedCornerShape(percent = 50),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
            contentPadding = PaddingValues(horizontal = 16.dp),
        ) {
            Icon(
                painter = painterResource(
                    if (requirePhoto) R.drawable.ic_camera else R.drawable.ic_check,
                ),
                contentDescription = null,
                modifier = Modifier.size(22.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(
                    if (requirePhoto) R.string.calendar_detail_complete_with_photo else R.string.calendar_detail_complete,
                ),
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
            )
        }
        if (onReschedule != null) {
            OutlinedButton(
                onClick = onReschedule,
                modifier = Modifier
                    .height(56.dp)
                    .testTag("calendar_detail_reschedule"),
                shape = RoundedCornerShape(percent = 50),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ),
                contentPadding = PaddingValues(horizontal = 14.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_repeat),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.quick_menu_reschedule),
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun DetailCircleButton(
    @DrawableRes iconRes: Int,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.onSurface,
) {
    Box(
        modifier = modifier
            .size(48.dp)
            .shadow(1.dp, CircleShape)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surface)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(22.dp),
        )
    }
}

@Composable
private fun DetailSectionCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(1.dp, RoundedCornerShape(28.dp))
            .clip(RoundedCornerShape(28.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        content()
    }
}

@Composable
private fun DetailPhotoGallery(
    photoPaths: List<String>,
    photoStore: PhotoStore,
    onSavePhoto: suspend (String) -> Boolean,
) {
    val pagerState = rememberPagerState(initialPage = 0) { photoPaths.size }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var saving by remember { mutableStateOf(false) }
    var saveResult by remember { mutableStateOf<Boolean?>(null) }
    var fullscreenPage by remember { mutableStateOf<Int?>(null) }
    val savingLabel = stringResource(R.string.calendar_saving_photo)
    val savedLabel = stringResource(R.string.calendar_photo_saved)
    val saveErrorLabel = stringResource(R.string.calendar_photo_save_error)
    val expandLabel = stringResource(R.string.photo_expand)
    HorizontalPager(
        state = pagerState,
        pageSpacing = 8.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("calendar_detail_photos"),
    ) { page ->
        val path = photoPaths[page]
        Box(modifier = Modifier.fillMaxWidth()) {
            ZoomablePhotoView(
                photoStore = photoStore,
                relativePath = path,
                modifier = Modifier.testTag(
                    if (page == 0) "calendar_detail_photo" else "calendar_detail_photo_$page",
                ),
                onTap = { fullscreenPage = page },
            )
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f))
                    .clickable { fullscreenPage = page }
                    .semantics { contentDescription = expandLabel }
                    .testTag("calendar_detail_photo_expand"),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_fullscreen),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
    val currentPath = photoPaths.getOrElse(pagerState.currentPage) { photoPaths.first() }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "${pagerState.currentPage + 1} / ${photoPaths.size}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .weight(1f)
                .testTag("calendar_detail_photo_counter"),
        )
        Button(
            onClick = {
                if (!saving) {
                    val pathToSave = currentPath
                    scope.launch {
                        saving = true
                        saveResult = null
                        val ok = runCatching { onSavePhoto(pathToSave) }.getOrDefault(false)
                        saving = false
                        saveResult = ok
                    }
                }
            },
            enabled = !saving,
            modifier = Modifier.testTag("calendar_detail_save_photo"),
            shape = RoundedCornerShape(percent = 50),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                disabledContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f),
                disabledContentColor = MaterialTheme.colorScheme.onPrimary,
            ),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
        ) {
            if (saving) {
                CircularProgressIndicator(
                    modifier = Modifier
                        .size(16.dp)
                        .testTag("calendar_save_photo_progress"),
                    color = MaterialTheme.colorScheme.onPrimary,
                    strokeWidth = 2.dp,
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(savingLabel, style = MaterialTheme.typography.labelMedium)
            } else {
                Icon(
                    painter = painterResource(R.drawable.ic_download),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.calendar_detail_save_photo),
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }
    }
    val result = saveResult
    if (result != null) {
        Text(
            text = if (result) "✓ $savedLabel" else saveErrorLabel,
            style = MaterialTheme.typography.labelMedium,
            color = if (result) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
            modifier = Modifier.testTag("calendar_photo_save_result"),
        )
    }
    val pageToExpand = fullscreenPage
    if (pageToExpand != null) {
        PhotoFullscreenViewer(
            photoPaths = photoPaths,
            initialPage = pageToExpand,
            photoStore = photoStore,
            onDismiss = { fullscreenPage = null },
        )
    }
}

@Composable
private fun StatusPill(
    text: String,
    emphasized: Boolean,
    containerColor: Color? = null,
    contentColor: Color? = null,
) {
    val container = containerColor ?: if (emphasized) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
    val content = contentColor ?: if (emphasized) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = content,
        modifier = Modifier
            .clip(RoundedCornerShape(percent = 50))
            .background(container)
            .padding(horizontal = 10.dp, vertical = 4.dp),
    )
}
