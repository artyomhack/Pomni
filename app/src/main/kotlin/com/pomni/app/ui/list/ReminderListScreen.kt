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
import androidx.compose.animation.core.Animatable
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
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pomni.app.R
import com.pomni.app.data.DescriptionBlock
import com.pomni.app.data.TimeFormat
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
import com.pomni.app.ui.formatClockTime
import com.pomni.app.ui.formatHourLabel
import com.pomni.app.ui.formatListTime
import com.pomni.app.ui.formatShortDate
import com.pomni.app.ui.recurrenceLabelRes
import com.pomni.app.ui.theme.UrgencyColors
import com.pomni.app.ui.urgencyLabelRes
import com.pomni.app.ui.hasRecordAudioPermission
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.util.Locale

private const val NO_REMINDER_ID = 0L
private const val UNDO_CANCEL_SNACKBAR_MS = 6_000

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
    timeFormat: TimeFormat = TimeFormat.HOURS_24,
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
    var segmentName by rememberSaveable { mutableStateOf(TaskSegment.ALL.name) }
    val segment = remember(segmentName) { TaskSegment.valueOf(segmentName) }
    val nowMillis by produceState(initialValue = System.currentTimeMillis()) {
        while (true) {
            delay(30_000)
            value = System.currentTimeMillis()
        }
    }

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
    var undoCancel by remember { mutableStateOf<Pair<Long, Int>?>(null) }
    var undoToken by remember { mutableIntStateOf(0) }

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
            reminder.isCompleted -> {
                viewModel.setCompleted(reminder.id, false)
                undoToken += 1
                undoCancel = reminder.id to undoToken
            }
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

    val listState = rememberLazyListState()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = bottomBar,
    ) { padding ->
        val selectedDay = state.filter.selectedDay ?: today
        val dayFilter = remember(state.filter, selectedDay) {
            state.filter.copy(selectedDay = selectedDay)
        }
        val filteredActive = remember(state.active, dayFilter, topicById, zone) {
            filterReminders(state.active, dayFilter, zone)
        }
        val filteredCompleted = remember(state.completed, dayFilter, topicById, zone) {
            filterReminders(state.completed, dayFilter, zone)
        }
        val activeCount = filteredActive.size
        val completedCount = filteredCompleted.size
        val shownReminders = remember(filteredActive, filteredCompleted, segment) {
            when (segment) {
                TaskSegment.ACTIVE -> filteredActive
                TaskSegment.COMPLETED -> filteredCompleted
                TaskSegment.ALL -> filteredActive + filteredCompleted
            }
        }
        val timelineItems = remember(shownReminders, selectedDay, today, nowMillis, zone) {
            buildTaskTimeline(
                reminders = shownReminders,
                selectedDay = selectedDay,
                today = today,
                nowMillis = nowMillis,
                zone = zone,
            )
        }
        val subtaskProgressById = remember(shownReminders) {
            shownReminders.mapNotNull { reminder ->
                val items = decodeReminderDescription(reminder)
                    .filterIsInstance<DescriptionBlock.ChecklistItem>()
                if (items.isEmpty()) {
                    null
                } else {
                    reminder.id to SubtaskProgress(items.count { it.checked }, items.size)
                }
            }.toMap()
        }
        val dayInfo = remember(state.active, state.completed, zone) {
            dayTaskInfo(state.active, state.completed, zone)
        }
        val savedResultIds = remember(state.versionsByReminder) {
            state.versionsByReminder.filterValues { it.isNotEmpty() }.keys
        }
        val filterBadgeCount = state.filter.selectedTopicIds.size +
            state.filter.selectedUrgencies.size
        val filtersActive = filterBadgeCount > 0
        val anyTasksForDay = activeCount + completedCount > 0
        val dayAllDone = activeCount == 0 && completedCount > 0

        val activeLabel = pluralStringResource(R.plurals.tasks_active_count, activeCount, activeCount)
        val completedLabel = stringResource(R.string.tasks_completed_count, completedCount)
        val statusText = when (segment) {
            TaskSegment.ACTIVE -> activeLabel
            TaskSegment.COMPLETED -> completedLabel
            TaskSegment.ALL -> listOfNotNull(
                activeLabel.takeIf { activeCount > 0 },
                completedLabel.takeIf { completedCount > 0 },
            ).joinToString(" · ").ifEmpty { stringResource(R.string.tasks_none_status) }
        }
        val dayTitle = if (selectedDay == today) {
            stringResource(R.string.day_title_today, formatDayMonth(selectedDay))
        } else {
            formatDayWithWeekday(selectedDay)
        }

        // При запуске и выборе дня остаёмся на первом экране: хедер, полоса дней
        // и начало списка всегда видны; не прыгаем к метке «Сейчас»/последней записи.
        LaunchedEffect(selectedDay) {
            listState.scrollToItem(0)
        }

        Box(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("reminder_list"),
                contentPadding = PaddingValues(bottom = 184.dp),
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
                        Box {
                            IconButton(
                                onClick = { filterSheetOpen = true },
                                modifier = Modifier.testTag("filter_button"),
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_filter),
                                    contentDescription = stringResource(R.string.filters_title),
                                )
                            }
                            if (filterBadgeCount > 0) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(top = 4.dp, end = 4.dp)
                                        .size(18.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary)
                                        .testTag("filter_badge"),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = filterBadgeCount.toString(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                    )
                                }
                            }
                        }
                        IconButton(
                            onClick = onPersonalizationClick,
                            modifier = Modifier.testTag("personalization_button"),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_settings),
                                contentDescription = stringResource(R.string.personalization_open),
                            )
                        }
                    }
                }

                item(key = "date_strip_section") {
                    TaskDateStrip(
                        today = today,
                        selectedDay = selectedDay,
                        dayInfo = dayInfo,
                        onDayClick = { day -> viewModel.toggleDay(day) },
                    )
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

                item(key = "day_header") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                            .padding(top = 8.dp, bottom = 6.dp),
                    ) {
                        Text(
                            text = dayTitle,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.testTag("day_title"),
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("day_status"),
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        TaskSegmentControl(
                            selected = segment,
                            activeCount = activeCount,
                            completedCount = completedCount,
                            onSelect = { segmentName = it.name },
                        )
                        if (dayAllDone) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Row(
                                modifier = Modifier.testTag("all_done"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_check_circle),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = stringResource(R.string.tasks_all_done),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }

                if (!anyTasksForDay) {
                    if (filtersActive) {
                        item(key = "empty_filter_state") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 48.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = stringResource(R.string.empty_filter_state),
                                    modifier = Modifier.testTag("empty_filter_state"),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    } else {
                        item(key = "empty_state") {
                            EmptyDayState(onAddClick = onAddClick)
                        }
                    }
                } else {
                    if (timelineItems.isEmpty()) {
                        item(key = "empty_segment_state") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 40.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = stringResource(R.string.tasks_none_for_day),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.testTag("empty_segment_state"),
                                )
                            }
                        }
                    } else {
                        timelineItems.forEach { itemData ->
                            when (itemData) {
                                is TaskTimelineItem.Group -> item(
                                    key = itemData.key,
                                    contentType = "timeline_group",
                                ) {
                                    TaskTimelineGroupRow(
                                        group = itemData,
                                        topicById = topicById,
                                        iconStore = iconStore,
                                        busyId = photoBusyReminderId,
                                        timeFormat = timeFormat,
                                        subtaskProgressById = subtaskProgressById,
                                        savedResultIds = savedResultIds,
                                        onCompleteClick = onCompleteClick,
                                        onReminderClick = { reminder -> onReminderClick(reminder.id) },
                                    )
                                }
                                is TaskTimelineItem.Gap -> item(
                                    key = itemData.key,
                                    contentType = "timeline_gap",
                                ) {
                                    TaskTimelineGapRow(gap = itemData)
                                }
                                is TaskTimelineItem.Now -> item(
                                    key = itemData.key,
                                    contentType = "timeline_now",
                                ) {
                                    TaskTimelineNowRow(nowMillis = itemData.nowMillis, zone = zone, timeFormat = timeFormat)
                                }
                            }
                        }
                    }
                }
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(32.dp)
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                MaterialTheme.colorScheme.background.copy(alpha = 0f),
                                MaterialTheme.colorScheme.background,
                            ),
                        ),
                    ),
            )
            // FAB-кнопки внутри того же Box, что и плашка отмены: плашка рисуется после них
            // и поэтому оказывается поверх микрофона и «+», а не под ними.
            Row(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 16.dp, bottom = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                FloatingActionButton(
                    onClick = onMicClick,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("mic_button"),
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
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
                FloatingActionButton(
                    onClick = onAddClick,
                    modifier = Modifier
                        .size(56.dp)
                        .testTag("fab_add"),
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ) {
                    Text(
                        text = stringResource(R.string.add_symbol),
                        style = MaterialTheme.typography.headlineMedium,
                    )
                }
            }
            val pendingUndo = undoCancel
            if (pendingUndo != null) {
                UndoCancelSnackbar(
                    token = pendingUndo.second,
                    onUndo = {
                        viewModel.restoreLatestVersion(pendingUndo.first)
                        undoCancel = null
                    },
                    onTimeout = {
                        if (undoCancel == pendingUndo) undoCancel = null
                    },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 16.dp, vertical = 16.dp),
                )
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
                    if (state.filter.selectedTopicIds.isNotEmpty() || state.filter.selectedUrgencies.isNotEmpty()) {
                        TextButton(
                            onClick = viewModel::clearFilters,
                            modifier = Modifier.testTag("filter_reset"),
                        ) {
                            Text(stringResource(R.string.filters_reset))
                        }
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
                        FilterChip(
                            selected = selected,
                            onClick = { viewModel.toggleUrgency(urgency) },
                            label = { Text(stringResource(urgencyLabelRes(urgency))) },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                selectedContainerColor = UrgencyColors.container(urgency),
                                selectedLabelColor = UrgencyColors.content(urgency),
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
            timeFormat = timeFormat,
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
private fun EmptyDayState(onAddClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 40.dp)
            .testTag("empty_state"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_calendar),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(44.dp),
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.tasks_none_for_day),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(16.dp))
        Button(
            onClick = onAddClick,
            modifier = Modifier.testTag("empty_day_add"),
            shape = RoundedCornerShape(percent = 50),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
        ) {
            Text(stringResource(R.string.tasks_add_button), style = MaterialTheme.typography.labelLarge)
        }
    }
}

private const val WEEK_PAGE_CENTER = 52
private const val WEEK_PAGE_COUNT = 105
private const val DATE_CELL_HEIGHT_DP = 72
private val DATE_CELL_GAP = 6.dp
// Большие системные шрифты не должны выталкивать число за границы ячейки дня.
private const val DATE_CELL_MAX_FONT_SCALE = 1.3f

@Composable
private fun formatDayMonth(date: LocalDate): String =
    date.format(DateTimeFormatter.ofPattern("d MMMM", Locale.forLanguageTag("ru")))

@Composable
private fun formatDayWithWeekday(date: LocalDate): String =
    date.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.forLanguageTag("ru")))
        .replaceFirstChar { it.titlecase(Locale.forLanguageTag("ru")) }

@Composable
internal fun TaskDateStrip(
    today: LocalDate,
    selectedDay: LocalDate,
    dayInfo: Map<LocalDate, DayTaskInfo>,
    onDayClick: (LocalDate) -> Unit,
) {
    val todayWeekStart = remember(today) {
        today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    }
    val initialPage = remember(today, selectedDay) {
        val selectedWeek = selectedDay.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val offset = ChronoUnit.WEEKS.between(todayWeekStart, selectedWeek).toInt()
        (WEEK_PAGE_CENTER + offset).coerceIn(0, WEEK_PAGE_COUNT - 1)
    }
    val pagerState = rememberPagerState(initialPage = initialPage) { WEEK_PAGE_COUNT }
    val scope = rememberCoroutineScope()
    val visibleWeekStart = todayWeekStart.plusWeeks((pagerState.currentPage - WEEK_PAGE_CENTER).toLong())
    val monthDate = if (selectedDay in visibleWeekStart..visibleWeekStart.plusDays(6)) {
        selectedDay
    } else {
        visibleWeekStart
    }
    val monthLabel = monthDate
        .format(DateTimeFormatter.ofPattern("LLLL yyyy", Locale.forLanguageTag("ru")))
        .replaceFirstChar { it.titlecase(Locale.forLanguageTag("ru")) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("date_strip"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(top = 4.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = monthLabel,
                style = MaterialTheme.typography.labelMedium.copy(fontSize = 13.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .weight(1f)
                    .testTag("date_month_label"),
            )
            if (pagerState.currentPage != WEEK_PAGE_CENTER) {
                Text(
                    text = stringResource(R.string.calendar_today),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .clip(RoundedCornerShape(percent = 50))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .clickable {
                            onDayClick(today)
                            scope.launch { pagerState.animateScrollToPage(WEEK_PAGE_CENTER) }
                        }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                        .testTag("date_today_chip"),
                )
            }
        }
        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .fillMaxWidth()
                .height(DATE_CELL_HEIGHT_DP.dp)
                .testTag("date_strip_pager"),
        ) { page ->
            val weekStart = todayWeekStart.plusWeeks((page - WEEK_PAGE_CENTER).toLong())
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp),
                // Зазор фиксирован и не зависит от выбранного дня: заливка выбранной ячейки
                // и контур сегодняшнего дня не соприкасаются с соседями.
                horizontalArrangement = Arrangement.spacedBy(DATE_CELL_GAP),
            ) {
                for (offset in 0..6) {
                    val day = weekStart.plusDays(offset.toLong())
                    DateCell(
                        day = day,
                        today = today,
                        selectedDay = selectedDay,
                        info = dayInfo[day],
                        modifier = Modifier.weight(1f),
                        onClick = { onDayClick(day) },
                    )
                }
            }
        }
    }
}

@Composable
private fun DateCell(
    day: LocalDate,
    today: LocalDate,
    selectedDay: LocalDate,
    info: DayTaskInfo?,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val isSelected = day == selectedDay
    val isToday = day == today
    val shape = RoundedCornerShape(16.dp)
    val dayTag = DateTimeFormatter.BASIC_ISO_DATE.format(day)
    val contentColor = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
    val weekdayColor = if (isSelected) {
        MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val fontScale = LocalDensity.current.fontScale
    val effectiveScale = fontScale.coerceAtMost(DATE_CELL_MAX_FONT_SCALE)
    fun cappedSp(base: Float) = (base * effectiveScale / fontScale).sp
    Column(
        modifier = modifier
            .height(DATE_CELL_HEIGHT_DP.dp)
            .clip(shape)
            .then(
                when {
                    // Сегодня выбран — только заливка, без контура (он не нужен и не наезжает на соседей).
                    isSelected -> Modifier.background(MaterialTheme.colorScheme.primary)
                    // Контур сегодняшнего дня рисуется внутри границ ячейки.
                    isToday -> Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary, shape)
                    else -> Modifier
                },
            )
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp)
            .testTag("date_strip_day_$dayTag"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = stringResource(dayLabelRes(day.dayOfWeek)).lowercase(Locale.forLanguageTag("ru")),
            style = MaterialTheme.typography.bodySmall.copy(
                fontSize = cappedSp(12f),
                lineHeight = cappedSp(14f),
            ),
            color = weekdayColor,
            maxLines = 1,
            softWrap = false,
        )
        Spacer(modifier = Modifier.height(1.dp))
        Text(
            text = day.dayOfMonth.toString(),
            style = MaterialTheme.typography.titleLarge.copy(
                fontSize = cappedSp(22f),
                lineHeight = cappedSp(26f),
                fontWeight = FontWeight.Medium,
            ),
            color = contentColor,
            maxLines = 1,
            softWrap = false,
        )
        Spacer(modifier = Modifier.height(4.dp))
        val dotCount = minOf(3, info?.totalCount ?: 0)
        if (dotCount > 0) {
            val dotColor = when {
                isSelected -> MaterialTheme.colorScheme.onPrimary
                info?.allCompleted == true -> MaterialTheme.colorScheme.outline
                else -> MaterialTheme.colorScheme.primary
            }
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                repeat(dotCount) {
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(dotColor),
                    )
                }
            }
        } else {
            Spacer(modifier = Modifier.height(5.dp))
        }
    }
}

@Composable
private fun TaskSegmentControl(
    selected: TaskSegment,
    activeCount: Int,
    completedCount: Int,
    onSelect: (TaskSegment) -> Unit,
) {
    val options = listOf(
        Triple(TaskSegment.ACTIVE, stringResource(R.string.tasks_segment_active), activeCount),
        Triple(TaskSegment.COMPLETED, stringResource(R.string.tasks_segment_completed), completedCount),
        Triple(TaskSegment.ALL, stringResource(R.string.tasks_segment_all), activeCount + completedCount),
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(RoundedCornerShape(percent = 50))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .horizontalScroll(rememberScrollState())
            .padding(4.dp)
            .testTag("task_segment"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        options.forEach { (value, label, count) ->
            val isSelected = value == selected
            val text = if (isSelected) "$label · $count" else label
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(percent = 50))
                    .background(if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent)
                    .clickable { onSelect(value) }
                    .padding(horizontal = 14.dp)
                    .testTag("segment_${value.name.lowercase()}"),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = text,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontSize = 13.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    ),
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                )
            }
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
    timeFormat: TimeFormat = TimeFormat.HOURS_24,
) {
    val zone = remember { ZoneId.systemDefault() }
    val overdue = !reminder.isCompleted && reminder.dueAtUtc < System.currentTimeMillis()
    val timeText = remember(reminder.dueAtUtc, zone, timeFormat) {
        formatListTime(reminder.dueAtUtc, zone = zone, timeFormat = timeFormat)
    }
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
                        StatusPill(
                            label = stringResource(urgencyLabelRes(reminder.urgency)),
                            emphasized = false,
                            containerColor = UrgencyColors.container(reminder.urgency),
                            contentColor = UrgencyColors.content(reminder.urgency),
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
                .size(48.dp)
                .testTag("complete_progress_$reminderId"),
            contentAlignment = Alignment.Center,
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(24.dp),
                strokeWidth = 2.dp,
            )
        }
    } else {
        val actionLabel = stringResource(
            if (completed) R.string.status_completed else R.string.tasks_complete_action,
        )
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .clickable(onClick = onClick)
                .semantics { contentDescription = actionLabel }
                .testTag("complete_checkbox_$reminderId"),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .then(
                        if (completed) {
                            Modifier.background(MaterialTheme.colorScheme.primary)
                        } else {
                            Modifier.border(
                                width = 2.dp,
                                color = MaterialTheme.colorScheme.outline,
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
                        modifier = Modifier.size(20.dp),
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
    val filledCount = when (urgency) {
        Urgency.NORMAL -> 1
        Urgency.IMPORTANT -> 2
        Urgency.URGENT -> 3
    }
    val filledColor = MaterialTheme.colorScheme.onSurfaceVariant
    val emptyColor = MaterialTheme.colorScheme.outlineVariant
    Row(
        modifier = modifier.height(18.dp),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(2.5.dp),
    ) {
        listOf(7.dp, 12.dp, 17.dp).forEachIndexed { index, barHeight ->
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(barHeight)
                    .clip(RoundedCornerShape(percent = 50))
                    .background(if (index < filledCount) filledColor else emptyColor),
            )
        }
    }
}

@Composable
internal fun RecordingWaves(modifier: Modifier = Modifier, color: Color) {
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

@Composable
private fun TaskTimelineGroupRow(
    group: TaskTimelineItem.Group,
    topicById: Map<Long, Topic>,
    iconStore: TopicIconStorage,
    busyId: Long,
    timeFormat: TimeFormat,
    subtaskProgressById: Map<Long, SubtaskProgress>,
    savedResultIds: Set<Long> = emptySet(),
    onCompleteClick: (Reminder) -> Unit,
    onReminderClick: (Reminder) -> Unit,
) {
    val timeLabel = remember(group.hour, group.minute, timeFormat) {
        formatClockTime(group.hour, group.minute, timeFormat)
    }
    val lineColor = MaterialTheme.colorScheme.outlineVariant
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .drawBehind {
                val x = 64.dp.toPx()
                drawLine(
                    color = lineColor,
                    start = Offset(x, 0f),
                    end = Offset(x, size.height),
                    strokeWidth = 1.5.dp.toPx(),
                )
            }
            .padding(bottom = 20.dp)
            .testTag("timeline_group_${group.hour}-${group.minute}"),
    ) {
        group.tasks.forEachIndexed { index, reminder ->
            val topics = reminder.resolvedTopicIds.mapNotNull { topicById[it] }
            val nodeColor = timelineAccentColor(reminder, topics.firstOrNull())
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
            ) {
                Text(
                    text = if (index == 0) timeLabel else "",
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 14.sp,
                        lineHeight = 18.sp,
                        fontFeatureSettings = "tnum",
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .width(56.dp)
                        .padding(top = 4.dp)
                        .testTag(
                            if (index == 0) {
                                "timeline_time_${group.hour}_${group.minute}"
                            } else {
                                "timeline_time_${group.hour}_${group.minute}_$index"
                            },
                        ),
                )
                Box(
                    modifier = Modifier
                        .width(16.dp)
                        .padding(top = 8.dp),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(nodeColor),
                    )
                }
                TimelineTaskCard(
                    reminder = reminder,
                    topics = topics,
                    iconStore = iconStore,
                    busy = reminder.id == busyId,
                    subtaskProgress = subtaskProgressById[reminder.id],
                    hasSavedResult = reminder.id in savedResultIds,
                    timeText = timeLabel,
                    onCompleteClick = { onCompleteClick(reminder) },
                    onClick = { onReminderClick(reminder) },
                    modifier = Modifier.weight(1f),
                )
            }
            if (index < group.tasks.lastIndex) {
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun timelineAccentColor(reminder: Reminder, primaryTopic: Topic?): Color = when {
    reminder.isCompleted -> MaterialTheme.colorScheme.outline
    primaryTopic != null -> TopicColors.accent(primaryTopic.colorKey)
    else -> UrgencyColors.accent(reminder.urgency)
}

@Composable
private fun TaskTimelineGapRow(gap: TaskTimelineItem.Gap) {
    val lineColor = MaterialTheme.colorScheme.outlineVariant
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .height(36.dp)
            .drawBehind {
                val x = 64.dp.toPx()
                val step = 5.dp.toPx()
                val radius = 1.1.dp.toPx()
                var y = 0f
                while (y <= size.height) {
                    drawCircle(
                        color = lineColor,
                        radius = radius,
                        center = Offset(x, y),
                    )
                    y += step
                }
            }
            .testTag("timeline_gap"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.tasks_timeline_gap_hours, gap.hours),
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.End,
            modifier = Modifier
                .width(56.dp)
                .padding(end = 8.dp),
        )
        Spacer(modifier = Modifier.width(16.dp))
    }
}

@Composable
private fun TaskTimelineNowRow(
    nowMillis: Long,
    zone: ZoneId,
    timeFormat: TimeFormat,
) {
    val primary = MaterialTheme.colorScheme.primary
    val label = stringResource(
        R.string.tasks_timeline_now,
        formatClockTime(nowMillis, zone, timeFormat),
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .drawBehind {
                val x = 64.dp.toPx()
                drawLine(
                    color = primary,
                    start = Offset(x, 0f),
                    end = Offset(x, size.height),
                    strokeWidth = 2.dp.toPx(),
                )
            }
            .padding(bottom = 20.dp)
            .testTag("timeline_now"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(modifier = Modifier.width(56.dp))
        Box(
            modifier = Modifier.width(16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(primary),
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(fontSize = 13.sp),
            color = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .clip(RoundedCornerShape(percent = 50))
                .background(primary)
                .padding(horizontal = 12.dp, vertical = 6.dp)
                .testTag("timeline_now_chip"),
        )
    }
}

@Composable
private fun TimelineTaskCard(
    reminder: Reminder,
    topics: List<Topic>,
    iconStore: TopicIconStorage,
    busy: Boolean,
    subtaskProgress: SubtaskProgress?,
    timeText: String,
    hasSavedResult: Boolean = false,
    onCompleteClick: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val completed = reminder.isCompleted
    val primaryTopic = topics.firstOrNull()
    val accent = timelineAccentColor(reminder, primaryTopic)
    val tileContainer = when {
        completed -> MaterialTheme.colorScheme.surfaceVariant
        primaryTopic != null -> TopicColors.container(primaryTopic.colorKey)
        else -> UrgencyColors.container(reminder.urgency)
    }
    val descriptionBlocks = remember(reminder.description, reminder.descriptionVoicePath) {
        decodeReminderDescription(reminder)
    }
    val firstDescriptionLine = remember(descriptionBlocks) {
        descriptionBlocks.firstNotNullOfOrNull { block ->
            when (block) {
                is DescriptionBlock.Paragraph -> block.text.takeIf { it.isNotBlank() }
                is DescriptionBlock.ChecklistItem -> block.text.takeIf { it.isNotBlank() }
                is DescriptionBlock.VoiceNote -> null
            }
        }?.lineSequence()?.firstOrNull()?.trim()?.takeIf { it.isNotBlank() }
    }
    val voiceNoteLabel = stringResource(R.string.description_voice_note)
    val descriptionPreview = firstDescriptionLine
        ?: if (descriptionBlocks.any { it is DescriptionBlock.VoiceNote }) voiceNoteLabel else null
    val subtitle = buildList {
        add(timeText)
        if (reminder.recurrence != com.pomni.app.data.db.Recurrence.NONE) {
            add(stringResource(recurrenceLabelRes(reminder.recurrence)))
        }
        if (!descriptionPreview.isNullOrBlank()) add(descriptionPreview)
    }.joinToString(" · ")
    val urgencyLabel = stringResource(urgencyLabelRes(reminder.urgency))

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("reminder_item_${reminder.id}")
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .fillMaxHeight()
                    .background(accent),
            )
            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 10.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(tileContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    if (!completed && primaryTopic != null) {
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
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        text = reminder.text,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                        textDecoration = if (completed) TextDecoration.LineThrough else null,
                        color = if (completed) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("timeline_subtitle_${reminder.id}"),
                    )
                    FlowRow(
                        modifier = Modifier.padding(top = 3.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        topics.forEach { topic ->
                            TimelineTopicChip(topic = topic, muted = completed)
                        }
                        if (!completed && hasSavedResult) {
                            TimelineSavedResultChip()
                        }
                        if (subtaskProgress != null) {
                            TimelineMetaChip(
                                text = stringResource(
                                    R.string.subtasks_short_progress,
                                    subtaskProgress.done,
                                    subtaskProgress.total,
                                ),
                                leadingIconRes = R.drawable.ic_check_circle,
                                muted = completed,
                            )
                        }
                        if (!completed && reminder.urgency != Urgency.NORMAL) {
                            TimelineUrgencyChip(reminder.urgency)
                        }
                        if (reminder.alarmEnabled) {
                            Icon(
                                painter = painterResource(R.drawable.ic_bell),
                                contentDescription = stringResource(R.string.alarm_label),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        if (reminder.requirePhotoConfirmation) {
                            Icon(
                                painter = painterResource(R.drawable.ic_camera),
                                contentDescription = stringResource(R.string.calendar_detail_need_photo),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (!completed) {
                        val priorityDescription = stringResource(
                            R.string.tasks_priority_content_description,
                            urgencyLabel,
                        )
                        PriorityBars(
                            urgency = reminder.urgency,
                            modifier = Modifier.semantics {
                                contentDescription = priorityDescription
                            },
                        )
                    }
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
private fun TimelineSavedResultChip() {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(percent = 50))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(percent = 50))
            .padding(horizontal = 10.dp, vertical = 4.dp)
            .testTag("saved_result_chip"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_camera),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(14.dp),
        )
        Text(
            text = stringResource(R.string.saved_result_chip),
            style = MaterialTheme.typography.labelMedium.copy(fontSize = 13.sp),
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun UndoCancelSnackbar(
    token: Int,
    onUndo: () -> Unit,
    onTimeout: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val progress = remember(token) { Animatable(1f) }
    LaunchedEffect(token) {
        progress.snapTo(1f)
        progress.animateTo(
            targetValue = 0f,
            animationSpec = tween(durationMillis = UNDO_CANCEL_SNACKBAR_MS, easing = LinearEasing),
        )
        onTimeout()
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.primary)
            .testTag("undo_cancel_snackbar"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.version_cancel_snackbar),
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.weight(1f),
            )
            Box(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(percent = 50))
                    .clickable(onClick = onUndo)
                    .padding(horizontal = 12.dp)
                    .testTag("undo_cancel_action"),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.version_undo_action),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onPrimary,
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(3.dp)
                .background(MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.18f)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(progress.value)
                    .background(MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f)),
            )
        }
    }
}

@Composable
private fun TimelineUrgencyChip(urgency: Urgency) {
    Text(
        text = stringResource(urgencyLabelRes(urgency)),
        style = MaterialTheme.typography.labelMedium,
        color = UrgencyColors.content(urgency),
        modifier = Modifier
            .clip(RoundedCornerShape(percent = 50))
            .background(UrgencyColors.container(urgency))
            .padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

@Composable
private fun TimelineTopicChip(topic: Topic, muted: Boolean) {
    val container = if (muted) {
        MaterialTheme.colorScheme.surfaceVariant
    } else {
        TopicColors.container(topic.colorKey)
    }
    val content = if (muted) {
        MaterialTheme.colorScheme.onSurfaceVariant
    } else {
        TopicColors.accent(topic.colorKey)
    }
    Text(
        text = topic.name,
        style = MaterialTheme.typography.labelMedium,
        color = content,
        modifier = Modifier
            .clip(RoundedCornerShape(percent = 50))
            .background(container)
            .padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

@Composable
private fun TimelineMetaChip(
    text: String,
    @DrawableRes leadingIconRes: Int? = null,
    muted: Boolean = false,
) {
    val content = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(percent = 50))
            .background(MaterialTheme.colorScheme.surfaceVariant)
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
                tint = content,
                modifier = Modifier.size(14.dp),
            )
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = if (muted) content.copy(alpha = 0.8f) else content,
        )
    }
}
