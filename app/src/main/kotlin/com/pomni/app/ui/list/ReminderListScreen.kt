package com.pomni.app.ui.list
import androidx.annotation.DrawableRes
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.foundation.layout.Spacer
import com.pomni.app.ui.personalization.TopicColors
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Button
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pomni.app.R
import com.pomni.app.data.DescriptionBlock
import com.pomni.app.data.decodeReminderDescription
import com.pomni.app.data.PhotoStore
import com.pomni.app.data.TopicIconStorage
import com.pomni.app.data.db.Reminder
import com.pomni.app.data.db.Topic
import com.pomni.app.data.db.resolvedTopicIds
import com.pomni.app.data.db.Urgency
import com.pomni.app.ui.CompletionCommentDialog
import com.pomni.app.ui.PhotoSelectionDialog
import com.pomni.app.ui.SubtasksCompletionDialog
import com.pomni.app.ui.DATE_STRIP_DEFAULT_DAYS
import com.pomni.app.ui.activeCountByDay
import com.pomni.app.ui.dateStripDays
import com.pomni.app.ui.TopicAvatar
import com.pomni.app.ui.TopicChip
import com.pomni.app.ui.dayLabelRes
import com.pomni.app.ui.formatListTime
import com.pomni.app.ui.formatShortDate
import com.pomni.app.ui.theme.UrgencyColors
import com.pomni.app.ui.urgencyLabelRes
import com.pomni.app.ui.hasRecordAudioPermission
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale

private const val NO_REMINDER_ID = 0L

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ReminderListScreen(
    viewModel: ReminderListViewModel,
    voiceViewModel: VoiceInputViewModel,
    photoStore: PhotoStore,
    iconStore: TopicIconStorage,
    topics: List<Topic>,
    canScheduleExact: Boolean,
    notificationsEnabled: Boolean,
    microphoneGranted: Boolean,
    snackbarHostState: SnackbarHostState,
    bottomBar: @Composable () -> Unit = {},
    onRequestExactAlarmPermission: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onOpenMicrophoneSettings: () -> Unit,
    onMicrophonePermissionResult: (Boolean) -> Unit = {},
    onAddClick: () -> Unit,
    onReminderClick: (Long) -> Unit,
    onPersonalizationClick: () -> Unit = {},
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val voiceState by voiceViewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val topicById = remember(topics) { topics.associateBy { it.id } }
    val zone = remember { ZoneId.systemDefault() }
    val today = remember(zone) { LocalDate.now(zone) }
    var filterSheetOpen by rememberSaveable { mutableStateOf(false) }

    val recordAudioPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        onMicrophonePermissionResult(granted)
        if (granted) voiceViewModel.recognize()
    }

    val onMicClick: () -> Unit = {
        if (voiceState.isRecognizing) {
            // Повторное нажатие во время записи отменяет распознавание.
            voiceViewModel.cancelRecognition()
        } else {
            if (hasRecordAudioPermission(context)) {
                voiceViewModel.recognize()
            } else {
                recordAudioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }

    var photoPickerReminderId by rememberSaveable { mutableLongStateOf(NO_REMINDER_ID) }
    var photoBusyReminderId by rememberSaveable { mutableLongStateOf(NO_REMINDER_ID) }
    var pendingSubtaskReminderId by rememberSaveable { mutableLongStateOf(NO_REMINDER_ID) }
    var photoPickerMarkSubtasks by rememberSaveable { mutableStateOf(false) }
    var pendingCommentReminderId by rememberSaveable { mutableLongStateOf(NO_REMINDER_ID) }
    var pendingCommentMarkSubtasks by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(state.completed) {
        if (photoBusyReminderId != NO_REMINDER_ID && state.completed.any { it.id == photoBusyReminderId }) {
            photoBusyReminderId = NO_REMINDER_ID
        }
    }

    val startCompletion: (Reminder, Boolean) -> Unit = { reminder, markSubtasksDone ->
        if (reminder.requirePhotoConfirmation) {
            photoBusyReminderId = reminder.id
            photoPickerMarkSubtasks = markSubtasksDone
            photoPickerReminderId = reminder.id
        } else {
            pendingCommentMarkSubtasks = markSubtasksDone
            pendingCommentReminderId = reminder.id
        }
    }

    val onCompleteClick: (Reminder) -> Unit = { reminder ->
        when {
            reminder.id == photoBusyReminderId -> Unit
            reminder.isCompleted -> viewModel.setCompleted(reminder.id, false)
            else -> {
                val hasOpenSubtasks = decodeReminderDescription(reminder)
                    .filterIsInstance<DescriptionBlock.ChecklistItem>()
                    .any { !it.checked }
                if (hasOpenSubtasks) {
                    pendingSubtaskReminderId = reminder.id
                } else {
                    startCompletion(reminder, false)
                }
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = bottomBar,
        floatingActionButton = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                FloatingActionButton(
                    onClick = onMicClick,
                    modifier = Modifier.testTag("mic_button"),
                    shape = CircleShape,
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ) {
                    if (voiceState.isRecognizing) {
                        RecordingWaves(
                            modifier = Modifier.testTag("mic_progress"),
                            color = MaterialTheme.colorScheme.primary,
                        )
                    } else {
                        Icon(
                            painter = painterResource(R.drawable.ic_mic),
                            contentDescription = stringResource(R.string.mic_content_description),
                        )
                    }
                }
                FloatingActionButton(
                    onClick = onAddClick,
                    modifier = Modifier.testTag("fab_add"),
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ) {
                    Text(
                        text = stringResource(R.string.add_symbol),
                        style = MaterialTheme.typography.headlineMedium,
                    )
                }
            }
        },
    ) { padding ->
        val filteredActive = remember(state.active, state.filter, zone) {
            filterReminders(state.active, state.filter, zone)
        }
        val filteredCompleted = remember(state.completed, state.filter, zone) {
            filterReminders(state.completed, state.filter, zone)
        }
        val timelineReminders = remember(filteredActive, filteredCompleted, state.showCompleted) {
            if (state.showCompleted) filteredActive + filteredCompleted else filteredActive
        }
        val completedHeadingDay = state.filter.selectedDay ?: today
        val completedCount = remember(state.completed, completedHeadingDay, zone) {
            completedOnDayCount(state.completed, completedHeadingDay, zone)
        }
        val completedHeading = if (completedHeadingDay == today) {
            stringResource(R.string.list_today_heading)
        } else {
            stringResource(R.string.list_day_heading, formatShortDate(completedHeadingDay))
        }
        val activeCounts = remember(state.active, zone) { activeCountByDay(state.active, zone) }
        val timelineRows = remember(timelineReminders, zone, today) {
            buildTimelineRows(timelineReminders, zone, today)
        }
        val subtaskProgressById = remember(timelineReminders) {
            timelineReminders.mapNotNull { reminder ->
                val items = decodeReminderDescription(reminder).filterIsInstance<DescriptionBlock.ChecklistItem>()
                if (items.isEmpty()) {
                    null
                } else {
                    reminder.id to SubtaskProgress(items.count { it.checked }, items.size)
                }
            }.toMap()
        }
        val dataEmpty = state.active.isEmpty() &&
            !(state.showCompleted && state.completed.isNotEmpty())
        val filteredEmpty = state.filter.isActive &&
            filteredActive.isEmpty() &&
            !(state.showCompleted && filteredCompleted.isNotEmpty())

        // Всё содержимое главного экрана — в одной ленте: при прокрутке шапка,
        // дата, переключатель, права и фильтры плавно уезжают вверх, освобождая место списку.
        LazyColumn(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .testTag("reminder_list"),
            contentPadding = PaddingValues(bottom = 96.dp),
        ) {
            item(key = "header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, top = 8.dp, end = 8.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.headlineLarge,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = onPersonalizationClick,
                        modifier = Modifier.testTag("personalization_button"),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_personalization),
                            contentDescription = stringResource(R.string.personalization_open),
                        )
                    }
                }
            }

            item(key = "date_strip") {
                DateStripRow(
                    today = today,
                    counts = activeCounts,
                    selectedDay = state.filter.selectedDay,
                    onDayClick = viewModel::toggleDay,
                )
            }

            item(key = "show_completed") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = completedHeading,
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f),
                    )
                    CompletedToggleButton(
                        count = completedCount,
                        active = state.showCompleted,
                        onClick = { viewModel.setShowCompleted(!state.showCompleted) },
                    )
                }
            }

            if (!canScheduleExact) {
                item(key = "permission_exact_alarm") {
                    PermissionBanner(
                        iconRes = R.drawable.ic_alarm,
                        title = stringResource(R.string.exact_alarm_title),
                        description = stringResource(R.string.exact_alarm_warning),
                        actionLabel = stringResource(R.string.exact_alarm_grant),
                        onAction = onRequestExactAlarmPermission,
                        descriptionTag = "exact_alarm_warning",
                        actionTag = "exact_alarm_grant_button",
                    )
                }
            }
            if (!notificationsEnabled) {
                item(key = "permission_notifications") {
                    PermissionBanner(
                        iconRes = R.drawable.ic_notification,
                        title = stringResource(R.string.notifications_disabled_title),
                        description = stringResource(R.string.notifications_disabled_hint),
                        actionLabel = stringResource(R.string.notifications_settings),
                        onAction = onOpenNotificationSettings,
                        descriptionTag = "notifications_disabled_hint",
                        actionTag = "notifications_settings_button",
                    )
                }
            }
            if (!microphoneGranted) {
                item(key = "permission_microphone") {
                    PermissionBanner(
                        iconRes = R.drawable.ic_mic,
                        title = stringResource(R.string.microphone_permission_title),
                        description = stringResource(R.string.microphone_permission_hint),
                        actionLabel = stringResource(R.string.microphone_settings),
                        onAction = onOpenMicrophoneSettings,
                        descriptionTag = "microphone_permission_hint",
                        actionTag = "microphone_settings_button",
                    )
                }
            }

            item(key = "filters") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 0.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val activeCount = state.filter.selectedTopicIds.size +
                        state.filter.selectedUrgencies.size +
                        if (state.filter.selectedDay != null) 1 else 0
                    TextButton(
                        onClick = { filterSheetOpen = true },
                        modifier = Modifier.testTag("filter_button"),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_filter),
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (activeCount > 0) {
                                "${stringResource(R.string.filters_title)} ($activeCount)"
                            } else {
                                stringResource(R.string.filters_title)
                            },
                        )
                    }
                }
            }

            if (dataEmpty) {
                item(key = "empty_state") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 72.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(R.string.empty_state),
                            modifier = Modifier.testTag("empty_state"),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                }
            } else if (filteredEmpty) {
                item(key = "empty_filter_state") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 72.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(R.string.empty_filter_state),
                            modifier = Modifier.testTag("empty_filter_state"),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                }
            } else {
                timelineRows.forEach { row ->
                    when (row) {
                        is TimelineRow.DayHeader -> item(key = row.key, contentType = "timeline_day") {
                            TimelineDayHeaderRow(date = row.date, today = today)
                        }
                        is TimelineRow.Hour -> item(key = row.key, contentType = "timeline_hour") {
                            TimelineHourRow(
                                row = row,
                                topicById = topicById,
                                iconStore = iconStore,
                                busyId = photoBusyReminderId,
                                subtaskProgressById = subtaskProgressById,
                                onCompleteClick = onCompleteClick,
                                onReminderClick = { reminder -> onReminderClick(reminder.id) },
                            )
                        }
                    }
                }
            }
        }
    }

    if (filterSheetOpen) {
        ModalBottomSheet(
            onDismissRequest = { filterSheetOpen = false },
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp)
                    .testTag("filter_sheet"),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.filters_title),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f),
                    )
                    if (state.filter.isActive) {
                        TextButton(
                            onClick = viewModel::clearFilters,
                            modifier = Modifier.testTag("filter_reset"),
                        ) {
                            Text(stringResource(R.string.filters_reset))
                        }
                    }
                }
                Text(
                    text = stringResource(R.string.filters_day_section),
                    style = MaterialTheme.typography.titleSmall,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = state.filter.selectedDay == null,
                        onClick = {
                            if (state.filter.selectedDay == null) {
                                viewModel.toggleDay(today)
                            } else {
                                viewModel.clearDayFilter()
                            }
                        },
                        label = { Text(stringResource(R.string.filters_all_days)) },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        modifier = Modifier.testTag("day_filter_clear"),
                    )
                    val selectedDay = state.filter.selectedDay
                    if (selectedDay != null) {
                        Text(
                            text = DateTimeFormatter.ofPattern("dd.MM.yyyy").format(selectedDay),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.filters_urgency_section),
                    style = MaterialTheme.typography.titleSmall,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Urgency.entries.forEach { urgency ->
                        val selected = urgency in state.filter.selectedUrgencies
                        val spec = UrgencyColors.spec(urgency)
                        FilterChip(
                            selected = selected,
                            onClick = { viewModel.toggleUrgency(urgency) },
                            label = { Text(stringResource(urgencyLabelRes(urgency))) },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                selectedContainerColor = spec.container,
                                selectedLabelColor = spec.content,
                            ),
                            modifier = Modifier.testTag("filter_urgency_${urgency.name.lowercase()}"),
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.filters_topics_section),
                    style = MaterialTheme.typography.titleSmall,
                )
                if (topics.isEmpty()) {
                    Text(
                        text = stringResource(R.string.filters_no_topics),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        topics.forEach { topic ->
                            val selected = topic.id in state.filter.selectedTopicIds
                            FilterChip(
                                selected = selected,
                                onClick = { viewModel.toggleTopic(topic.id) },
                                label = { Text(topic.name) },
                                leadingIcon = {
                                    TopicAvatar(
                                        iconKey = topic.iconKey,
                                        colorKey = topic.colorKey,
                                        customIconPath = topic.customIconPath,
                                        iconStore = iconStore,
                                        size = 20.dp,
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    selectedContainerColor = TopicColors.container(topic.colorKey),
                                    selectedLabelColor = MaterialTheme.colorScheme.onSurface,
                                ),
                                modifier = Modifier.testTag("filter_topic_${topic.id}"),
                            )
                        }
                    }
                }
                Button(
                    onClick = { filterSheetOpen = false },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("filter_done"),
                    shape = MaterialTheme.shapes.medium,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                ) {
                    Text(stringResource(R.string.filters_done), style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }

    if (photoPickerReminderId != NO_REMINDER_ID) {
        val reminderId = photoPickerReminderId
        val reminder = state.active.firstOrNull { it.id == reminderId }
            ?: state.completed.firstOrNull { it.id == reminderId }
        val primaryTopic = reminder?.resolvedTopicIds?.mapNotNull { topicById[it] }?.firstOrNull()
        PhotoSelectionDialog(
            reminderId = reminderId,
            initialPhotos = emptyList(),
            photoStore = photoStore,
            showComment = true,
            reminderTitle = reminder?.text.orEmpty(),
            reminderDueAtUtc = reminder?.dueAtUtc,
            topic = primaryTopic,
            iconStore = iconStore,
            onDismiss = {
                photoPickerReminderId = NO_REMINDER_ID
                photoPickerMarkSubtasks = false
                if (photoBusyReminderId == reminderId) photoBusyReminderId = NO_REMINDER_ID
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
                if (photoBusyReminderId == reminderId) photoBusyReminderId = NO_REMINDER_ID
            },
        )
    }

    if (pendingSubtaskReminderId != NO_REMINDER_ID) {
        val reminderId = pendingSubtaskReminderId
        val reminder = state.active.firstOrNull { it.id == reminderId }
            ?: state.completed.firstOrNull { it.id == reminderId }
        if (reminder == null) {
            LaunchedEffect(reminderId) { pendingSubtaskReminderId = NO_REMINDER_ID }
        } else {
            val subtasks = remember(reminder.description, reminder.descriptionVoicePath) {
                decodeReminderDescription(reminder).filterIsInstance<DescriptionBlock.ChecklistItem>()
            }
            SubtasksCompletionDialog(
                done = subtasks.count { it.checked },
                total = subtasks.size,
                onMarkAllAndComplete = {
                    pendingSubtaskReminderId = NO_REMINDER_ID
                    startCompletion(reminder, true)
                },
                onCompleteAsIs = {
                    pendingSubtaskReminderId = NO_REMINDER_ID
                    startCompletion(reminder, false)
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

@Composable
private fun CompletedToggleButton(
    count: Int,
    active: Boolean,
    onClick: () -> Unit,
) {
    val container = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface
    val content = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
    val badgeContainer = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primaryContainer
    val badgeContent = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
    val shape = RoundedCornerShape(percent = 50)
    Row(
        modifier = Modifier
            .testTag("show_completed_button")
            .clip(shape)
            .background(container)
            .then(
                if (active) {
                    Modifier
                } else {
                    Modifier.border(1.dp, MaterialTheme.colorScheme.outline, shape)
                },
            )
            .clickable(onClick = onClick)
            .padding(start = 8.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_check_circle),
            contentDescription = null,
            tint = content,
            modifier = Modifier.size(22.dp),
        )
        Text(
            text = stringResource(R.string.completed_section),
            style = MaterialTheme.typography.labelLarge,
            color = content,
        )
        Box(
            modifier = Modifier
                .size(26.dp)
                .clip(CircleShape)
                .background(badgeContainer)
                .testTag("show_completed_count"),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.labelMedium,
                color = badgeContent,
            )
        }
    }
}

@Composable
private fun DateStripRow(
    today: LocalDate,
    counts: Map<LocalDate, Int>,
    selectedDay: LocalDate?,
    onDayClick: (LocalDate) -> Unit,
) {
    val days = remember(today) {
        val weekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        dateStripDays(weekStart, DATE_STRIP_DEFAULT_DAYS)
    }
    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("date_strip"),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        items(days, key = { it.toEpochDay() }) { day ->
            DateStripDay(
                day = day,
                isToday = day == today,
                isSelected = day == selectedDay,
                activeCount = counts[day] ?: 0,
                onClick = { onDayClick(day) },
            )
        }
    }
}

@Composable
private fun DateStripDay(
    day: LocalDate,
    isToday: Boolean,
    isSelected: Boolean,
    activeCount: Int,
    onClick: () -> Unit,
) {
    // Сегодня выделяется тёмным кружком-акцентом, а выбранный другой день — подчёркиванием:
    // так соседние даты с чёрной линией не путаются с текущим днём.
    val isSelectedOtherDay = isSelected && !isToday
    val emphasized = isToday || isSelectedOtherDay
    val dayTag = DateTimeFormatter.BASIC_ISO_DATE.format(day)
    Column(
        modifier = Modifier
            .width(42.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(top = 4.dp, bottom = 6.dp)
            .testTag("date_strip_day_$dayTag"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(dayLabelRes(day.dayOfWeek)).uppercase(Locale.forLanguageTag("ru")),
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (emphasized) FontWeight.Bold else FontWeight.Medium,
            ),
            color = if (emphasized) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(3.dp))
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(
                    when {
                        isToday -> MaterialTheme.colorScheme.primary
                        isSelectedOtherDay -> MaterialTheme.colorScheme.primaryContainer
                        else -> Color.Transparent
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = day.dayOfMonth.toString(),
                style = MaterialTheme.typography.titleLarge.copy(fontSize = 21.sp),
                fontWeight = if (emphasized) FontWeight.Bold else FontWeight.Normal,
                color = if (isToday) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
            )
        }
        Box(
            modifier = Modifier
                .padding(top = 1.dp)
                .width(20.dp)
                .height(2.5.dp)
                .clip(RoundedCornerShape(percent = 50))
                .background(
                    if (isSelectedOtherDay) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                ),
        )
        if (activeCount > 0) {
            Box(
                modifier = Modifier
                    .padding(top = 4.dp)
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(
                        if (emphasized) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                        },
                    )
                    .testTag("date_strip_count_$dayTag"),
            )
        } else {
            Spacer(modifier = Modifier.height(9.dp))
        }
    }
}

@Composable
internal fun PermissionBanner(
    @DrawableRes iconRes: Int,
    title: String,
    description: String,
    actionLabel: String,
    onAction: () -> Unit,
    descriptionTag: String,
    actionTag: String,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 2.dp),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(16.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag(descriptionTag),
                )
            }
            Button(
                onClick = onAction,
                modifier = Modifier
                    .height(30.dp)
                    .testTag(actionTag),
                shape = RoundedCornerShape(percent = 50),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
            ) {
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ReminderListItem(
    reminder: Reminder,
    topics: List<Topic>,
    iconStore: TopicIconStorage,
    busy: Boolean,
    onCompleteClick: () -> Unit,
    onClick: () -> Unit,
) {
    val zone = remember { ZoneId.systemDefault() }
    val overdue = !reminder.isCompleted && reminder.dueAtUtc < System.currentTimeMillis()
    val timeText = remember(reminder.dueAtUtc, zone) { formatListTime(reminder.dueAtUtc, zone = zone) }
    val stripeColor = if (topics.isNotEmpty()) {
        TopicColors.accent(topics.first().colorKey).copy(alpha = 0.45f)
    } else {
        UrgencyColors.spec(reminder.urgency).accent.copy(alpha = 0.45f)
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 5.dp)
            .testTag("reminder_item_${reminder.id}")
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
        ) {
            Box(
                modifier = Modifier
                    .width(5.dp)
                    .fillMaxHeight()
                    .background(stripeColor),
            )
            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 8.dp, end = 14.dp, top = 12.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CompleteCircleButton(
                    reminderId = reminder.id,
                    completed = reminder.isCompleted,
                    busy = busy,
                    onClick = onCompleteClick,
                )
                Spacer(modifier = Modifier.width(4.dp))
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = reminder.text,
                        style = MaterialTheme.typography.titleMedium,
                        textDecoration = if (reminder.isCompleted) TextDecoration.LineThrough else null,
                        color = if (reminder.isCompleted) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_clock),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = timeText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (overdue) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                            )
                        }
                        val urgencyColors = UrgencyColors.spec(reminder.urgency)
                        StatusPill(
                            label = stringResource(urgencyLabelRes(reminder.urgency)),
                            emphasized = false,
                            containerColor = urgencyColors.container,
                            contentColor = urgencyColors.content,
                        )
                        topics.forEach { topic ->
                            TopicChip(topic = topic, iconStore = iconStore)
                        }
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                PriorityBars(
                    urgency = reminder.urgency,
                    modifier = Modifier.align(Alignment.Top),
                )
            }
        }
    }
}

@Composable
private fun CompleteCircleButton(
    reminderId: Long,
    completed: Boolean,
    busy: Boolean,
    onClick: () -> Unit,
) {
    if (busy) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .testTag("complete_progress_$reminderId"),
            contentAlignment = Alignment.Center,
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(24.dp),
                strokeWidth = 2.dp,
            )
        }
    } else {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .clickable(onClick = onClick)
                .testTag("complete_checkbox_$reminderId"),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .then(
                        if (completed) {
                            Modifier.background(MaterialTheme.colorScheme.primary)
                        } else {
                            Modifier.border(
                                width = 2.dp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                                shape = CircleShape,
                            )
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (completed) {
                    Icon(
                        painter = painterResource(R.drawable.ic_check),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun PriorityBars(
    urgency: Urgency,
    modifier: Modifier = Modifier,
) {
    val color = when (urgency) {
        Urgency.NORMAL -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
        else -> UrgencyColors.spec(urgency).accent
    }
    Row(
        modifier = modifier.height(18.dp),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(2.5.dp),
    ) {
        listOf(7.dp, 12.dp, 17.dp).forEach { barHeight ->
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(barHeight)
                    .clip(RoundedCornerShape(percent = 50))
                    .background(color),
            )
        }
    }
}

@Composable
private fun RecordingWaves(modifier: Modifier = Modifier, color: Color) {
    val transition = rememberInfiniteTransition(label = "recording_waves")
    Row(
        modifier = modifier.width(24.dp).height(24.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        listOf(0, 110, 220, 330, 440).forEachIndexed { index, delayMillis ->
            val fraction by transition.animateFloat(
                initialValue = 0.3f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(
                        durationMillis = 480,
                        delayMillis = delayMillis,
                        easing = LinearEasing,
                    ),
                    repeatMode = RepeatMode.Reverse,
                ),
                label = "wave_bar_$index",
            )
            Box(
                modifier = Modifier
                    .width(2.5.dp)
                    .height(18.dp * fraction)
                    .clip(RoundedCornerShape(percent = 50))
                    .background(color),
            )
        }
    }
}

@Composable
private fun StatusPill(
    label: String,
    emphasized: Boolean,
    containerColor: Color? = null,
    contentColor: Color? = null,
) {
    val container = containerColor ?: if (emphasized) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
    val content = contentColor ?: if (emphasized) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
    Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = content,
        modifier = Modifier
            .clip(RoundedCornerShape(percent = 50))
            .background(container)
            .padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

private data class SubtaskProgress(val done: Int, val total: Int)

private sealed interface TimelineRow {
    val key: String

    data class DayHeader(val date: LocalDate) : TimelineRow {
        override val key: String get() = "timeline-day-$date"
    }

    data class Hour(
        val date: LocalDate,
        val hour: Int,
        val tasks: List<Reminder>,
        val showDivider: Boolean,
    ) : TimelineRow {
        override val key: String get() = "timeline-hour-$date-$hour"
    }
}

/** Строит плоский список строк таймлайна, чтобы LazyColumn виртуализировал дни и часы. */
private fun buildTimelineRows(
    reminders: List<Reminder>,
    zone: ZoneId,
    today: LocalDate,
): List<TimelineRow> {
    if (reminders.isEmpty()) return emptyList()
    val grouped = reminders
        .groupBy { Instant.ofEpochMilli(it.dueAtUtc).atZone(zone).toLocalDate() }
        .toSortedMap()
    val showDayHeaders = grouped.size > 1 || grouped.keys.first() != today
    val rows = ArrayList<TimelineRow>()
    for ((date, dayReminders) in grouped) {
        if (showDayHeaders) rows += TimelineRow.DayHeader(date)
        val withHours = dayReminders
            .sortedWith(compareBy({ it.dueAtUtc }, { it.id }))
            .map { reminder ->
                reminder to Instant.ofEpochMilli(reminder.dueAtUtc).atZone(zone).hour
            }
        val startHour = withHours.minOf { it.second }
        val endHour = minOf(23, maxOf(withHours.maxOf { it.second }, startHour + 1))
        for (hour in startHour..endHour) {
            val tasks = withHours.filter { it.second == hour }.map { it.first }
            rows += TimelineRow.Hour(
                date = date,
                hour = hour,
                tasks = tasks,
                showDivider = tasks.isEmpty() || hour < endHour,
            )
        }
    }
    return rows
}

@Composable
private fun TimelineDayHeaderRow(date: LocalDate, today: LocalDate) {
    Text(
        text = timelineDayLabel(date, today),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 4.dp),
    )
}

@Composable
private fun TimelineHourRow(
    row: TimelineRow.Hour,
    topicById: Map<Long, Topic>,
    iconStore: TopicIconStorage,
    busyId: Long,
    subtaskProgressById: Map<Long, SubtaskProgress>,
    onCompleteClick: (Reminder) -> Unit,
    onReminderClick: (Reminder) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(bottom = 4.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("timeline_hour_${row.date}-${row.hour}"),
            verticalAlignment = Alignment.Top,
        ) {
            Text(
                text = String.format(Locale.ROOT, "%02d:00", row.hour),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .width(56.dp)
                    .padding(top = 6.dp),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (row.tasks.isEmpty()) {
                    Spacer(modifier = Modifier.height(22.dp))
                } else {
                    row.tasks.forEach { reminder ->
                        TimelineTaskCard(
                            reminder = reminder,
                            topics = reminder.resolvedTopicIds.mapNotNull { topicById[it] },
                            iconStore = iconStore,
                            busy = reminder.id == busyId,
                            subtaskProgress = subtaskProgressById[reminder.id],
                            onCompleteClick = { onCompleteClick(reminder) },
                            onClick = { onReminderClick(reminder) },
                        )
                    }
                }
            }
        }
        if (row.showDivider) {
            DashedTimelineDivider(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 56.dp, top = 2.dp, bottom = 2.dp),
            )
        }
    }
}

@Composable
private fun timelineDayLabel(date: LocalDate, today: LocalDate): String = when (date) {
    today -> stringResource(R.string.completed_today)
    today.plusDays(1) -> stringResource(R.string.day_tomorrow)
    today.minusDays(1) -> stringResource(R.string.completed_yesterday)
    else -> formatShortDate(date)
}

@Composable
private fun DashedTimelineDivider(modifier: Modifier = Modifier) {
    val color = MaterialTheme.colorScheme.outlineVariant
    Canvas(modifier = modifier.height(1.dp)) {
        val dash = 5.dp.toPx()
        drawLine(
            color = color,
            start = Offset(0f, size.height / 2f),
            end = Offset(size.width, size.height / 2f),
            strokeWidth = 1.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash, dash), 0f),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TimelineTaskCard(
    reminder: Reminder,
    topics: List<Topic>,
    iconStore: TopicIconStorage,
    busy: Boolean,
    subtaskProgress: SubtaskProgress?,
    onCompleteClick: () -> Unit,
    onClick: () -> Unit,
) {
    val completed = reminder.isCompleted
    val primaryTopic = topics.firstOrNull()
    val urgencySpec = UrgencyColors.spec(reminder.urgency)
    val iconContainer = when {
        primaryTopic != null -> TopicColors.container(primaryTopic.colorKey)
        reminder.urgency != Urgency.NORMAL -> urgencySpec.container
        else -> MaterialTheme.colorScheme.primaryContainer
    }
    val accent = primaryTopic?.let { TopicColors.accent(it.colorKey) } ?: urgencySpec.accent
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("reminder_item_${reminder.id}")
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
        ) {
            Box(
                modifier = Modifier
                    .width(5.dp)
                    .fillMaxHeight()
                    .background(accent.copy(alpha = if (completed) 0.2f else 0.45f)),
            )
            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 10.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(iconContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    if (primaryTopic != null) {
                        TopicAvatar(
                            iconKey = primaryTopic.iconKey,
                            colorKey = primaryTopic.colorKey,
                            customIconPath = primaryTopic.customIconPath,
                            iconStore = iconStore,
                            size = 34.dp,
                            showBackground = false,
                        )
                    } else {
                        Icon(
                            painter = painterResource(R.drawable.ic_tasks),
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = reminder.text,
                        style = MaterialTheme.typography.titleMedium,
                        textDecoration = if (completed) TextDecoration.LineThrough else null,
                        color = if (completed) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                    )
                    if (topics.isNotEmpty() || subtaskProgress != null) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            topics.forEach { topic ->
                                TimelineTopicChip(topic = topic)
                            }
                            if (subtaskProgress != null) {
                                TimelineTextChip(
                                    text = stringResource(
                                        R.string.subtasks_short_progress,
                                        subtaskProgress.done,
                                        subtaskProgress.total,
                                    ),
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    leadingIconRes = R.drawable.ic_check_circle,
                                )
                            }
                        }
                    }
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    PriorityBars(urgency = reminder.urgency)
                    CompleteCircleButton(
                        reminderId = reminder.id,
                        completed = completed,
                        busy = busy,
                        onClick = onCompleteClick,
                    )
                }
            }
        }
    }
}

@Composable
private fun TimelineTopicChip(topic: Topic) {
    Text(
        text = topic.name,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier
            .clip(RoundedCornerShape(percent = 50))
            .background(MaterialTheme.colorScheme.primaryContainer)
            .padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

@Composable
private fun TimelineTextChip(
    text: String,
    contentColor: Color,
    @DrawableRes leadingIconRes: Int? = null,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(percent = 50))
            .background(MaterialTheme.colorScheme.primaryContainer)
            .padding(
                start = if (leadingIconRes == null) 10.dp else 6.dp,
                end = 10.dp,
                top = 4.dp,
                bottom = 4.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (leadingIconRes != null) {
            Icon(
                painter = painterResource(leadingIconRes),
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(14.dp),
            )
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = contentColor,
        )
    }
}
