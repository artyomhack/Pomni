package com.pomni.app.ui.edit

import android.Manifest
import android.content.pm.PackageManager
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pomni.app.R
import com.pomni.app.data.db.Recurrence
import com.pomni.app.data.db.Urgency
import com.pomni.app.speech.SpeechLanguage
import com.pomni.app.speech.SpeechRecognitionException
import com.pomni.app.speech.SpeechToText
import com.pomni.app.ui.dayLabelRes
import com.pomni.app.ui.formatDueAt
import com.pomni.app.ui.recurrenceLabelRes
import com.pomni.app.ui.urgencyLabelRes
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ReminderEditScreen(
    viewModel: ReminderEditViewModel,
    speechToText: SpeechToText,
    onDone: (saved: Boolean) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    if (state.isLoading) {
        Scaffold(
            topBar = {
                TopAppBar(title = { Text(stringResource(R.string.edit_title_existing)) })
            },
        ) { padding ->
            Box(
                modifier = Modifier
                    .padding(padding)
                    .fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(modifier = Modifier.testTag("edit_loading"))
            }
        }
        return
    }

    LaunchedEffect(state.isSaved, state.isDeleted) {
        when {
            state.isSaved -> onDone(true)
            state.isDeleted -> onDone(false)
        }
    }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var language by rememberSaveable { mutableStateOf(SpeechLanguage.RU) }
    var isRecognizing by remember { mutableStateOf(false) }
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

    val launchRecognition: () -> Unit = {
        if (!isRecognizing) {
            isRecognizing = true
            scope.launch {
                try {
                    runCatching { speechToText.ensureOfflineModel(language) }
                    speechToText.recognize(listOf(language))
                        .onSuccess { text -> viewModel.onTranscribedText(text) }
                        .onFailure { error ->
                            val code = (error as? SpeechRecognitionException)?.code
                            val message = speechErrorMessages[code] ?: genericSpeechError
                            scope.launch { snackbarHostState.showSnackbar(message) }
                        }
                } finally {
                    isRecognizing = false
                }
            }
        }
    }

    val recordAudioPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) launchRecognition()
    }

    val onMicClick: () -> Unit = {
        if (!isRecognizing) {
            val hasPermission = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO,
            ) == PackageManager.PERMISSION_GRANTED
            if (hasPermission) {
                launchRecognition()
            } else {
                recordAudioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }

    val selectLanguage: (SpeechLanguage) -> Unit = { newLanguage ->
        if (language != newLanguage) {
            language = newLanguage
            scope.launch {
                runCatching { speechToText.ensureOfflineModel(newLanguage) }
            }
        }
    }

    LaunchedEffect(Unit) {
        // Заранее запрашиваем офлайн-пакет языка по умолчанию (RU).
        runCatching { speechToText.ensureOfflineModel(SpeechLanguage.RU) }
    }

    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    var pendingDateMillis by remember { mutableStateOf<Long?>(null) }
    var showDeleteDialog by remember { mutableStateOf(false) }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        stringResource(
                            if (state.reminderId == null) R.string.edit_title_new else R.string.edit_title_existing,
                        ),
                    )
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(
                value = state.text,
                onValueChange = viewModel::onTextChange,
                label = { Text(stringResource(R.string.text_field_label)) },
                isError = state.textError != null,
                supportingText = state.textError?.let { error ->
                    { Text(stringResource(errorRes(error))) }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("reminder_text_field"),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.testTag("language_selector"),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SpeechLanguage.values().forEach { option ->
                        FilterChip(
                            selected = language == option,
                            onClick = { selectLanguage(option) },
                            label = { Text(stringResource(languageLabelRes(option))) },
                        )
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                if (isRecognizing) {
                    CircularProgressIndicator(
                        modifier = Modifier
                            .size(24.dp)
                            .testTag("mic_progress"),
                        strokeWidth = 2.dp,
                    )
                }
                IconButton(
                    onClick = onMicClick,
                    modifier = Modifier.testTag("mic_button"),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_mic),
                        contentDescription = stringResource(R.string.mic_content_description),
                    )
                }
            }

            val dueLabel = state.dueAtUtc?.let { formatDueAt(it) }
                ?: stringResource(R.string.due_field_placeholder)
            OutlinedButton(
                onClick = { showDatePicker = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("reminder_due_field"),
            ) {
                Text("${stringResource(R.string.due_field_label)}: $dueLabel")
            }
            if (state.dueAtError != null) {
                Text(
                    text = stringResource(errorRes(state.dueAtError!!)),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
            }

            Text(
                text = stringResource(R.string.urgency_title),
                style = MaterialTheme.typography.titleSmall,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Urgency.entries.forEach { urgency ->
                    FilterChip(
                        selected = state.urgency == urgency,
                        onClick = { viewModel.onUrgencyChange(urgency) },
                        label = { Text(stringResource(urgencyLabelRes(urgency))) },
                        modifier = Modifier.testTag("urgency_option_${urgency.name.lowercase()}"),
                    )
                }
            }

            Text(
                text = stringResource(R.string.recurrence_title),
                style = MaterialTheme.typography.titleSmall,
            )
            Box {
                var expanded by remember { mutableStateOf(false) }
                OutlinedButton(
                    onClick = { expanded = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("recurrence_selector"),
                ) {
                    Text(stringResource(recurrenceLabelRes(state.recurrence)))
                }
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    Recurrence.entries.forEach { option ->
                        DropdownMenuItem(
                            text = { Text(stringResource(recurrenceLabelRes(option))) },
                            onClick = {
                                viewModel.onRecurrenceChange(option)
                                expanded = false
                            },
                        )
                    }
                }
            }
            if (state.recurrence == Recurrence.CUSTOM_DAYS) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DayOfWeek.values().forEach { day ->
                        FilterChip(
                            selected = day in state.repeatDays,
                            onClick = { viewModel.onRepeatDayToggle(day) },
                            label = { Text(stringResource(dayLabelRes(day))) },
                            modifier = Modifier.testTag("repeat_day_${day.value}"),
                        )
                    }
                }
                if (state.repeatDaysError != null) {
                    Text(
                        text = stringResource(errorRes(state.repeatDaysError!!)),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }

            Text(
                text = stringResource(R.string.topic_title),
                style = MaterialTheme.typography.titleSmall,
            )
            val selectedTopicName = state.topics.firstOrNull { it.id == state.topicId }?.name
                ?: stringResource(R.string.topic_none)
            Box {
                var expanded by remember { mutableStateOf(false) }
                OutlinedButton(
                    onClick = { expanded = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("topic_selector"),
                ) {
                    Text(selectedTopicName)
                }
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.topic_none)) },
                        onClick = {
                            viewModel.onTopicSelect(null)
                            expanded = false
                        },
                    )
                    state.topics.forEach { topic ->
                        DropdownMenuItem(
                            text = { Text(topic.name) },
                            onClick = {
                                viewModel.onTopicSelect(topic.id)
                                expanded = false
                            },
                        )
                    }
                }
            }
            OutlinedTextField(
                value = state.newTopicName,
                onValueChange = viewModel::onNewTopicNameChange,
                label = { Text(stringResource(R.string.topic_new_label)) },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("topic_new_field"),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(
                    checked = state.requirePhotoConfirmation,
                    onCheckedChange = viewModel::onRequirePhotoChange,
                    modifier = Modifier.testTag("require_photo_checkbox"),
                )
                Text(stringResource(R.string.require_photo_label))
            }

            Button(
                onClick = { viewModel.save() },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("save_button"),
            ) {
                Text(stringResource(R.string.save))
            }

            if (state.reminderId != null) {
                OutlinedButton(
                    onClick = { showDeleteDialog = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("delete_button"),
                ) {
                    Text(stringResource(R.string.delete))
                }
            }
        }
    }

    if (showDatePicker) {
        val initialDateMillis = state.dueAtUtc?.let { dueAt ->
            Instant.ofEpochMilli(dueAt)
                .atZone(ZoneId.systemDefault())
                .toLocalDate()
                .atStartOfDay(ZoneOffset.UTC)
                .toInstant()
                .toEpochMilli()
        }
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialDateMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        val selected = datePickerState.selectedDateMillis
                        showDatePicker = false
                        if (selected != null) {
                            pendingDateMillis = selected
                            showTimePicker = true
                        }
                    },
                ) {
                    Text(stringResource(R.string.ok))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (showTimePicker) {
        val initialTime = state.dueAtUtc?.let {
            Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalTime()
        } ?: LocalTime.of(9, 0)
        val timePickerState = rememberTimePickerState(
            initialHour = initialTime.hour,
            initialMinute = initialTime.minute,
            is24Hour = true,
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        val dateMillis = pendingDateMillis
                        showTimePicker = false
                        if (dateMillis != null) {
                            val localDate = Instant.ofEpochMilli(dateMillis)
                                .atZone(ZoneOffset.UTC)
                                .toLocalDate()
                            val localDateTime = LocalDateTime.of(
                                localDate,
                                LocalTime.of(timePickerState.hour, timePickerState.minute),
                            )
                            viewModel.onDueAtChange(localDateTime.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli())
                        }
                    },
                ) {
                    Text(stringResource(R.string.ok))
                }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
            text = { TimePicker(state = timePickerState) },
        )
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text(stringResource(R.string.delete_title)) },
            text = { Text(stringResource(R.string.delete_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteDialog = false
                        viewModel.delete()
                    },
                    modifier = Modifier.testTag("delete_confirm_button"),
                ) {
                    Text(stringResource(R.string.confirm_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}

private fun languageLabelRes(language: SpeechLanguage): Int = when (language) {
    SpeechLanguage.RU -> R.string.language_ru
    SpeechLanguage.EN -> R.string.language_en
}

private fun errorRes(error: FormError): Int = when (error) {
    FormError.TEXT_EMPTY -> R.string.text_error_empty
    FormError.TEXT_TOO_LONG -> R.string.text_error_too_long
    FormError.DUE_REQUIRED -> R.string.due_error_required
    FormError.DUE_IN_PAST -> R.string.due_error_in_past
    FormError.REPEAT_DAYS_REQUIRED -> R.string.repeat_days_error
}
