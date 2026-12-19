package com.pomni.app.ui.list

import android.Manifest
import android.content.pm.PackageManager
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pomni.app.R
import com.pomni.app.data.PhotoStore
import com.pomni.app.data.db.Reminder
import com.pomni.app.data.db.Topic
import com.pomni.app.data.db.Urgency
import com.pomni.app.speech.SpeechRecognitionException
import com.pomni.app.ui.DATE_STRIP_DEFAULT_DAYS
import com.pomni.app.ui.activeCountByDay
import com.pomni.app.ui.dateStripDays
import com.pomni.app.ui.dayLabelRes
import com.pomni.app.ui.formatDueAt
import com.pomni.app.ui.urgencyLabelRes
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private const val NO_REMINDER_ID = 0L

@Composable
fun ReminderListScreen(
    viewModel: ReminderListViewModel,
    voiceViewModel: VoiceInputViewModel,
    photoStore: PhotoStore,
    topics: List<Topic>,
    canScheduleExact: Boolean,
    notificationsEnabled: Boolean,
    onRequestExactAlarmPermission: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onAddClick: () -> Unit,
    onReminderClick: (Long) -> Unit,
    onVoiceResult: (String) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val voiceState by voiceViewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val topicNames = remember(topics) { topics.associate { it.id to it.name } }
    val snackbarHostState = remember { SnackbarHostState() }
    val speechErrorMessages = mapOf(
        SpeechRecognizer.ERROR_NO_MATCH to stringResource(R.string.speech_error_no_match),
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT to stringResource(R.string.speech_error_timeout),
        SpeechRecognizer.ERROR_NETWORK to stringResource(R.string.speech_error_network),
        SpeechRecognizer.ERROR_NETWORK_TIMEOUT to stringResource(R.string.speech_error_network),
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS to stringResource(R.string.speech_error_permission),
        SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED to stringResource(R.string.speech_error_language),
        SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE to stringResource(R.string.speech_error_language),
        SpeechRecognizer.ERROR_CLIENT to stringResource(R.string.speech_error_unavailable),
    )
    val genericSpeechError = stringResource(R.string.speech_error_generic)

    val recordAudioPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) voiceViewModel.recognize()
    }

    val onMicClick: () -> Unit = {
        if (!voiceState.isRecognizing) {
            val hasPermission = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO,
            ) == PackageManager.PERMISSION_GRANTED
            if (hasPermission) {
                voiceViewModel.recognize()
            } else {
                recordAudioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }

    LaunchedEffect(voiceState.resultText) {
        val text = voiceState.resultText
        if (text != null) {
            voiceViewModel.consumeResult()
            onVoiceResult(text)
        }
    }

    LaunchedEffect(voiceState.hasError) {
        if (voiceState.hasError) {
            val message = speechErrorMessages[voiceState.errorCode] ?: genericSpeechError
            // Сначала показываем сообщение (оно приостанавливает эффект), потом сбрасываем ошибку:
            // иначе смена ключа LaunchedEffect отменила бы показ Snackbar.
            snackbarHostState.showSnackbar(message)
            voiceViewModel.consumeError()
        }
    }

    var pendingPhotoReminderId by rememberSaveable { mutableLongStateOf(NO_REMINDER_ID) }
    var pendingPhotoPath by rememberSaveable { mutableStateOf("") }
    var photoBusyReminderId by rememberSaveable { mutableLongStateOf(NO_REMINDER_ID) }

    val takePictureLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture(),
    ) { success ->
        val id = pendingPhotoReminderId
        val path = pendingPhotoPath
        pendingPhotoReminderId = NO_REMINDER_ID
        pendingPhotoPath = ""
        if (success && id != NO_REMINDER_ID && path.isNotEmpty()) {
            val completed = viewModel.completeWithPhoto(id, path)
            if (!completed) {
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
                        CircularProgressIndicator(
                            modifier = Modifier
                                .size(24.dp)
                                .testTag("mic_progress"),
                            strokeWidth = 2.dp,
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
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
        ) {
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineLarge,
                modifier = Modifier.padding(start = 20.dp, top = 16.dp, end = 20.dp, bottom = 12.dp),
            )

            DateStripRow(active = state.active)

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
                    modifier = Modifier.testTag("show_completed_switch"),
                )
            }

            if (!canScheduleExact) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.exact_alarm_warning),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("exact_alarm_warning"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                    TextButton(
                        onClick = onRequestExactAlarmPermission,
                        modifier = Modifier.testTag("exact_alarm_grant_button"),
                    ) {
                        Text(stringResource(R.string.exact_alarm_grant))
                    }
                }
            }
            if (!notificationsEnabled) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.notifications_disabled_hint),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("notifications_disabled_hint"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                    TextButton(
                        onClick = onOpenNotificationSettings,
                        modifier = Modifier.testTag("notifications_settings_button"),
                    ) {
                        Text(stringResource(R.string.notifications_settings))
                    }
                }
            }

            val showEmpty = state.active.isEmpty() &&
                !(state.showCompleted && state.completed.isNotEmpty())
            if (showEmpty) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.empty_state),
                        modifier = Modifier.testTag("empty_state"),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("reminder_list"),
                    contentPadding = PaddingValues(top = 4.dp, bottom = 96.dp),
                ) {
                    items(state.active, key = { "active-${it.id}" }) { reminder ->
                        ReminderListItem(
                            reminder = reminder,
                            topicName = reminder.topicId?.let { topicNames[it] },
                            busy = reminder.id == photoBusyReminderId,
                            onCompleteClick = { onCompleteClick(reminder) },
                            onClick = { onReminderClick(reminder.id) },
                        )
                    }
                    if (state.showCompleted && state.completed.isNotEmpty()) {
                        item(key = "completed-header") {
                            Text(
                                text = stringResource(R.string.completed_section),
                                style = MaterialTheme.typography.titleSmall,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            )
                        }
                        items(state.completed, key = { "completed-${it.id}" }) { reminder ->
                            ReminderListItem(
                                reminder = reminder,
                                topicName = reminder.topicId?.let { topicNames[it] },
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
}

@Composable
private fun DateStripRow(active: List<Reminder>) {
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
                activeCount = counts[day] ?: 0,
            )
        }
    }
}

@Composable
private fun DateStripDay(day: LocalDate, isToday: Boolean, activeCount: Int) {
    val container = if (isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface
    val content = if (isToday) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
    val dayTag = DateTimeFormatter.BASIC_ISO_DATE.format(day)
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(percent = 50))
            .background(container)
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
            val badgeContainer = if (isToday) {
                MaterialTheme.colorScheme.onPrimary
            } else {
                MaterialTheme.colorScheme.primary
            }
            val badgeContent = if (isToday) {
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
private fun ReminderListItem(
    reminder: Reminder,
    topicName: String?,
    busy: Boolean,
    onCompleteClick: () -> Unit,
    onClick: () -> Unit,
) {
    val overdue = !reminder.isCompleted && reminder.dueAtUtc < System.currentTimeMillis()
    val meta = buildList {
        add(formatDueAt(reminder.dueAtUtc))
        if (topicName != null) add(topicName)
    }.joinToString(" · ")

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
                Row(
                    modifier = Modifier.padding(top = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    StatusPill(
                        label = stringResource(urgencyLabelRes(reminder.urgency)),
                        emphasized = reminder.urgency == Urgency.URGENT,
                    )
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
private fun StatusPill(label: String, emphasized: Boolean) {
    val container = if (emphasized) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
    val content = if (emphasized) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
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
