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
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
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
import com.pomni.app.ui.DATE_STRIP_DEFAULT_DAYS
import com.pomni.app.ui.activeCountByDay
import com.pomni.app.ui.dateStripDays
import com.pomni.app.ui.TopicAvatar
import com.pomni.app.ui.TopicChip
import com.pomni.app.ui.dayLabelRes
import com.pomni.app.ui.formatDueAt
import com.pomni.app.ui.theme.UrgencyColors
import com.pomni.app.ui.urgencyLabelRes
import com.pomni.app.ui.hasRecordAudioPermission
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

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

    var pendingPhotoReminderId by rememberSaveable { mutableLongStateOf(NO_REMINDER_ID) }
    var pendingPhotoPath by rememberSaveable { mutableStateOf("") }
    var photoBusyReminderId by rememberSaveable { mutableLongStateOf(NO_REMINDER_ID) }
    var pendingCommentReminderId by rememberSaveable { mutableLongStateOf(NO_REMINDER_ID) }

    val takePictureLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture(),
    ) { success ->
        val id = pendingPhotoReminderId
        val path = pendingPhotoPath
        pendingPhotoReminderId = NO_REMINDER_ID
        pendingPhotoPath = ""
        if (success && id != NO_REMINDER_ID && path.isNotEmpty()) {
            val completed = viewModel.completeWithPhoto(id, path)
            if (completed) {
                pendingCommentReminderId = id
            } else {
                // Напоминание удалено, пока была открыта камера: не оставляем файл-сироту.
                runCatching { photoStore.fromRelativePath(path).delete() }
                if (photoBusyReminderId == id) {
                    photoBusyReminderId = NO_REMINDER_ID
                }
            }
        } else {
            if (path.isNotEmpty()) {
                runCatching { photoStore.fromRelativePath(path).delete() }
            }
            if (photoBusyReminderId == id) {
                photoBusyReminderId = NO_REMINDER_ID
            }
        }
    }

    LaunchedEffect(state.completed) {
        if (photoBusyReminderId != NO_REMINDER_ID && state.completed.any { it.id == photoBusyReminderId }) {
            photoBusyReminderId = NO_REMINDER_ID
        }
    }

    val launchPhotoCapture: (Long) -> Unit = { reminderId ->
        val file = photoStore.newPhotoFile(reminderId, System.currentTimeMillis())
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        pendingPhotoReminderId = reminderId
        pendingPhotoPath = photoStore.toRelativePath(file)
        photoBusyReminderId = reminderId
        takePictureLauncher.launch(uri)
    }

    val onCompleteClick: (Reminder) -> Unit = { reminder ->
        when {
            reminder.id == photoBusyReminderId -> Unit
            reminder.isCompleted -> viewModel.setCompleted(reminder.id, false)
            reminder.requirePhotoConfirmation -> launchPhotoCapture(reminder.id)
            else -> viewModel.setCompleted(reminder.id, true)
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
        val completedGroups = remember(filteredCompleted, zone) {
            groupCompletedByDay(filteredCompleted, zone)
        }
        val todayLabel = stringResource(R.string.completed_today)
        val yesterdayLabel = stringResource(R.string.completed_yesterday)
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
                    active = state.active,
                    selectedDay = state.filter.selectedDay,
                    onDayClick = viewModel::toggleDay,
                )
            }

            item(key = "show_completed") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.show_completed),
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Switch(
                        checked = state.showCompleted,
                        onCheckedChange = viewModel::setShowCompleted,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                            checkedTrackColor = MaterialTheme.colorScheme.primary,
                            checkedBorderColor = Color.Transparent,
                            uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            uncheckedTrackColor = MaterialTheme.colorScheme.surface,
                            uncheckedBorderColor = Color.Transparent,
                        ),
                        modifier = Modifier.testTag("show_completed_switch"),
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
                items(filteredActive, key = { "active-${it.id}" }) { reminder ->
                    ReminderListItem(
                        reminder = reminder,
                        topics = reminder.resolvedTopicIds.mapNotNull { topicById[it] },
                        iconStore = iconStore,
                        busy = reminder.id == photoBusyReminderId,
                        onCompleteClick = { onCompleteClick(reminder) },
                        onClick = { onReminderClick(reminder.id) },
                    )
                }
                if (state.showCompleted && completedGroups.isNotEmpty()) {
                    completedGroups.forEach { group ->
                        val dayTag = DateTimeFormatter.BASIC_ISO_DATE.format(group.day)
                        val headerLabel = when (group.day) {
                            today -> todayLabel
                            today.minusDays(1) -> yesterdayLabel
                            else -> DateTimeFormatter.ofPattern("dd.MM.yyyy").format(group.day)
                        }
                        item(key = "completed-header-$dayTag") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 8.dp)
                                    .testTag("completed_day_header_$dayTag"),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = headerLabel,
                                    style = MaterialTheme.typography.titleSmall,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = group.reminders.size.toString(),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        items(group.reminders, key = { "completed-${it.id}" }) { reminder ->
                            ReminderListItem(
                                reminder = reminder,
                                topics = reminder.resolvedTopicIds.mapNotNull { topicById[it] },
                                iconStore = iconStore,
                                busy = reminder.id == photoBusyReminderId,
                                onCompleteClick = { onCompleteClick(reminder) },
                                onClick = { onReminderClick(reminder.id) },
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

    if (pendingCommentReminderId != NO_REMINDER_ID) {
        val reminderId = pendingCommentReminderId
        CompletionCommentDialog(
            initialText = "",
            skipLabel = stringResource(R.string.comment_skip),
            onSkip = { pendingCommentReminderId = NO_REMINDER_ID },
            onSave = { text ->
                viewModel.updateCompletionComment(reminderId, text)
                pendingCommentReminderId = NO_REMINDER_ID
            },
        )
    }
}

@Composable
private fun DateStripRow(
    active: List<Reminder>,
    selectedDay: LocalDate?,
    onDayClick: (LocalDate) -> Unit,
) {
    val today = remember { LocalDate.now() }
    val days = remember(today) { dateStripDays(today, DATE_STRIP_DEFAULT_DAYS) }
    val counts = remember(active, today) { activeCountByDay(active, ZoneId.systemDefault()) }
    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("date_strip"),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DateStripDay(
    day: LocalDate,
    isToday: Boolean,
    isSelected: Boolean,
    activeCount: Int,
    onClick: () -> Unit,
) {
    val darkSelected = isSelected && !isToday
    val container = when {
        isToday -> MaterialTheme.colorScheme.outline
        isSelected -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.surface
    }
    val content = if (darkSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
    val dayTag = DateTimeFormatter.BASIC_ISO_DATE.format(day)
    val shape = RoundedCornerShape(percent = 50)
    Column(
        modifier = Modifier
            .clip(shape)
            .background(container)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag("date_strip_day_$dayTag"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(dayLabelRes(day.dayOfWeek)),
            style = MaterialTheme.typography.labelMedium,
            color = content,
        )
        Text(
            text = day.dayOfMonth.toString(),
            style = MaterialTheme.typography.titleMedium,
            color = content,
        )
        if (activeCount > 0) {
            val badgeContainer = if (darkSelected) {
                MaterialTheme.colorScheme.onPrimary
            } else {
                MaterialTheme.colorScheme.primary
            }
            val badgeContent = if (darkSelected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onPrimary
            }
            Box(
                modifier = Modifier
                    .padding(top = 4.dp)
                    .clip(RoundedCornerShape(percent = 50))
                    .background(badgeContainer)
                    .padding(horizontal = 6.dp, vertical = 2.dp)
                    .testTag("date_strip_count_$dayTag"),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = activeCount.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    color = badgeContent,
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

@Composable
private fun ReminderListItem(
    reminder: Reminder,
    topics: List<Topic>,
    iconStore: TopicIconStorage,
    busy: Boolean,
    onCompleteClick: () -> Unit,
    onClick: () -> Unit,
) {
    val overdue = !reminder.isCompleted && reminder.dueAtUtc < System.currentTimeMillis()
    val meta = formatDueAt(reminder.dueAtUtc)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .testTag("reminder_item_${reminder.id}")
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (busy) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("complete_progress_${reminder.id}"),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        strokeWidth = 2.dp,
                    )
                }
            } else {
                Checkbox(
                    checked = reminder.isCompleted,
                    onCheckedChange = { onCompleteClick() },
                    modifier = Modifier.testTag("complete_checkbox_${reminder.id}"),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = reminder.text,
                    style = MaterialTheme.typography.titleMedium,
                    textDecoration = if (reminder.isCompleted) TextDecoration.LineThrough else null,
                )
                Text(
                    text = meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val descriptionBlocks = remember(reminder.description, reminder.descriptionVoicePath) {
                    decodeReminderDescription(reminder)
                }
                val hasDescription = descriptionBlocks.isNotEmpty()
                if (hasDescription) {
                    val previewText = descriptionBlocks
                        .firstOrNull { it is DescriptionBlock.Paragraph || it is DescriptionBlock.ChecklistItem }
                        ?.text
                        ?.takeIf { it.isNotBlank() }
                        ?: stringResource(R.string.description_voice_note)
                    Row(
                        modifier = Modifier
                            .padding(top = 4.dp)
                            .testTag("description_indicator_${reminder.id}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_edit),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = previewText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                FlowRow(
                    modifier = Modifier.padding(top = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    StatusPill(
                        label = stringResource(urgencyLabelRes(reminder.urgency)),
                        emphasized = reminder.urgency == Urgency.URGENT,
                        containerColor = UrgencyColors.container(reminder.urgency),
                        contentColor = UrgencyColors.content(reminder.urgency),
                    )
                    topics.forEach { topic ->
                        TopicChip(topic = topic, iconStore = iconStore)
                    }
                    if (reminder.isCompleted) {
                        StatusPill(
                            label = stringResource(R.string.status_completed),
                            emphasized = false,
                        )
                    } else if (overdue) {
                        StatusPill(
                            label = stringResource(R.string.overdue),
                            emphasized = true,
                        )
                    }
                }
            }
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
