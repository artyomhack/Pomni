package com.pomni.app.ui.list

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pomni.app.R
import com.pomni.app.data.PhotoStore
import com.pomni.app.data.db.Reminder
import com.pomni.app.data.db.Topic
import com.pomni.app.ui.formatDueAt
import com.pomni.app.ui.urgencyLabelRes

private const val NO_REMINDER_ID = 0L

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReminderListScreen(
    viewModel: ReminderListViewModel,
    photoStore: PhotoStore,
    topics: List<Topic>,
    canScheduleExact: Boolean,
    notificationsEnabled: Boolean,
    onRequestExactAlarmPermission: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onAddClick: () -> Unit,
    onReminderClick: (Long) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val topicNames = remember(topics) { topics.associate { it.id to it.name } }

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
        topBar = {
            CenterAlignedTopAppBar(title = { Text(stringResource(R.string.app_name)) })
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onAddClick,
                modifier = Modifier.testTag("fab_add"),
            ) {
                Text(
                    text = stringResource(R.string.add_symbol),
                    style = MaterialTheme.typography.headlineMedium,
                )
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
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
private fun ReminderListItem(
    reminder: Reminder,
    topicName: String?,
    busy: Boolean,
    onCompleteClick: () -> Unit,
    onClick: () -> Unit,
) {
    val overdue = !reminder.isCompleted && reminder.dueAtUtc < System.currentTimeMillis()
    val dueText = formatDueAt(reminder.dueAtUtc)
    val urgencyLabel = stringResource(urgencyLabelRes(reminder.urgency))
    val overdueLabel = stringResource(R.string.overdue)
    val meta = buildList {
        add(dueText)
        add(urgencyLabel)
        if (topicName != null) add(topicName)
        if (overdue) add(overdueLabel)
    }.joinToString(" · ")

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .testTag("reminder_item_${reminder.id}")
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(8.dp),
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
                    style = MaterialTheme.typography.bodyLarge,
                    textDecoration = if (reminder.isCompleted) TextDecoration.LineThrough else null,
                )
                Text(
                    text = meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
