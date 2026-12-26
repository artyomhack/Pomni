package com.pomni.app.ui.archive

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pomni.app.R
import com.pomni.app.data.TimeFormat
import com.pomni.app.data.TopicIconStorage
import com.pomni.app.data.db.Reminder
import com.pomni.app.data.db.Topic
import com.pomni.app.data.db.resolvedCompletionPhotoPaths
import com.pomni.app.data.db.resolvedTopicIds
import com.pomni.app.ui.TopicChip
import com.pomni.app.ui.formatListTime
import com.pomni.app.ui.list.ReminderListViewModel
import com.pomni.app.ui.list.groupCompletedByDay
import com.pomni.app.ui.theme.PomniSpacing
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private enum class ArchiveSegment { COMPLETED, DELETED }

@Composable
fun ArchiveScreen(
    viewModel: ReminderListViewModel,
    iconStore: TopicIconStorage,
    topics: List<Topic>,
    bottomBar: @Composable () -> Unit = {},
    zone: ZoneId = ZoneId.systemDefault(),
    timeFormat: TimeFormat = TimeFormat.HOURS_24,
    trashRetentionDays: Int = 30,
    onReminderClick: (Long) -> Unit = {},
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val deleted by viewModel.deleted.collectAsStateWithLifecycle()
    val topicById = remember(topics) { topics.associateBy { it.id } }
    val today = remember(zone) { LocalDate.now(zone) }
    val groups = remember(state.completed, zone) { groupCompletedByDay(state.completed, zone) }
    val dayFormatter = remember { DateTimeFormatter.ofPattern("dd.MM.yyyy") }
    var segmentName by rememberSaveable { mutableStateOf(ArchiveSegment.COMPLETED.name) }
    val segment = ArchiveSegment.valueOf(segmentName)
    var pendingDeleteForeverId by remember { mutableStateOf<Long?>(null) }
    var showClearTrashConfirm by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = bottomBar,
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, top = PomniSpacing.lg, end = 12.dp, bottom = PomniSpacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.archive_title),
                    style = MaterialTheme.typography.headlineLarge,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("archive_title"),
                )
                if (segment == ArchiveSegment.DELETED && deleted.isNotEmpty()) {
                    TextButton(
                        onClick = { showClearTrashConfirm = true },
                        modifier = Modifier.testTag("archive_clear_trash"),
                    ) {
                        Text(
                            text = stringResource(R.string.archive_clear_trash),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = PomniSpacing.lg)
                    .height(44.dp)
                    .clip(RoundedCornerShape(percent = 50))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(PomniSpacing.xs)
                    .testTag("archive_segment"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(PomniSpacing.xs),
            ) {
                ArchiveSegmentTab(
                    label = stringResource(R.string.archive_tab_completed),
                    count = state.completed.size,
                    selected = segment == ArchiveSegment.COMPLETED,
                    onClick = { segmentName = ArchiveSegment.COMPLETED.name },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("archive_tab_completed"),
                )
                ArchiveSegmentTab(
                    label = stringResource(R.string.archive_tab_deleted),
                    count = deleted.size,
                    selected = segment == ArchiveSegment.DELETED,
                    onClick = { segmentName = ArchiveSegment.DELETED.name },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("archive_tab_deleted"),
                )
            }

            if (segment == ArchiveSegment.COMPLETED) {
                CompletedArchiveList(
                    groups = groups,
                    topicById = topicById,
                    iconStore = iconStore,
                    today = today,
                    dayFormatter = dayFormatter,
                    onReturnToActive = { id -> viewModel.setCompleted(id, false) },
                    onReminderClick = onReminderClick,
                )
            } else {
                DeletedArchiveList(
                    deleted = deleted,
                    topicById = topicById,
                    iconStore = iconStore,
                    zone = zone,
                    timeFormat = timeFormat,
                    trashRetentionDays = trashRetentionDays,
                    onRestore = { id -> viewModel.restoreDeletedReminder(id) },
                    onDeleteForever = { id -> pendingDeleteForeverId = id },
                )
            }
        }
    }

    val deleteForeverReminder = pendingDeleteForeverId
    if (deleteForeverReminder != null) {
        DestroyConfirmDialog(
            title = stringResource(R.string.archive_delete_forever_title),
            text = stringResource(R.string.archive_delete_forever_text),
            confirmLabel = stringResource(R.string.archive_action_delete),
            onDismiss = { pendingDeleteForeverId = null },
            onConfirm = {
                viewModel.deleteReminderPermanently(deleteForeverReminder)
                pendingDeleteForeverId = null
            },
            confirmTag = "archive_delete_forever_confirm",
        )
    }
    if (showClearTrashConfirm) {
        DestroyConfirmDialog(
            title = stringResource(R.string.archive_clear_trash_title),
            text = stringResource(R.string.archive_clear_trash_text, deleted.size),
            confirmLabel = stringResource(R.string.archive_clear_trash_confirm),
            onDismiss = { showClearTrashConfirm = false },
            onConfirm = {
                viewModel.clearDeletedReminders()
                showClearTrashConfirm = false
            },
            confirmTag = "archive_clear_trash_confirm",
        )
    }
}

@Composable
private fun ArchiveSegmentTab(
    label: String,
    count: Int,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(36.dp)
            .clip(RoundedCornerShape(percent = 50))
            .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = if (selected) "$label · $count" else label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 13.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            ),
            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun CompletedArchiveList(
    groups: List<com.pomni.app.ui.list.CompletedDayGroup>,
    topicById: Map<Long, Topic>,
    iconStore: TopicIconStorage,
    today: LocalDate,
    dayFormatter: DateTimeFormatter,
    onReturnToActive: (Long) -> Unit,
    onReminderClick: (Long) -> Unit = {},
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("archive_list"),
        contentPadding = PaddingValues(start = PomniSpacing.lg, end = PomniSpacing.lg, top = PomniSpacing.md, bottom = 110.dp),
        verticalArrangement = Arrangement.spacedBy(PomniSpacing.md),
    ) {
        if (groups.isEmpty()) {
            item(key = "archive_empty") {
                Text(
                    text = stringResource(R.string.archive_empty),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp)
                        .testTag("archive_empty"),
                )
            }
        } else {
            groups.forEach { group ->
                val dayTag = DateTimeFormatter.BASIC_ISO_DATE.format(group.day)
                item(key = "archive_header_$dayTag") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp)
                            .testTag("archive_day_header_$dayTag"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val groupLabel = when (group.day) {
                            today -> stringResource(R.string.completed_today)
                            today.minusDays(1) -> stringResource(R.string.completed_yesterday)
                            else -> dayFormatter.format(group.day)
                        }
                        Text(
                            text = groupLabel,
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = group.reminders.size.toString(),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                items(group.reminders, key = { "archive-${it.id}" }) { reminder ->
                    CompletedArchiveCard(
                        reminder = reminder,
                        topics = reminder.resolvedTopicIds.mapNotNull { topicById[it] },
                        iconStore = iconStore,
                        onReturnToActive = { onReturnToActive(reminder.id) },
                        onOpen = { onReminderClick(reminder.id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun CompletedArchiveCard(
    reminder: Reminder,
    topics: List<Topic>,
    iconStore: TopicIconStorage,
    onReturnToActive: () -> Unit,
    onOpen: () -> Unit = {},
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(1.dp, RoundedCornerShape(22.dp))
            .clip(RoundedCornerShape(22.dp))
            .background(MaterialTheme.colorScheme.surface)
            .clickable(onClickLabel = stringResource(R.string.view_open_action), onClick = onOpen)
            .padding(14.dp)
            .testTag("archive_completed_card_${reminder.id}"),
        verticalArrangement = Arrangement.spacedBy(PomniSpacing.sm),
    ) {
        // У выполненного нет редактирования и удаления: только возврат в активные.
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_check_circle),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.outline,
                modifier = Modifier.size(22.dp),
            )
            Text(
                text = reminder.text,
                style = MaterialTheme.typography.titleMedium,
                textDecoration = TextDecoration.LineThrough,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
        }
        if (topics.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                topics.forEach { topic -> TopicChip(topic = topic, iconStore = iconStore) }
            }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.completed_mark),
                style = MaterialTheme.typography.labelMedium.copy(fontSize = 13.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .clip(RoundedCornerShape(percent = 50))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(horizontal = 10.dp, vertical = 4.dp)
                    .testTag("archive_completed_mark_${reminder.id}"),
            )
            if (reminder.requirePhotoConfirmation && reminder.resolvedCompletionPhotoPaths.isEmpty()) {
                Text(
                    text = stringResource(R.string.no_photo_confirmation_mark),
                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 13.sp),
                    color = com.pomni.app.ui.theme.UrgencyColors.content(com.pomni.app.data.db.Urgency.IMPORTANT),
                    modifier = Modifier
                        .clip(RoundedCornerShape(percent = 50))
                        .background(com.pomni.app.ui.theme.UrgencyColors.container(com.pomni.app.data.db.Urgency.IMPORTANT))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                        .testTag("archive_no_photo_mark_${reminder.id}"),
                )
            }
        }
        Button(
            onClick = onReturnToActive,
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .testTag("archive_return_active_${reminder.id}"),
            shape = RoundedCornerShape(percent = 50),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_repeat),
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = stringResource(R.string.archive_return_active),
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

@Composable
private fun DeletedArchiveList(
    deleted: List<Reminder>,
    topicById: Map<Long, Topic>,
    iconStore: TopicIconStorage,
    zone: ZoneId,
    timeFormat: TimeFormat,
    trashRetentionDays: Int,
    onRestore: (Long) -> Unit,
    onDeleteForever: (Long) -> Unit,
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("archive_list"),
        contentPadding = PaddingValues(start = PomniSpacing.lg, end = PomniSpacing.lg, top = PomniSpacing.md, bottom = 110.dp),
        verticalArrangement = Arrangement.spacedBy(PomniSpacing.md),
    ) {
        if (deleted.isEmpty()) {
            item(key = "archive_trash_empty") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = PomniSpacing.xxl)
                        .shadow(1.dp, RoundedCornerShape(24.dp))
                        .clip(RoundedCornerShape(24.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(horizontal = PomniSpacing.xl, vertical = PomniSpacing.xl)
                        .testTag("archive_trash_empty"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(PomniSpacing.sm),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_delete),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(30.dp),
                    )
                    Text(
                        text = stringResource(R.string.archive_trash_empty_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = stringResource(R.string.archive_trash_empty_subtitle, trashRetentionDays),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        } else {
            items(deleted, key = { "deleted-${it.id}" }) { reminder ->
                DeletedArchiveCard(
                    reminder = reminder,
                    topics = reminder.resolvedTopicIds.mapNotNull { topicById[it] },
                    iconStore = iconStore,
                    zone = zone,
                    timeFormat = timeFormat,
                    onRestore = { onRestore(reminder.id) },
                    onDeleteForever = { onDeleteForever(reminder.id) },
                )
            }
        }
    }
}

@Composable
private fun DeletedArchiveCard(
    reminder: Reminder,
    topics: List<Topic>,
    iconStore: TopicIconStorage,
    zone: ZoneId,
    timeFormat: TimeFormat,
    onRestore: () -> Unit,
    onDeleteForever: () -> Unit,
) {
    val deletedAt = reminder.deletedAtUtc ?: 0L
    val deletedLabel = formatListTime(deletedAt, zone = zone, timeFormat = timeFormat)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(1.dp, RoundedCornerShape(22.dp))
            .clip(RoundedCornerShape(22.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(14.dp)
            .testTag("archive_deleted_card_${reminder.id}"),
        verticalArrangement = Arrangement.spacedBy(PomniSpacing.sm),
    ) {
        Text(
            text = reminder.text,
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            text = stringResource(R.string.archive_deleted_at, deletedLabel),
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (topics.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                topics.forEach { topic -> TopicChip(topic = topic, iconStore = iconStore) }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(PomniSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Button(
                onClick = onRestore,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 44.dp)
                    .testTag("archive_restore_${reminder.id}"),
                shape = RoundedCornerShape(percent = 50),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ),
                contentPadding = PaddingValues(horizontal = 10.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_repeat),
                    contentDescription = null,
                    modifier = Modifier.size(17.dp),
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = stringResource(R.string.archive_restore),
                    style = MaterialTheme.typography.labelMedium,
                    textAlign = TextAlign.Center,
                )
            }
            Button(
                onClick = onDeleteForever,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 44.dp)
                    .testTag("archive_delete_forever_${reminder.id}"),
                shape = RoundedCornerShape(percent = 50),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.Transparent,
                    contentColor = MaterialTheme.colorScheme.error,
                ),
                border = androidx.compose.foundation.BorderStroke(
                    1.dp,
                    MaterialTheme.colorScheme.error.copy(alpha = 0.32f),
                ),
                contentPadding = PaddingValues(horizontal = 8.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_delete),
                    contentDescription = null,
                    modifier = Modifier.size(17.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = stringResource(R.string.archive_delete_forever),
                    style = MaterialTheme.typography.labelMedium,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun DestroyConfirmDialog(
    title: String,
    text: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    confirmTag: String,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(Color.White)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_delete),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(24.dp),
                )
            }
        },
        title = { Text(title, textAlign = TextAlign.Center) },
        text = { Text(text, textAlign = TextAlign.Center) },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                modifier = Modifier.testTag(confirmTag),
            ) {
                Text(confirmLabel, color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        },
    )
}
