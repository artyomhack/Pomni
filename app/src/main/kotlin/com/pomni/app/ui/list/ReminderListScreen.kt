package com.pomni.app.ui.list
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.activity.compose.BackHandler
import com.pomni.app.ui.edit.dueAtMillis
import com.pomni.app.ui.edit.PomniTimePickerSheet
import com.pomni.app.ui.edit.PomniDatePickerDialog
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.animation.togetherWith
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.expandVertically
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.AnimatedContent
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
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.CustomAccessibilityAction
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
import com.pomni.app.data.db.resolvedCompletionPhotoPaths
import com.pomni.app.data.db.resolvedTopicIds
import com.pomni.app.data.db.Urgency
import com.pomni.app.ui.UrgencyLevelBars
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
import com.pomni.app.ui.theme.PomniSpacing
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
import java.time.YearMonth
import java.util.Locale

private const val NO_REMINDER_ID = 0L

private data class RescheduleUndo(val reminderId: Long, val oldDueAtUtc: Long, val token: Int)
private const val UNDO_CANCEL_SNACKBAR_MS = 6_000

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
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
    permissionsHiddenUntil: Long = 0L,
    onHidePermissionsForDay: () -> Unit = {},
    showAddLongPressHint: Boolean = false,
    showCardLongPressHint: Boolean = false,
    onDismissAddLongPressHint: () -> Unit = {},
    onDismissCardLongPressHint: () -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    onRequestExactAlarmPermission: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onOpenMicrophoneSettings: () -> Unit,
    onMicrophonePermissionResult: (Boolean) -> Unit = {},
    onAddClick: (LocalDate) -> Unit,
    onReminderClick: (Long) -> Unit,
    onEditClick: (Long) -> Unit = {},
    onPersonalizationClick: () -> Unit = {},
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val voiceState by voiceViewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val topicById = remember(topics) { topics.associateBy { it.id } }
    val zone = remember { ZoneId.systemDefault() }
    val today = remember(zone) { LocalDate.now(zone) }
    var filterSheetOpen by rememberSaveable { mutableStateOf(false) }
    var permissionCardExpanded by rememberSaveable { mutableStateOf(false) }
    var missedExpanded by rememberSaveable { mutableStateOf(false) }
    var calendarExpanded by rememberSaveable { mutableStateOf(false) }
    var dateStripBottomPx by remember { mutableFloatStateOf(0f) }
    var rootTopPx by remember { mutableFloatStateOf(0f) }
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
        onDismissAddLongPressHint()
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
    var undoDelete by remember { mutableStateOf<Pair<Long, Int>?>(null) }
    var undoToken by remember { mutableIntStateOf(0) }
    var quickMenuReminderId by rememberSaveable { mutableLongStateOf(NO_REMINDER_ID) }
    var rescheduleReminderId by rememberSaveable { mutableLongStateOf(NO_REMINDER_ID) }
    var customRescheduleReminderId by rememberSaveable { mutableLongStateOf(NO_REMINDER_ID) }
    var customRescheduleDateEpoch by rememberSaveable { mutableLongStateOf(Long.MIN_VALUE) }
    var missedActionReminderId by rememberSaveable { mutableLongStateOf(NO_REMINDER_ID) }
    var undoReschedule by remember { mutableStateOf<RescheduleUndo?>(null) }
    val deleteReminderSoft: (Reminder) -> Unit = { reminder ->
        viewModel.softDeleteReminder(reminder.id)
        undoToken += 1
        undoDelete = reminder.id to undoToken
    }
    val rescheduleWithUndo: (Reminder, Long) -> Unit = { reminder, newDue ->
        val oldDue = reminder.dueAtUtc
        viewModel.reschedule(reminder.id, newDue)
        undoToken += 1
        undoReschedule = RescheduleUndo(reminder.id, oldDue, undoToken)
    }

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

    LaunchedEffect(showAddLongPressHint) {
        if (showAddLongPressHint) {
            delay(8_000)
            onDismissAddLongPressHint()
        }
    }
    LaunchedEffect(showCardLongPressHint) {
        if (showCardLongPressHint) {
            delay(8_000)
            onDismissCardLongPressHint()
        }
    }
    val listState = rememberLazyListState()
    // Потягивание главного экрана вниз в самом верху плавно раскрывает календарь.
    val pullThresholdPx = with(LocalDensity.current) { 140.dp.toPx() }
    var pullAccumulator by remember { mutableFloatStateOf(0f) }
    val calendarPullConnection = remember(listState, pullThresholdPx) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                // Любое движение списка вверх или не-палец сбрасывает накопленное натяжение:
                // календарь открывается только осознанным потягиванием вниз в самом верху.
                if (available.y < 0f || source != NestedScrollSource.UserInput) {
                    pullAccumulator = 0f
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                val atVeryTop = listState.firstVisibleItemIndex == 0 &&
                    listState.firstVisibleItemScrollOffset == 0 &&
                    !listState.canScrollBackward
                if (!calendarExpanded && available.y > 0f && atVeryTop &&
                    source == NestedScrollSource.UserInput
                ) {
                    pullAccumulator += available.y
                    if (pullAccumulator >= pullThresholdPx) {
                        pullAccumulator = 0f
                        calendarExpanded = true
                    }
                    return Offset(0f, available.y)
                }
                if (available.y <= 0f || !atVeryTop) pullAccumulator = 0f
                return Offset.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                pullAccumulator = 0f
                return Velocity.Zero
            }
        }
    }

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
            state.filter.selectedUrgencies.size +
            (if (state.filter.onlyWithAlarm) 1 else 0) +
            (if (state.filter.onlyWithPhotoConfirmation) 1 else 0)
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

                val permissionItems = buildList {
                    if (!canScheduleExact) {
                        add(
                            PermissionCardItem(
                                iconRes = R.drawable.ic_alarm,
                                title = stringResource(R.string.exact_alarm_title),
                                description = stringResource(R.string.exact_alarm_warning),
                                actionLabel = stringResource(R.string.exact_alarm_grant),
                                actionTag = "exact_alarm_grant_button",
                                onAction = onRequestExactAlarmPermission,
                            ),
                        )
                    }
                    if (!notificationsEnabled) {
                        add(
                            PermissionCardItem(
                                iconRes = R.drawable.ic_notification,
                                title = stringResource(R.string.notifications_disabled_title),
                                description = stringResource(R.string.notifications_disabled_hint),
                                actionLabel = stringResource(R.string.notifications_settings),
                                actionTag = "notifications_settings_button",
                                onAction = onOpenNotificationSettings,
                            ),
                        )
                    }
                    if (!microphoneGranted) {
                        add(
                            PermissionCardItem(
                                iconRes = R.drawable.ic_mic,
                                title = stringResource(R.string.microphone_permission_title),
                                description = stringResource(R.string.microphone_permission_hint),
                                actionLabel = stringResource(R.string.microphone_settings),
                                actionTag = "microphone_settings_button",
                                onAction = onOpenMicrophoneSettings,
                            ),
                        )
                    }
                }
                val permissionsHidden = nowMillis < permissionsHiddenUntil

        val missedReminders = remember(state.active, nowMillis) {
            state.active.filter { it.dueAtUtc < nowMillis }.sortedBy { it.dueAtUtc }
        }
        // При запуске и выборе дня остаёмся на первом экране: хедер, полоса дней
        // и начало списка всегда видны; не прыгаем к метке «Сейчас»/последней записи.
        LaunchedEffect(selectedDay) {
            listState.scrollToItem(0)
        }
        // Прокрутка списка вверх (контент уходит вверх) сворачивает раскрытый календарь.
        LaunchedEffect(
            listState.firstVisibleItemIndex,
            listState.firstVisibleItemScrollOffset,
            calendarExpanded,
        ) {
            if (calendarExpanded &&
                (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0)
            ) {
                calendarExpanded = false
            }
        }

        Box(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .onGloballyPositioned { rootTopPx = it.positionInRoot().y },
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .nestedScroll(calendarPullConnection)
                    .testTag("reminder_list"),
                contentPadding = PaddingValues(bottom = 184.dp),
            ) {
                item(key = "header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 20.dp, top = PomniSpacing.sm, end = PomniSpacing.xs, bottom = PomniSpacing.xs),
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
                        expanded = calendarExpanded,
                        modifier = Modifier.onGloballyPositioned { coords ->
                            dateStripBottomPx = coords.positionInRoot().y + coords.size.height
                        },
                        onToggleExpanded = { calendarExpanded = !calendarExpanded },
                        onDayClick = { day ->
                            viewModel.selectDay(day)
                            calendarExpanded = false
                        },
                    )
                }

                if (permissionItems.isNotEmpty() && !permissionsHidden) {
                    item(key = "permission_card") {
                        CompactPermissionCard(
                            items = permissionItems,
                            expanded = permissionCardExpanded,
                            onToggle = { permissionCardExpanded = !permissionCardExpanded },
                            onHideForDay = {
                                permissionCardExpanded = false
                                onHidePermissionsForDay()
                            },
                            modifier = Modifier.padding(horizontal = PomniSpacing.lg, vertical = PomniSpacing.xs),
                        )
                    }
                }

                if (missedReminders.isNotEmpty()) {
                    item(key = "missed_block") {
                        MissedBlock(
                            reminders = missedReminders,
                            expanded = missedExpanded,
                            zone = zone,
                            timeFormat = timeFormat,
                            today = today,
                            nowMillis = nowMillis,
                            onToggle = { missedExpanded = !missedExpanded },
                            onOpenActions = { reminder -> missedActionReminderId = reminder.id },
                            onOpen = { reminder -> onReminderClick(reminder.id) },
                            modifier = Modifier.padding(horizontal = PomniSpacing.lg, vertical = PomniSpacing.lg),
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
                        Spacer(modifier = Modifier.height(PomniSpacing.md))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(PomniSpacing.sm),
                        ) {
                            TaskSegmentControl(
                                selected = segment,
                                activeCount = activeCount,
                                completedCount = completedCount,
                                onSelect = { segmentName = it.name },
                                modifier = Modifier.weight(1f),
                            )
                            FilterCircleButton(
                                badgeCount = filterBadgeCount,
                                onClick = { filterSheetOpen = true },
                            )
                        }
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
                            EmptyDayState()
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
                                        onRestoreSaved = { reminder -> viewModel.restoreLatestVersion(reminder.id) },
                                        onLongClick = { reminder ->
                                            onDismissCardLongPressHint()
                                            quickMenuReminderId = reminder.id
                                        },
                                        onReminderClick = { reminder -> onReminderClick(reminder.id) },
                                        onRescheduleClick = { reminder -> rescheduleReminderId = reminder.id },
                                        onEditClick = { reminder -> onEditClick(reminder.id) },
                                        onDeleteClick = { reminder -> deleteReminderSoft(reminder) },
                                        onReturnActive = { reminder -> viewModel.setCompleted(reminder.id, false) },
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
            // Одна кнопка создания: обычный тап — новое напоминание, долгое нажатие — голос.
            // Кнопка в том же Box, что и плашка отмены: плашка рисуется после и оказывается поверх.
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = PomniSpacing.lg, bottom = PomniSpacing.lg)
                    .size(56.dp)
                    .shadow(6.dp, CircleShape)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
                    .combinedClickable(
                        onClick = { onAddClick(selectedDay) },
                        onLongClick = onMicClick,
                        onLongClickLabel = stringResource(R.string.mic_content_description),
                    )
                    .testTag("fab_add"),
                contentAlignment = Alignment.Center,
            ) {
                if (voiceState.isRecognizing) {
                    RecordingWaves(
                        modifier = Modifier.testTag("mic_progress"),
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                } else {
                    Text(
                        text = stringResource(R.string.add_symbol),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                }
            }
            if (calendarExpanded) {
                val density = LocalDensity.current
                val topDp = with(density) {
                    (dateStripBottomPx - rootTopPx).coerceAtLeast(0f).toDp()
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = topDp)
                        .pointerInput(calendarExpanded) {
                            detectTapGestures {
                                if (calendarExpanded) calendarExpanded = false
                            }
                        }
                        .testTag("calendar_outside_dismiss"),
                )
            }
            if (showAddLongPressHint || showCardLongPressHint) {
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = PomniSpacing.lg, bottom = 84.dp),
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(PomniSpacing.xs),
                ) {
                    if (showCardLongPressHint) {
                        Text(
                            text = stringResource(R.string.hint_card_long_press),
                            style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
                            color = MaterialTheme.colorScheme.inverseOnSurface,
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.inverseSurface)
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                                .testTag("card_long_press_hint"),
                        )
                    }
                    if (showAddLongPressHint) {
                        Text(
                            text = stringResource(R.string.hint_add_long_press),
                            style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
                            color = MaterialTheme.colorScheme.inverseOnSurface,
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.inverseSurface)
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                                .testTag("add_long_press_hint"),
                        )
                    }
                }
            }
            val pendingRescheduleUndo = undoReschedule
            if (pendingRescheduleUndo != null) {
                UndoCancelSnackbar(
                    token = pendingRescheduleUndo.token,
                    message = stringResource(R.string.rescheduled_snackbar),
                    actionLabel = stringResource(R.string.deleted_undo),
                    testTag = "undo_reschedule_snackbar",
                    onUndo = {
                        viewModel.reschedule(pendingRescheduleUndo.reminderId, pendingRescheduleUndo.oldDueAtUtc)
                        undoReschedule = null
                    },
                    onTimeout = {
                        if (undoReschedule == pendingRescheduleUndo) undoReschedule = null
                    },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 16.dp, vertical = 16.dp),
                )
            }
            val pendingUndo = undoCancel
            if (pendingUndo != null) {
                UndoCancelSnackbar(
                    token = pendingUndo.second,
                    message = stringResource(R.string.version_cancel_snackbar),
                    actionLabel = stringResource(R.string.version_undo_action),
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
            val pendingDeleteUndo = undoDelete
            if (pendingDeleteUndo != null) {
                UndoCancelSnackbar(
                    token = pendingDeleteUndo.second,
                    message = stringResource(R.string.deleted_snackbar),
                    actionLabel = stringResource(R.string.deleted_undo),
                    testTag = "undo_delete_snackbar",
                    onUndo = {
                        viewModel.restoreDeletedReminder(pendingDeleteUndo.first)
                        undoDelete = null
                    },
                    onTimeout = {
                        if (undoDelete == pendingDeleteUndo) undoDelete = null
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
                    text = stringResource(R.string.filters_overrides_section),
                    style = MaterialTheme.typography.titleSmall,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    FilterChip(
                        selected = state.filter.onlyWithAlarm,
                        onClick = viewModel::toggleAlarmFilter,
                        label = { Text(stringResource(R.string.filters_alarm_option)) },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        modifier = Modifier.testTag("filter_alarm"),
                    )
                    FilterChip(
                        selected = state.filter.onlyWithPhotoConfirmation,
                        onClick = viewModel::togglePhotoConfirmationFilter,
                        label = { Text(stringResource(R.string.filters_photo_option)) },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        modifier = Modifier.testTag("filter_photo"),
                    )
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
            allowSkipPhoto = reminder?.urgency == Urgency.URGENT && reminder.requirePhotoConfirmation,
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

    val customRescheduleReminder = customRescheduleReminderId
        .takeIf { it != NO_REMINDER_ID }
        ?.let { id -> state.active.firstOrNull { it.id == id } }
    if (customRescheduleReminderId != NO_REMINDER_ID && customRescheduleReminder != null) {
        if (customRescheduleDateEpoch == Long.MIN_VALUE) {
            val existingDate = Instant.ofEpochMilli(customRescheduleReminder.dueAtUtc)
                .atZone(zone)
                .toLocalDate()
            PomniDatePickerDialog(
                initialDate = if (existingDate.isBefore(today)) today else existingDate,
                today = today,
                allowPastDates = false,
                onSelect = { date -> customRescheduleDateEpoch = date.toEpochDay() },
                onDismiss = { customRescheduleReminderId = NO_REMINDER_ID },
            )
        } else {
            val date = LocalDate.ofEpochDay(customRescheduleDateEpoch)
            val existingTime = Instant.ofEpochMilli(customRescheduleReminder.dueAtUtc)
                .atZone(zone)
                .toLocalTime()
            PomniTimePickerSheet(
                date = date,
                initialHour = existingTime.hour,
                initialMinute = existingTime.minute,
                timeFormat = timeFormat,
                onConfirm = { hour, minute ->
                    rescheduleWithUndo(
                        customRescheduleReminder,
                        dueAtMillis(date, java.time.LocalTime.of(hour, minute), zone),
                    )
                    customRescheduleReminderId = NO_REMINDER_ID
                    customRescheduleDateEpoch = Long.MIN_VALUE
                },
                onDismiss = {
                    customRescheduleReminderId = NO_REMINDER_ID
                    customRescheduleDateEpoch = Long.MIN_VALUE
                },
            )
        }
    }

    BackHandler(enabled = calendarExpanded) {
        calendarExpanded = false
    }

    val missedActionReminder = missedActionReminderId
        .takeIf { it != NO_REMINDER_ID }
        ?.let { id -> state.active.firstOrNull { it.id == id } }
    if (missedActionReminderId != NO_REMINDER_ID && missedActionReminder != null) {
        ModalBottomSheet(
            onDismissRequest = { missedActionReminderId = NO_REMINDER_ID },
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = PomniSpacing.lg)
                    .padding(bottom = PomniSpacing.xl)
                    .testTag("missed_actions_sheet"),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = PomniSpacing.sm),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .width(40.dp)
                            .height(4.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
                    )
                }
                Text(
                    text = missedActionReminder.text,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = PomniSpacing.sm, vertical = PomniSpacing.xs),
                )
                QuickMenuRow(
                    iconRes = R.drawable.ic_repeat,
                    label = stringResource(R.string.quick_menu_reschedule),
                    tag = "missed_action_reschedule",
                    onClick = {
                        missedActionReminderId = NO_REMINDER_ID
                        rescheduleReminderId = missedActionReminder.id
                    },
                )
                QuickMenuRow(
                    iconRes = R.drawable.ic_check,
                    label = stringResource(R.string.quick_menu_complete),
                    tag = "missed_action_complete",
                    onClick = {
                        missedActionReminderId = NO_REMINDER_ID
                        onCompleteClick(missedActionReminder)
                    },
                )
                QuickMenuRow(
                    iconRes = R.drawable.ic_fullscreen,
                    label = stringResource(R.string.view_open_action),
                    tag = "missed_action_details",
                    onClick = {
                        missedActionReminderId = NO_REMINDER_ID
                        onReminderClick(missedActionReminder.id)
                    },
                )
            }
        }
    }

    val quickReminder = quickMenuReminderId
        .takeIf { it != NO_REMINDER_ID }
        ?.let { id ->
            state.active.firstOrNull { it.id == id }
                ?: state.completed.firstOrNull { it.id == id }
        }
    if (quickMenuReminderId != NO_REMINDER_ID && quickReminder != null) {
        ModalBottomSheet(
            onDismissRequest = { quickMenuReminderId = NO_REMINDER_ID },
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = PomniSpacing.lg)
                    .padding(bottom = PomniSpacing.xl)
                    .testTag("quick_menu"),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = PomniSpacing.sm),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .width(40.dp)
                            .height(4.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
                    )
                }
                val quickTopics = quickReminder.resolvedTopicIds.mapNotNull { topicById[it] }
                val quickPrimaryTopic = quickTopics.firstOrNull()
                val quickTileContainer = if (quickPrimaryTopic != null) {
                    TopicColors.container(quickPrimaryTopic.colorKey)
                } else {
                    UrgencyColors.container(quickReminder.urgency)
                }
                val quickAccent = if (quickPrimaryTopic != null) {
                    TopicColors.accent(quickPrimaryTopic.colorKey)
                } else {
                    UrgencyColors.accent(quickReminder.urgency)
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = PomniSpacing.xs, vertical = PomniSpacing.xs)
                        .testTag("quick_menu_header"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(PomniSpacing.md),
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(quickTileContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (quickPrimaryTopic != null) {
                            TopicAvatar(
                                iconKey = quickPrimaryTopic.iconKey,
                                colorKey = quickPrimaryTopic.colorKey,
                                customIconPath = quickPrimaryTopic.customIconPath,
                                iconStore = iconStore,
                                size = 34.dp,
                                showBackground = false,
                            )
                        } else {
                            Icon(
                                painter = painterResource(R.drawable.ic_tasks),
                                contentDescription = null,
                                tint = quickAccent,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = quickReminder.text,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(PomniSpacing.sm),
                        ) {
                            PriorityBars(urgency = quickReminder.urgency)
                            quickTopics.forEach { topic ->
                                TimelineTopicChip(topic = topic, muted = false)
                            }
                        }
                    }
                }
                if (quickReminder.isCompleted) {
                    QuickMenuRow(
                        iconRes = R.drawable.ic_repeat,
                        label = stringResource(R.string.quick_menu_return_active),
                        tag = "quick_menu_return_active",
                        onClick = {
                            quickMenuReminderId = NO_REMINDER_ID
                            viewModel.setCompleted(quickReminder.id, false)
                        },
                    )
                } else {
                    QuickMenuRow(
                        iconRes = R.drawable.ic_check,
                        label = stringResource(R.string.quick_menu_complete),
                        tag = "quick_menu_complete",
                        onClick = {
                            quickMenuReminderId = NO_REMINDER_ID
                            onCompleteClick(quickReminder)
                        },
                    )
                    QuickMenuRow(
                        iconRes = R.drawable.ic_repeat,
                        label = stringResource(R.string.quick_menu_reschedule),
                        tag = "quick_menu_reschedule",
                        onClick = {
                            quickMenuReminderId = NO_REMINDER_ID
                            rescheduleReminderId = quickReminder.id
                        },
                    )
                    QuickMenuRow(
                        iconRes = R.drawable.ic_edit,
                        label = stringResource(R.string.quick_menu_edit),
                        tag = "quick_menu_edit",
                        onClick = {
                            quickMenuReminderId = NO_REMINDER_ID
                            onEditClick(quickReminder.id)
                        },
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = PomniSpacing.xs),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )
                    QuickMenuRow(
                        iconRes = R.drawable.ic_delete,
                        label = stringResource(R.string.quick_menu_delete),
                        tag = "quick_menu_delete",
                        danger = true,
                        onClick = {
                            quickMenuReminderId = NO_REMINDER_ID
                            deleteReminderSoft(quickReminder)
                        },
                    )
                }
            }
        }
    }

    val rescheduleReminder = rescheduleReminderId
        .takeIf { it != NO_REMINDER_ID }
        ?.let { id -> state.active.firstOrNull { it.id == id } }
    if (rescheduleReminderId != NO_REMINDER_ID && rescheduleReminder != null) {
        ModalBottomSheet(
            onDismissRequest = { rescheduleReminderId = NO_REMINDER_ID },
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = PomniSpacing.lg)
                    .padding(bottom = PomniSpacing.xl)
                    .testTag("reschedule_sheet"),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = PomniSpacing.sm),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .width(40.dp)
                            .height(4.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
                    )
                }
                Text(
                    text = stringResource(R.string.reschedule_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = PomniSpacing.sm, vertical = PomniSpacing.xs),
                )
                Text(
                    text = rescheduleReminder.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = PomniSpacing.sm).padding(bottom = PomniSpacing.xs),
                )
                RescheduleRow(
                    label = stringResource(R.string.reschedule_in_hour),
                    tag = "reschedule_in_hour",
                    onClick = {
                        rescheduleReminderId = NO_REMINDER_ID
                        rescheduleWithUndo(rescheduleReminder, nowMillis + 60L * 60L * 1000L)
                    },
                )
                RescheduleRow(
                    label = stringResource(R.string.reschedule_evening),
                    tag = "reschedule_evening",
                    onClick = {
                        rescheduleReminderId = NO_REMINDER_ID
                        rescheduleWithUndo(rescheduleReminder, scheduleEvening(today, nowMillis, zone))
                    },
                )
                RescheduleRow(
                    label = stringResource(R.string.reschedule_tomorrow),
                    tag = "reschedule_tomorrow",
                    onClick = {
                        rescheduleReminderId = NO_REMINDER_ID
                        rescheduleWithUndo(rescheduleReminder, scheduleTomorrow(today, zone))
                    },
                )
                RescheduleRow(
                    label = stringResource(R.string.reschedule_pick_datetime),
                    tag = "reschedule_pick_datetime",
                    onClick = {
                        rescheduleReminderId = NO_REMINDER_ID
                        customRescheduleReminderId = rescheduleReminder.id
                        customRescheduleDateEpoch = Long.MIN_VALUE
                    },
                )
            }
        }
    }
}

@Composable
private fun MissedBlock(
    reminders: List<Reminder>,
    expanded: Boolean,
    zone: ZoneId,
    timeFormat: TimeFormat,
    today: LocalDate,
    nowMillis: Long,
    onToggle: () -> Unit,
    onOpenActions: (Reminder) -> Unit,
    onOpen: (Reminder) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val toggleDescription = stringResource(R.string.missed_toggle)
    val actionsDescription = stringResource(R.string.missed_actions_content_description)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .shadow(1.dp, RoundedCornerShape(22.dp))
            .clip(RoundedCornerShape(22.dp))
            .background(MaterialTheme.colorScheme.surface)
            .testTag("missed_block"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .clickable(onClick = onToggle)
                .semantics { contentDescription = toggleDescription }
                .padding(horizontal = PomniSpacing.lg, vertical = PomniSpacing.sm)
                .testTag("missed_block_toggle"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(PomniSpacing.md),
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(UrgencyColors.container(Urgency.URGENT)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_clock),
                    contentDescription = null,
                    tint = UrgencyColors.content(Urgency.URGENT),
                    modifier = Modifier.size(18.dp),
                )
            }
            Text(
                text = stringResource(R.string.missed_block_title, reminders.size),
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp, lineHeight = 20.sp),
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            Icon(
                painter = painterResource(
                    if (expanded) R.drawable.ic_chevron_up else R.drawable.ic_chevron_right,
                ),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
        if (expanded) {
            reminders.forEach { reminder ->
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = PomniSpacing.lg),
                    color = MaterialTheme.colorScheme.outlineVariant,
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(
                            onClickLabel = stringResource(R.string.view_open_action),
                        ) { onOpen(reminder) }
                        .padding(horizontal = PomniSpacing.lg, vertical = PomniSpacing.md)
                        .testTag("missed_item_${reminder.id}"),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(PomniSpacing.md),
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = reminder.text,
                                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp, lineHeight = 20.sp),
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = stringResource(
                                    R.string.missed_at,
                                    missedTimeLabel(reminder.dueAtUtc, zone, timeFormat, today),
                                ),
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 19.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(
                            onClick = { onOpenActions(reminder) },
                            modifier = Modifier
                                .size(48.dp)
                                .semantics { contentDescription = actionsDescription }
                                .testTag("missed_actions_${reminder.id}"),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_chevron_right),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun missedTimeLabel(
    dueAtUtc: Long,
    zone: ZoneId,
    timeFormat: TimeFormat,
    today: LocalDate,
): String {
    val zoned = Instant.ofEpochMilli(dueAtUtc).atZone(zone)
    val date = zoned.toLocalDate()
    val time = formatClockTime(zoned.hour, zoned.minute, timeFormat)
    return when (date) {
        today -> stringResource(R.string.missed_today, time)
        today.minusDays(1) -> stringResource(R.string.missed_yesterday, time)
        else -> "${date.format(DateTimeFormatter.ofPattern("dd.MM.yyyy", Locale.ROOT))}, $time"
    }
}

@Composable
private fun QuickMenuRow(
    @DrawableRes iconRes: Int,
    label: String,
    tag: String,
    onClick: () -> Unit,
    danger: Boolean = false,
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
        horizontalArrangement = Arrangement.spacedBy(PomniSpacing.md),
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(21.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun RescheduleRow(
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
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

private fun scheduleEvening(today: LocalDate, nowMillis: Long, zone: ZoneId): Long {
    val todayEvening = today.atTime(18, 0).atZone(zone).toInstant().toEpochMilli()
    val date = if (todayEvening > nowMillis) today else today.plusDays(1)
    return date.atTime(18, 0).atZone(zone).toInstant().toEpochMilli()
}

private fun scheduleTomorrow(today: LocalDate, zone: ZoneId): Long =
    today.plusDays(1).atTime(9, 0).atZone(zone).toInstant().toEpochMilli()

@Composable
private fun EmptyDayState() {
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
    expanded: Boolean = false,
    onToggleExpanded: () -> Unit = {},
    modifier: Modifier = Modifier,
    onDayClick: (LocalDate) -> Unit,
) {
    val todayWeekStart = remember(today) {
        today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    }
    val selectedPage = remember(today, selectedDay) {
        val selectedWeek = selectedDay.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val offset = ChronoUnit.WEEKS.between(todayWeekStart, selectedWeek).toInt()
        (WEEK_PAGE_CENTER + offset).coerceIn(0, WEEK_PAGE_COUNT - 1)
    }
    val pagerState = rememberPagerState(initialPage = selectedPage) { WEEK_PAGE_COUNT }
    // Выбранный день мог прийти из раскрытого календаря другого месяца — переводим полосу
    // на его неделю, чтобы выбранная дата не оставалась за пределами видимой полосы.
    LaunchedEffect(selectedPage) {
        if (pagerState.currentPage != selectedPage) {
            pagerState.scrollToPage(selectedPage)
        }
    }
    val scope = rememberCoroutineScope()
    val visibleWeekStart = todayWeekStart.plusWeeks((pagerState.currentPage - WEEK_PAGE_CENTER).toLong())
    val monthDate = if (selectedDay in visibleWeekStart..visibleWeekStart.plusDays(6)) {
        selectedDay
    } else {
        visibleWeekStart
    }
    // В раскрытом виде месяц можно листать отдельно; при сворачивании он снова
    // синхронизируется с выбранным днём/видимой неделей.
    var expandedMonth by remember(expanded, selectedDay, today) {
        mutableStateOf(YearMonth.from(monthDate))
    }
    val monthLabel = (if (expanded) expandedMonth.atDay(1) else monthDate)
        .format(DateTimeFormatter.ofPattern("LLLL yyyy", Locale.forLanguageTag("ru")))
        .replaceFirstChar { it.titlecase(Locale.forLanguageTag("ru")) }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("date_strip")
            // Тянем вниз по полосе дат, чтобы раскрыть календарь. Слушаем Initial-проход,
            // чтобы жест не забирал вертикальный скролл списка LazyColumn.
            .pointerInput(expanded) {
                if (expanded) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var totalDy = 0f
                    var totalDx = 0f
                    var dragging = false
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        val delta = change.positionChange()
                        totalDy += delta.y
                        totalDx += delta.x
                        if (!dragging) {
                            // Начинаем вертикальное перетягивание только если жест явно вертикальный:
                            // горизонтальный свайп дней остаётся за HorizontalPager.
                            if (totalDy > viewConfiguration.touchSlop && totalDy > kotlin.math.abs(totalDx)) {
                                dragging = true
                            }
                        }
                        if (dragging) {
                            change.consume()
                            if (totalDy > 72.dp.toPx()) {
                                onToggleExpanded()
                                break
                            }
                        }
                    }
                }
            },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clickable(onClick = onToggleExpanded)
                .padding(start = 20.dp, end = 8.dp)
                .testTag("date_month_toggle"),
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
            if (expanded) {
                IconButton(
                    onClick = { expandedMonth = expandedMonth.minusMonths(1) },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("date_month_prev"),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_chevron_right),
                        contentDescription = stringResource(R.string.calendar_prev_month),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .size(20.dp)
                            .rotate(180f),
                    )
                }
                IconButton(
                    onClick = { expandedMonth = expandedMonth.plusMonths(1) },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("date_month_next"),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_chevron_right),
                        contentDescription = stringResource(R.string.calendar_next_month),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            } else {
                Icon(
                    painter = painterResource(R.drawable.ic_chevron_up),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .padding(end = 12.dp)
                        .size(16.dp)
                        .rotate(180f),
                )
            }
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
        androidx.compose.animation.AnimatedContent(
            targetState = expanded,
            transitionSpec = {
                (fadeIn(tween(180)) + expandVertically(tween(180), expandFrom = Alignment.Top)) togetherWith
                    (fadeOut(tween(180)) + shrinkVertically(tween(180), shrinkTowards = Alignment.Top)) using
                    SizeTransform(clip = false, sizeAnimationSpec = { _, _ -> tween(180) })
            },
            label = "date_calendar_expand",
        ) { animatedExpanded ->
        if (animatedExpanded) {
            val month = expandedMonth
            val gridStart = month.atDay(1).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            val gridEnd = month.atEndOfMonth().with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY))
            val weeks = generateSequence(gridStart) { it.plusWeeks(1) }
                .takeWhile { !it.isAfter(gridEnd) }
                .toList()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp)
                    .testTag("date_month_grid"),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Row(modifier = Modifier.fillMaxWidth()) {
                    for (dow in 1..7) {
                        Text(
                            text = stringResource(dayLabelRes(DayOfWeek.of(dow))).lowercase(Locale.forLanguageTag("ru")),
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .weight(1f)
                                .padding(vertical = 2.dp),
                        )
                    }
                }
                weeks.forEach { weekStart ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        for (offset in 0..6) {
                            val day = weekStart.plusDays(offset.toLong())
                            MonthDayCell(
                                day = day,
                                inMonth = YearMonth.from(day) == month,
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
        } else {
        // Немного меньший touch slop для полосы дней: свайп недель срабатывает легче.
        val baseViewConfiguration = LocalViewConfiguration.current
        val dateStripViewConfiguration = remember(baseViewConfiguration) {
            object : ViewConfiguration by baseViewConfiguration {
                override val touchSlop: Float = baseViewConfiguration.touchSlop * 0.6f
            }
        }
        androidx.compose.runtime.CompositionLocalProvider(
            LocalViewConfiguration provides dateStripViewConfiguration,
        ) {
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
        }
    }
}

@Composable
private fun MonthDayCell(
    day: LocalDate,
    inMonth: Boolean,
    today: LocalDate,
    selectedDay: LocalDate,
    info: DayTaskInfo?,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val isSelected = day == selectedDay
    val isToday = day == today
    val shape = RoundedCornerShape(12.dp)
    val contentColor = when {
        isSelected -> MaterialTheme.colorScheme.onPrimary
        !inMonth -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
        else -> MaterialTheme.colorScheme.onSurface
    }
    val dayTag = DateTimeFormatter.BASIC_ISO_DATE.format(day)
    Box(
        modifier = modifier
            .height(38.dp)
            .clip(shape)
            .then(
                when {
                    isSelected -> Modifier.background(MaterialTheme.colorScheme.primary)
                    isToday -> Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary, shape)
                    else -> Modifier
                },
            )
            .clickable(onClick = onClick)
            .testTag("date_month_day_$dayTag"),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = day.dayOfMonth.toString(),
                style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
                color = contentColor,
                maxLines = 1,
            )
            val dotCount = minOf(3, info?.totalCount ?: 0)
            if (dotCount > 0) {
                val dotColor = when {
                    isSelected -> MaterialTheme.colorScheme.onPrimary
                    info?.allCompleted == true -> MaterialTheme.colorScheme.outline
                    else -> MaterialTheme.colorScheme.primary
                }
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    repeat(dotCount) {
                        Box(
                            modifier = Modifier
                                .size(4.dp)
                                .clip(CircleShape)
                                .background(dotColor),
                        )
                    }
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
    modifier: Modifier = Modifier,
) {
    val options = listOf(
        Triple(TaskSegment.ACTIVE, stringResource(R.string.tasks_segment_active), activeCount),
        Triple(TaskSegment.COMPLETED, stringResource(R.string.tasks_segment_completed), completedCount),
        Triple(TaskSegment.ALL, stringResource(R.string.tasks_segment_all), activeCount + completedCount),
    )
    Row(
        modifier = modifier
            .height(44.dp)
            .clip(RoundedCornerShape(percent = 50))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(PomniSpacing.xs)
            .testTag("task_segment"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        options.forEach { (value, label, count) ->
            val isSelected = value == selected
            val text = if (isSelected) "$label · $count" else label
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(percent = 50))
                    .background(if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent)
                    .clickable { onSelect(value) }
                    .padding(horizontal = PomniSpacing.xs)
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
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun FilterCircleButton(
    badgeCount: Int,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier.size(48.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .shadow(1.dp, CircleShape)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surface)
                .clickable(onClick = onClick)
                .testTag("filter_button"),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_filter),
                contentDescription = stringResource(R.string.filters_title),
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(20.dp),
            )
        }
        if (badgeCount > 0) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
                    .testTag("filter_badge"),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = badgeCount.toString(),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = MaterialTheme.colorScheme.onPrimary,
                )
            }
        }
    }
}

internal data class PermissionCardItem(
    @DrawableRes val iconRes: Int,
    val title: String,
    val description: String,
    val actionLabel: String,
    val actionTag: String,
    val onAction: () -> Unit,
)

@Composable
private fun CompactPermissionCard(
    items: List<PermissionCardItem>,
    expanded: Boolean,
    onToggle: () -> Unit,
    onHideForDay: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .shadow(1.dp, RoundedCornerShape(22.dp))
            .clip(RoundedCornerShape(22.dp))
            .background(MaterialTheme.colorScheme.surface)
            .testTag("permission_card"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .clickable(onClick = onToggle)
                .padding(horizontal = PomniSpacing.lg, vertical = PomniSpacing.sm)
                .testTag("permission_card_toggle"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(UrgencyColors.container(Urgency.IMPORTANT)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_notification),
                    contentDescription = null,
                    tint = UrgencyColors.content(Urgency.IMPORTANT),
                    modifier = Modifier.size(18.dp),
                )
            }
            Text(
                text = stringResource(R.string.permissions_need_setup, items.size),
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp, lineHeight = 20.sp),
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = PomniSpacing.md),
            )
            Icon(
                painter = painterResource(if (expanded) R.drawable.ic_chevron_up else R.drawable.ic_chevron_right),
                contentDescription = stringResource(R.string.permissions_need_setup, items.size),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
        if (expanded) {
            items.forEach { item ->
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = PomniSpacing.lg),
                    color = MaterialTheme.colorScheme.outlineVariant,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .padding(horizontal = PomniSpacing.lg, vertical = PomniSpacing.md),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(PomniSpacing.md),
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp, lineHeight = 20.sp),
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = item.description,
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 19.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    TextButton(
                        onClick = item.onAction,
                        modifier = Modifier.testTag(item.actionTag),
                    ) {
                        Text(item.actionLabel, style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp))
                    }
                }
            }
            HorizontalDivider(
                modifier = Modifier.padding(horizontal = PomniSpacing.lg),
                color = MaterialTheme.colorScheme.outlineVariant,
            )
            TextButton(
                onClick = onHideForDay,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("permission_hide_for_day"),
            ) {
                Text(
                    text = stringResource(R.string.permissions_hide_for_day),
                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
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
    UrgencyLevelBars(urgency = urgency, modifier = modifier)
}

@Composable
private fun TimelineWarningChip(
    text: String,
    @DrawableRes leadingIconRes: Int,
) {
    val container = UrgencyColors.container(Urgency.IMPORTANT)
    val content = UrgencyColors.content(Urgency.IMPORTANT)
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(percent = 50))
            .background(container)
            .padding(start = 6.dp, end = 10.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            painter = painterResource(leadingIconRes),
            contentDescription = null,
            tint = content,
            modifier = Modifier.size(14.dp),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = content,
        )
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
    onRestoreSaved: (Reminder) -> Unit = {},
    onLongClick: (Reminder) -> Unit = {},
    onReminderClick: (Reminder) -> Unit,
    onRescheduleClick: (Reminder) -> Unit = {},
    onEditClick: (Reminder) -> Unit = {},
    onDeleteClick: (Reminder) -> Unit = {},
    onReturnActive: (Reminder) -> Unit = {},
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
                    onRestoreSaved = { onRestoreSaved(reminder) },
                    onLongClick = { onLongClick(reminder) },
                    onClick = { onReminderClick(reminder) },
                    onRescheduleClick = { onRescheduleClick(reminder) },
                    onEditClick = { onEditClick(reminder) },
                    onDeleteClick = { onDeleteClick(reminder) },
                    onReturnActive = { onReturnActive(reminder) },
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
    onRestoreSaved: () -> Unit = {},
    onLongClick: () -> Unit = {},
    onRescheduleClick: () -> Unit = {},
    onEditClick: () -> Unit = {},
    onDeleteClick: () -> Unit = {},
    onReturnActive: () -> Unit = {},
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
    val completeLabel = stringResource(R.string.quick_menu_complete)
    val rescheduleLabel = stringResource(R.string.quick_menu_reschedule)
    val editLabel = stringResource(R.string.quick_menu_edit)
    val deleteLabel = stringResource(R.string.quick_menu_delete)
    val returnActiveLabel = stringResource(R.string.quick_menu_return_active)

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("reminder_item_${reminder.id}")
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
                onClickLabel = stringResource(R.string.view_open_action),
                onLongClickLabel = stringResource(R.string.quick_actions_label),
            )
            .semantics {
                customActions = if (completed) {
                    listOf(
                        CustomAccessibilityAction(
                            label = returnActiveLabel,
                        ) {
                            onReturnActive()
                            true
                        },
                    )
                } else {
                    listOf(
                        CustomAccessibilityAction(label = completeLabel) { onCompleteClick(); true },
                        CustomAccessibilityAction(label = rescheduleLabel) { onRescheduleClick(); true },
                        CustomAccessibilityAction(label = editLabel) { onEditClick(); true },
                        CustomAccessibilityAction(label = deleteLabel) { onDeleteClick(); true },
                    )
                }
            },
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
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("timeline_subtitle_${reminder.id}"),
                        )
                        if (reminder.alarmEnabled) {
                            Icon(
                                painter = painterResource(R.drawable.ic_bell),
                                contentDescription = stringResource(R.string.alarm_label),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                        if (reminder.requirePhotoConfirmation) {
                            Icon(
                                painter = painterResource(R.drawable.ic_camera),
                                contentDescription = stringResource(R.string.calendar_detail_need_photo),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    }
                    FlowRow(
                        modifier = Modifier.padding(top = 3.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        topics.forEach { topic ->
                            TimelineTopicChip(topic = topic, muted = completed)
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
                        if (completed) {
                            TimelineMetaChip(
                                text = stringResource(R.string.completed_mark),
                                leadingIconRes = R.drawable.ic_check_circle,
                            )
                        }
                        if (completed && reminder.requirePhotoConfirmation &&
                            reminder.resolvedCompletionPhotoPaths.isEmpty()
                        ) {
                            TimelineWarningChip(
                                text = stringResource(R.string.no_photo_confirmation_mark),
                                leadingIconRes = R.drawable.ic_camera,
                            )
                        }
                    }
                    if (!completed && hasSavedResult) {
                        SavedResultStrip(
                            onClick = onRestoreSaved,
                            modifier = Modifier.testTag("timeline_saved_result_${reminder.id}"),
                        )
                    }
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

@Composable
private fun SavedResultStrip(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_camera),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(14.dp),
        )
        Text(
            text = stringResource(R.string.saved_result_strip),
            style = MaterialTheme.typography.labelMedium.copy(fontSize = 13.sp),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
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
    message: String,
    actionLabel: String,
    onUndo: () -> Unit,
    onTimeout: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String = "undo_cancel_snackbar",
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
            .testTag(testTag),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = message,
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
                    text = actionLabel,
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
