package com.pomni.app.ui.personalization

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pomni.app.R
import com.pomni.app.data.AppSettings
import com.pomni.app.data.AppTheme
import com.pomni.app.data.BackupManager
import com.pomni.app.data.TimeFormat
import com.pomni.app.data.TopicIconKeys
import com.pomni.app.data.TopicIconStorage
import com.pomni.app.data.db.Topic
import com.pomni.app.ui.TopicAvatar
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PersonalizationScreen(
    viewModel: PersonalizationViewModel,
    iconStore: TopicIconStorage,
    settings: AppSettings,
    backupManager: BackupManager,
    appVersion: String,
    onRescheduleSummary: () -> Unit = {},
    onAdvanceSettingsChanged: () -> Unit = {},
    onBack: () -> Unit,
) {
    val topics by viewModel.topics.collectAsStateWithLifecycle()
    val editor by viewModel.editor.collectAsStateWithLifecycle()
    val deleteTarget by viewModel.deleteTarget.collectAsStateWithLifecycle()
    val theme by settings.theme.collectAsStateWithLifecycle()
    val timeFormat by settings.timeFormat.collectAsStateWithLifecycle()
    val trashRetentionDays by settings.trashRetentionDays.collectAsStateWithLifecycle()
    val missedSummaryEnabled by settings.missedSummaryEnabled.collectAsStateWithLifecycle()
    val missedSummaryIntervalDays by settings.missedSummaryIntervalDays.collectAsStateWithLifecycle()
    val missedSummaryHour by settings.missedSummaryHour.collectAsStateWithLifecycle()
    val defaultAdvanceMinutes by settings.defaultAdvanceReminderMinutes.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var backupBusy by remember { mutableStateOf(false) }
    var backupStatus by remember { mutableStateOf<String?>(null) }
    var backupStatusIsError by remember { mutableStateOf(false) }
    var pendingRestoreUri by remember { mutableStateOf<Uri?>(null) }

    val createBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                backupBusy = true
                backupStatus = null
                val result = runCatching { backupManager.exportTo(uri) }
                backupBusy = false
                backupStatusIsError = result.isFailure
                backupStatus = if (result.isSuccess) {
                    context.getString(R.string.backup_export_success)
                } else {
                    context.getString(R.string.backup_error, result.exceptionOrNull()?.message.orEmpty())
                }
            }
        }
    }
    val openBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) pendingRestoreUri = uri
    }

    BackHandler(onBack = onBack)

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .padding(horizontal = 16.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("personalization_back"),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_arrow_back),
                        contentDescription = stringResource(R.string.personalization_back),
                    )
                }
                Text(
                    text = stringResource(R.string.personalization_title),
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.padding(start = 4.dp),
                )
            }
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .testTag("topics_list"),
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "appearance") {
                    SettingsSection(
                        title = stringResource(R.string.settings_theme_section),
                        iconRes = R.drawable.ic_personalization,
                        description = stringResource(R.string.settings_theme_description),
                    ) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            SettingOptionPill(
                                label = stringResource(R.string.theme_standard),
                                selected = theme == AppTheme.STANDARD,
                                onClick = { settings.setTheme(AppTheme.STANDARD) },
                                modifier = Modifier.testTag("theme_standard"),
                            )
                            SettingOptionPill(
                                label = stringResource(R.string.theme_light),
                                selected = theme == AppTheme.LIGHT,
                                onClick = { settings.setTheme(AppTheme.LIGHT) },
                                modifier = Modifier.testTag("theme_light"),
                            )
                            SettingOptionPill(
                                label = stringResource(R.string.theme_dark),
                                selected = theme == AppTheme.DARK,
                                onClick = { settings.setTheme(AppTheme.DARK) },
                                modifier = Modifier.testTag("theme_dark"),
                            )
                            SettingOptionPill(
                                label = stringResource(R.string.theme_system),
                                selected = theme == AppTheme.SYSTEM,
                                onClick = { settings.setTheme(AppTheme.SYSTEM) },
                                modifier = Modifier.testTag("theme_system"),
                            )
                        }
                    }
                }
                item(key = "time_format") {
                    SettingsSection(
                        title = stringResource(R.string.settings_time_format_section),
                        iconRes = R.drawable.ic_clock,
                        description = stringResource(R.string.settings_time_format_description),
                    ) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            SettingOptionPill(
                                label = stringResource(R.string.time_format_24),
                                selected = timeFormat == TimeFormat.HOURS_24,
                                onClick = { settings.setTimeFormat(TimeFormat.HOURS_24) },
                                modifier = Modifier.testTag("time_format_24"),
                            )
                            SettingOptionPill(
                                label = stringResource(R.string.time_format_12),
                                selected = timeFormat == TimeFormat.HOURS_12,
                                onClick = { settings.setTimeFormat(TimeFormat.HOURS_12) },
                                modifier = Modifier.testTag("time_format_12"),
                            )
                        }
                    }
                }
                item(key = "topics") {
                    SettingsSection(
                        title = stringResource(R.string.topics_section),
                        iconRes = R.drawable.ic_tasks,
                        description = stringResource(R.string.topics_section_description),
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            topics.forEachIndexed { index, topic ->
                                TopicRow(
                                    topic = topic,
                                    iconStore = iconStore,
                                    onEdit = { viewModel.openEdit(topic) },
                                    onDelete = { viewModel.requestDelete(topic) },
                                )
                                if (index < topics.lastIndex) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(vertical = 4.dp),
                                        color = MaterialTheme.colorScheme.outlineVariant,
                                    )
                                }
                            }
                            if (topics.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(10.dp))
                            }
                            Button(
                                onClick = viewModel::openCreate,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("topic_add_button"),
                                shape = RoundedCornerShape(percent = 50),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onSurface,
                                ),
                            ) {
                                Text(stringResource(R.string.topic_add), style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
                item(key = "archive_settings") {
                    SettingsSection(
                        title = stringResource(R.string.settings_archive_section),
                        iconRes = R.drawable.ic_archive,
                        description = stringResource(R.string.settings_archive_description),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = stringResource(R.string.settings_trash_retention_title),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                listOf(7, 14, 30, 90).forEach { days ->
                                    SettingOptionPill(
                                        label = stringResource(R.string.settings_trash_retention_days, days),
                                        selected = trashRetentionDays == days,
                                        onClick = { settings.setTrashRetentionDays(days) },
                                        modifier = Modifier.testTag("trash_retention_$days"),
                                    )
                                }
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Text(
                                text = stringResource(R.string.advance_title),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = stringResource(R.string.advance_section_description),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                com.pomni.app.data.AppSettings.ADVANCE_REMINDER_OPTIONS.forEach { minutes ->
                                    val selected = minutes in defaultAdvanceMinutes
                                    val updated = if (selected) {
                                        defaultAdvanceMinutes - minutes
                                    } else {
                                        (defaultAdvanceMinutes + minutes).sorted()
                                    }
                                    SettingOptionPill(
                                        label = personalizationAdvanceLabel(minutes),
                                        selected = selected,
                                        onClick = {
                                            settings.setDefaultAdvanceReminderMinutes(updated)
                                            onAdvanceSettingsChanged()
                                        },
                                        modifier = Modifier.testTag("advance_default_$minutes"),
                                    )
                                }
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.settings_missed_summary_enabled),
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = stringResource(R.string.settings_missed_summary_description),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Switch(
                                    checked = missedSummaryEnabled,
                                    onCheckedChange = { enabled ->
                                        settings.setMissedSummaryEnabled(enabled)
                                        onRescheduleSummary()
                                    },
                                    modifier = Modifier.testTag("missed_summary_switch"),
                                )
                            }
                            if (missedSummaryEnabled) {
                                Text(
                                    text = stringResource(R.string.settings_missed_summary_frequency),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    listOf(
                                        1 to stringResource(R.string.missed_interval_daily),
                                        3 to stringResource(R.string.missed_interval_3_days),
                                        7 to stringResource(R.string.missed_interval_weekly),
                                    ).forEach { (days, label) ->
                                        SettingOptionPill(
                                            label = label,
                                            selected = missedSummaryIntervalDays == days,
                                            onClick = {
                                                settings.setMissedSummaryIntervalDays(days)
                                                onRescheduleSummary()
                                            },
                                            modifier = Modifier.testTag("missed_interval_$days"),
                                        )
                                    }
                                }
                                Text(
                                    text = stringResource(R.string.settings_missed_summary_time),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    listOf(9, 12, 18, 20).forEach { hour ->
                                        SettingOptionPill(
                                            label = com.pomni.app.ui.formatClockTime(hour, 0, timeFormat),
                                            selected = missedSummaryHour == hour,
                                            onClick = {
                                                settings.setMissedSummaryHour(hour)
                                                onRescheduleSummary()
                                            },
                                            modifier = Modifier.testTag("missed_hour_$hour"),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                item(key = "backup") {
                    SettingsSection(
                        title = stringResource(R.string.settings_backup_section),
                        iconRes = R.drawable.ic_download,
                        description = stringResource(R.string.settings_backup_description),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    if (!backupBusy) {
                                        val name = "pomni-backup-${
                                            LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmm"))
                                        }.${BackupManager.FILE_EXTENSION}"
                                        runCatching { createBackupLauncher.launch(name) }
                                            .onFailure {
                                                backupStatusIsError = true
                                                backupStatus = context.getString(R.string.backup_no_app)
                                            }
                                    }
                                },
                                enabled = !backupBusy,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("backup_export_button"),
                                shape = RoundedCornerShape(percent = 50),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary,
                                ),
                            ) {
                                Text(stringResource(R.string.backup_export_action), style = MaterialTheme.typography.labelLarge)
                            }
                            Button(
                                onClick = {
                                    if (!backupBusy) {
                                        runCatching { openBackupLauncher.launch(arrayOf("*/*")) }
                                            .onFailure {
                                                backupStatusIsError = true
                                                backupStatus = context.getString(R.string.backup_no_app)
                                            }
                                    }
                                },
                                enabled = !backupBusy,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("backup_restore_button"),
                                shape = RoundedCornerShape(percent = 50),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onSurface,
                                ),
                            ) {
                                Text(stringResource(R.string.backup_restore_action), style = MaterialTheme.typography.labelLarge)
                            }
                            if (backupBusy) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                    Spacer(modifier = Modifier.size(8.dp))
                                    Text(
                                        text = stringResource(R.string.backup_in_progress),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            backupStatus?.let { status ->
                                Text(
                                    text = status,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (backupStatusIsError) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        MaterialTheme.colorScheme.primary
                                    },
                                    modifier = Modifier.testTag("backup_status"),
                                )
                            }
                        }
                    }
                }
                item(key = "feedback") {
                    SettingsSection(
                        title = stringResource(R.string.settings_feedback_section),
                        iconRes = R.drawable.ic_edit,
                        description = stringResource(R.string.settings_feedback_description),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    if (!sendFeedbackEmail(context, appVersion)) {
                                        Toast.makeText(
                                            context,
                                            R.string.feedback_email_unavailable,
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("feedback_button"),
                                shape = RoundedCornerShape(percent = 50),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onSurface,
                                ),
                            ) {
                                Text(stringResource(R.string.feedback_send_action), style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
                item(key = "about") {
                    SettingsSection(
                        title = stringResource(R.string.settings_about_section),
                        iconRes = R.drawable.ic_settings,
                        description = stringResource(R.string.settings_about_description),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.settings_version_label),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = stringResource(R.string.settings_version_value, appVersion),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.testTag("app_version"),
                            )
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        AboutLinkRow(
                            label = stringResource(R.string.settings_privacy_policy_action),
                            tag = "about_privacy_policy",
                            onClick = { openExternalUrl(context, PRIVACY_POLICY_URL) },
                        )
                        AboutLinkRow(
                            label = stringResource(R.string.settings_app_page_action),
                            tag = "about_app_page",
                            onClick = { openExternalUrl(context, APP_PAGE_URL) },
                        )
                    }
                }
            }
        }
    }

    if (pendingRestoreUri != null) {
        val restoreUri = pendingRestoreUri
        AlertDialog(
            onDismissRequest = { pendingRestoreUri = null },
            title = { Text(stringResource(R.string.backup_restore_confirm_title)) },
            text = { Text(stringResource(R.string.backup_restore_confirm_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingRestoreUri = null
                        restoreUri?.let { uri ->
                            scope.launch {
                                backupBusy = true
                                backupStatus = null
                                val result = runCatching { backupManager.restoreFrom(uri) }
                                backupBusy = false
                                backupStatusIsError = result.isFailure
                                backupStatus = result.fold(
                                    onSuccess = {
                                        context.getString(
                                            R.string.backup_restore_success,
                                            it.reminders,
                                            it.topics,
                                        )
                                    },
                                    onFailure = {
                                        context.getString(R.string.backup_error, it.message.orEmpty())
                                    },
                                )
                            }
                        }
                    },
                    modifier = Modifier.testTag("backup_restore_confirm"),
                ) {
                    Text(stringResource(R.string.backup_restore_confirm_action))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingRestoreUri = null },
                    modifier = Modifier.testTag("backup_restore_cancel"),
                ) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    editor?.let { state ->
        TopicEditorDialog(
            state = state,
            iconStore = iconStore,
            onNameChange = viewModel::onNameChange,
            onIconSelect = viewModel::onIconSelect,
            onColorSelect = viewModel::onColorSelect,
            onCustomIconPicked = viewModel::onCustomIconPicked,
            onSave = viewModel::save,
            onDismiss = viewModel::closeEditor,
        )
    }

    deleteTarget?.let { topic ->
        AlertDialog(
            onDismissRequest = viewModel::dismissDelete,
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
            title = { Text(stringResource(R.string.topic_delete_title)) },
            text = { Text(stringResource(R.string.topic_delete_message)) },
            confirmButton = {
                TextButton(
                    onClick = viewModel::confirmDelete,
                    modifier = Modifier.testTag("topic_delete_confirm"),
                ) {
                    Text(stringResource(R.string.topic_delete_confirm))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = viewModel::dismissDelete,
                    modifier = Modifier.testTag("topic_delete_cancel"),
                ) {
                    Text(stringResource(R.string.topic_cancel))
                }
            },
        )
    }
}


@Composable
private fun personalizationAdvanceLabel(minutes: Int): String =
    if (minutes >= 60 && minutes % 60 == 0) {
        stringResource(R.string.advance_interval_hours, minutes / 60)
    } else {
        stringResource(R.string.advance_interval_minutes, minutes)
    }

private const val PRIVACY_POLICY_URL = "https://artyomhack.github.io/Pomni/privacy.html"
private const val APP_PAGE_URL = "https://artyomhack.github.io/Pomni/"

private fun openExternalUrl(context: android.content.Context, url: String) {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
    try {
        context.startActivity(intent)
    } catch (_: Exception) {
        Toast.makeText(context, R.string.settings_link_unavailable, Toast.LENGTH_SHORT).show()
    }
}

@Composable
private fun AboutLinkRow(
    label: String,
    tag: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        Icon(
            painter = painterResource(R.drawable.ic_chevron_right),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun SettingsSection(
    title: String,
    @DrawableRes iconRes: Int,
    description: String? = null,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(1.dp, RoundedCornerShape(24.dp))
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontSize = 16.sp, fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        if (!description.isNullOrBlank()) {
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        content()
    }
}

@Composable
private fun SettingOptionPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelLarge,
        color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
        modifier = modifier
            .clip(RoundedCornerShape(percent = 50))
            .background(
                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primaryContainer,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
    )
}

@Composable
private fun TopicRow(
    topic: Topic,
    iconStore: TopicIconStorage,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("topic_item_${topic.id}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TopicAvatar(
            iconKey = topic.iconKey,
            colorKey = topic.colorKey,
            customIconPath = topic.customIconPath,
            iconStore = iconStore,
        )
        Text(
            text = topic.name,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 12.dp),
        )
        val deleteInteraction = remember { MutableInteractionSource() }
        val deletePressed by deleteInteraction.collectIsPressedAsState()
        IconButton(
            onClick = onEdit,
            modifier = Modifier
                .size(48.dp)
                .testTag("topic_edit_${topic.id}"),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_edit),
                contentDescription = stringResource(R.string.topic_edit),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
        IconButton(
            onClick = onDelete,
            interactionSource = deleteInteraction,
            modifier = Modifier
                .size(48.dp)
                .testTag("topic_delete_${topic.id}"),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_delete),
                contentDescription = stringResource(R.string.topic_delete),
                tint = if (deletePressed) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun TopicEditorDialog(
    state: TopicEditorState,
    iconStore: TopicIconStorage,
    onNameChange: (String) -> Unit,
    onIconSelect: (String) -> Unit,
    onColorSelect: (String) -> Unit,
    onCustomIconPicked: (Uri) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onCustomIconPicked(uri)
    }
    val nameError = state.error?.takeIf(::isNameError)
    val iconError = state.error?.takeUnless(::isNameError)

    Dialog(onDismissRequest = onDismiss) {
        androidx.compose.material3.Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(
                        if (state.topicId == null) R.string.topic_editor_new else R.string.topic_editor_edit,
                    ),
                    style = MaterialTheme.typography.titleLarge,
                )
                TextField(
                    value = state.name,
                    onValueChange = onNameChange,
                    label = { Text(stringResource(R.string.topic_name_label)) },
                    isError = nameError != null,
                    shape = MaterialTheme.shapes.medium,
                    colors = personalizationTextFieldColors(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("topic_name_field"),
                )
                if (nameError != null) {
                    Text(
                        text = stringResource(topicErrorRes(nameError)),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.testTag("topic_name_error"),
                    )
                }

                Text(
                    text = stringResource(R.string.topic_icons_title),
                    style = MaterialTheme.typography.titleSmall,
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(TopicIcons.BUILT_IN, key = { it }) { key ->
                        val selected = state.iconKey == key && state.customIconPath == null
                        val container = TopicColors.container(state.colorKey)
                        val accent = TopicColors.accent(state.colorKey)
                        val label = stringResource(topicIconLabelRes(key))
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(if (selected) container else MaterialTheme.colorScheme.surfaceVariant)
                                .border(
                                    width = if (selected) 2.dp else 1.dp,
                                    color = if (selected) accent else MaterialTheme.colorScheme.outline,
                                    shape = CircleShape,
                                )
                                .testTag("topic_icon_$key")
                                .semantics { contentDescription = label }
                                .clickable { onIconSelect(key) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                painter = painterResource(TopicIcons.iconRes(key)),
                                contentDescription = null,
                                tint = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    val customSelected = state.iconKey == TopicIconKeys.CUSTOM
                    if (customSelected && state.customIconPath != null) {
                        TopicAvatar(
                            iconKey = state.iconKey,
                            colorKey = state.colorKey,
                            customIconPath = state.customIconPath,
                            iconStore = iconStore,
                            size = 44.dp,
                            modifier = Modifier.testTag("topic_custom_icon_preview"),
                        )
                    }
                    Button(
                        onClick = {
                            picker.launch(arrayOf("image/png", "image/jpeg", "image/svg+xml"))
                        },
                        modifier = Modifier.testTag("topic_icon_pick_custom"),
                        shape = MaterialTheme.shapes.medium,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                        ),
                    ) {
                        Text(stringResource(R.string.topic_custom_icon))
                    }
                }
                Text(
                    text = stringResource(R.string.topic_custom_icon_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Text(
                    text = stringResource(R.string.topic_colors_title),
                    style = MaterialTheme.typography.titleSmall,
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(TopicColors.ALL, key = { it }) { key ->
                        val selected = state.colorKey == key
                        val accent = TopicColors.accent(key)
                        val label = stringResource(topicColorLabelRes(key))
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(accent)
                                .border(
                                    width = if (selected) 3.dp else 0.dp,
                                    color = if (selected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                    shape = CircleShape,
                                )
                                .testTag("topic_color_$key")
                                .semantics { contentDescription = label }
                                .clickable { onColorSelect(key) },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (selected) {
                                Text(
                                    text = stringResource(R.string.topic_color_check),
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            }
                        }
                    }
                }

                if (iconError != null) {
                    Text(
                        text = stringResource(topicErrorRes(iconError)),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.testTag("topic_icon_error"),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("topic_cancel_button"),
                    ) {
                        Text(stringResource(R.string.topic_cancel))
                    }
                    Button(
                        onClick = onSave,
                        enabled = !state.isSaving,
                        modifier = Modifier.testTag("topic_save_button"),
                        shape = MaterialTheme.shapes.medium,
                    ) {
                        Text(stringResource(R.string.topic_save))
                    }
                }
            }
        }
    }
}

@Composable
private fun personalizationTextFieldColors() = TextFieldDefaults.colors(
    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
    disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
    errorContainerColor = MaterialTheme.colorScheme.surfaceVariant,
    focusedIndicatorColor = Color.Transparent,
    unfocusedIndicatorColor = Color.Transparent,
    disabledIndicatorColor = Color.Transparent,
    errorIndicatorColor = Color.Transparent,
    cursorColor = MaterialTheme.colorScheme.primary,
)

private fun isNameError(error: TopicEditorError): Boolean =
    error == TopicEditorError.EMPTY_NAME ||
        error == TopicEditorError.NAME_TOO_LONG ||
        error == TopicEditorError.DUPLICATE_NAME

@StringRes
private fun topicErrorRes(error: TopicEditorError): Int = when (error) {
    TopicEditorError.EMPTY_NAME -> R.string.topic_error_empty_name
    TopicEditorError.NAME_TOO_LONG -> R.string.topic_error_name_too_long
    TopicEditorError.DUPLICATE_NAME -> R.string.topic_error_duplicate_name
    TopicEditorError.INVALID_ICON -> R.string.topic_error_invalid_icon
    TopicEditorError.INVALID_COLOR -> R.string.topic_error_invalid_color
    TopicEditorError.NOT_FOUND -> R.string.topic_error_not_found
    TopicEditorError.ICON_FILE_TOO_LARGE -> R.string.topic_error_icon_file_too_large
    TopicEditorError.ICON_DIMENSIONS_TOO_LARGE -> R.string.topic_error_icon_dimensions_too_large
    TopicEditorError.ICON_UNSUPPORTED_TYPE -> R.string.topic_error_icon_unsupported
    TopicEditorError.ICON_INVALID_IMAGE -> R.string.topic_error_icon_invalid
    TopicEditorError.ICON_SAVE_FAILED -> R.string.topic_error_icon_save
    TopicEditorError.SAVE_FAILED -> R.string.topic_error_save
}

@StringRes
private fun topicIconLabelRes(key: String): Int = when (key) {
    TopicIconKeys.WORK -> R.string.topic_icon_work
    TopicIconKeys.HOME -> R.string.topic_icon_home
    TopicIconKeys.PERSONAL -> R.string.topic_icon_personal
    TopicIconKeys.SHOPPING -> R.string.topic_icon_shopping
    TopicIconKeys.HEALTH -> R.string.topic_icon_health
    TopicIconKeys.STUDY -> R.string.topic_icon_study
    TopicIconKeys.SPORT -> R.string.topic_icon_sport
    TopicIconKeys.FINANCE -> R.string.topic_icon_finance
    TopicIconKeys.TRAVEL -> R.string.topic_icon_travel
    else -> R.string.topic_icon_other
}

@StringRes
private fun topicColorLabelRes(key: String): Int = when (key) {
    com.pomni.app.data.TopicColorKeys.TEAL -> R.string.topic_color_teal
    com.pomni.app.data.TopicColorKeys.GREEN -> R.string.topic_color_green
    com.pomni.app.data.TopicColorKeys.OLIVE -> R.string.topic_color_olive
    com.pomni.app.data.TopicColorKeys.AMBER -> R.string.topic_color_amber
    com.pomni.app.data.TopicColorKeys.ORANGE -> R.string.topic_color_orange
    com.pomni.app.data.TopicColorKeys.RED -> R.string.topic_color_red
    com.pomni.app.data.TopicColorKeys.TAUPE -> R.string.topic_color_taupe
    else -> R.string.topic_color_blue
}
