package com.pomni.app.ui.description

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.pomni.app.R
import com.pomni.app.data.DescriptionBlock
import com.pomni.app.data.VoiceNoteRecorder
import com.pomni.app.data.VoiceNoteStore
import kotlinx.coroutines.delay
import java.io.File

@Composable
fun DescriptionEditorDialog(
    initialBlocks: List<DescriptionBlock>,
    initialVoicePath: String?,
    initialVoiceDurationMs: Long?,
    onDismiss: () -> Unit,
    onSave: (List<DescriptionBlock>, String?, Long?) -> Unit,
) {
    val context = LocalContext.current
    val voiceStore = remember { VoiceNoteStore(context) }
    val recorder = remember { VoiceNoteRecorder(context) }
    var blocks by remember { mutableStateOf(initialBlocks.ifEmpty { listOf(DescriptionBlock.Paragraph("")) }) }
    var activeIndex by remember { mutableStateOf(0) }
    var voicePath by remember { mutableStateOf(initialVoicePath) }
    var voiceDurationMs by remember { mutableStateOf(initialVoiceDurationMs) }
    var isRecording by remember { mutableStateOf(false) }
    var recordingFile by remember { mutableStateOf<File?>(null) }
    var recordStartedAt by remember { mutableLongStateOf(0L) }
    var elapsedMs by remember { mutableLongStateOf(0L) }
    var recordError by remember { mutableStateOf(false) }

    fun deleteUnsavedVoice() {
        val current = voicePath
        if (current != null && current != initialVoicePath) {
            voiceStore.delete(current)
        }
    }

    fun handleDismiss() {
        recorder.cancel()
        deleteUnsavedVoice()
        onDismiss()
    }

    fun startRecording() {
        recordError = false
        recorder.cancel()
        val file = voiceStore.newFile()
        if (recorder.start(file)) {
            recordingFile = file
            recordStartedAt = System.currentTimeMillis()
            elapsedMs = 0L
            isRecording = true
        } else {
            recordError = true
        }
    }

    fun stopRecording() {
        val duration = recorder.stop()
        val file = recordingFile
        isRecording = false
        recordingFile = null
        if (duration != null && file != null) {
            val newPath = voiceStore.toRelativePath(file)
            deleteUnsavedVoice()
            voicePath = newPath
            voiceDurationMs = duration
        } else {
            recordError = true
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startRecording() else recordError = true
    }

    val requestRecording: () -> Unit = {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) startRecording() else permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }

    LaunchedEffect(isRecording) {
        while (isRecording) {
            elapsedMs = System.currentTimeMillis() - recordStartedAt
            if (elapsedMs >= VoiceNoteRecorder.MAX_DURATION_MS) {
                stopRecording()
                break
            }
            delay(100)
        }
    }

    Dialog(
        onDismissRequest = { handleDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .imePadding()
                    .padding(16.dp)
                    .testTag("description_editor"),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(R.string.description_title),
                    style = MaterialTheme.typography.headlineMedium,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val active = blocks.getOrNull(activeIndex)
                    FilterChip(
                        selected = active?.bold == true,
                        onClick = {
                            val idx = activeIndex.coerceIn(0, blocks.lastIndex)
                            blocks = blocks.toMutableList().also { list ->
                                list[idx] = when (val b = list[idx]) {
                                    is DescriptionBlock.Paragraph -> b.copy(bold = !b.bold)
                                    is DescriptionBlock.ChecklistItem -> b.copy(bold = !b.bold)
                                }
                            }
                        },
                        label = { Text(stringResource(R.string.description_bold), fontWeight = FontWeight.Bold) },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        modifier = Modifier.testTag("description_toolbar_bold"),
                    )
                    FilterChip(
                        selected = active?.strike == true,
                        onClick = {
                            val idx = activeIndex.coerceIn(0, blocks.lastIndex)
                            blocks = blocks.toMutableList().also { list ->
                                list[idx] = when (val b = list[idx]) {
                                    is DescriptionBlock.Paragraph -> b.copy(strike = !b.strike)
                                    is DescriptionBlock.ChecklistItem -> b.copy(strike = !b.strike)
                                }
                            }
                        },
                        label = {
                            Text(
                                text = stringResource(R.string.description_strike),
                                textDecoration = TextDecoration.LineThrough,
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        modifier = Modifier.testTag("description_toolbar_strike"),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TextButton(
                        onClick = {
                            val insertAt = (activeIndex + 1).coerceIn(0, blocks.size)
                            blocks = blocks.toMutableList().also {
                                it.add(insertAt, DescriptionBlock.Paragraph(""))
                            }
                            activeIndex = insertAt
                        },
                        modifier = Modifier.testTag("description_add_paragraph"),
                    ) {
                        Text(stringResource(R.string.description_add_paragraph))
                    }
                    TextButton(
                        onClick = {
                            val insertAt = (activeIndex + 1).coerceIn(0, blocks.size)
                            blocks = blocks.toMutableList().also {
                                it.add(insertAt, DescriptionBlock.ChecklistItem("", checked = false))
                            }
                            activeIndex = insertAt
                        },
                        modifier = Modifier.testTag("description_add_checklist"),
                    ) {
                        Text(stringResource(R.string.description_add_checklist))
                    }
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    blocks.forEachIndexed { index, block ->
                        val textStyle = MaterialTheme.typography.bodyLarge.copy(
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = if (block.bold) FontWeight.Bold else FontWeight.Normal,
                            textDecoration = if (block.strike) TextDecoration.LineThrough else null,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (block is DescriptionBlock.ChecklistItem) {
                                Checkbox(
                                    checked = block.checked,
                                    onCheckedChange = { checked ->
                                        blocks = blocks.toMutableList().also { list ->
                                            val b = list[index]
                                            if (b is DescriptionBlock.ChecklistItem) {
                                                list[index] = b.copy(checked = checked)
                                            }
                                        }
                                    },
                                    modifier = Modifier.testTag("description_checkbox_$index"),
                                )
                            }
                            BasicTextField(
                                value = block.text,
                                onValueChange = { newText ->
                                    blocks = blocks.toMutableList().also { list ->
                                        list[index] = when (val b = list[index]) {
                                            is DescriptionBlock.Paragraph -> b.copy(text = newText)
                                            is DescriptionBlock.ChecklistItem -> b.copy(text = newText)
                                        }
                                    }
                                },
                                textStyle = textStyle,
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                decorationBox = { inner ->
                                    if (block.text.isEmpty()) {
                                        Text(
                                            text = stringResource(R.string.description_block_hint),
                                            style = textStyle.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                                        )
                                    }
                                    inner()
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .onFocusChanged { if (it.isFocused) activeIndex = index }
                                    .testTag("description_block_$index"),
                            )
                        }
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (isRecording) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = "● ${formatVoiceDuration(elapsedMs)}",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.testTag("description_recording_timer"),
                            )
                            Button(
                                onClick = { stopRecording() },
                                modifier = Modifier.testTag("description_voice_stop"),
                                shape = MaterialTheme.shapes.medium,
                            ) {
                                Text(stringResource(R.string.description_voice_stop))
                            }
                        }
                    } else {
                        if (!voicePath.isNullOrBlank()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                VoiceNotePlayer(
                                    relativePath = voicePath,
                                    durationMs = voiceDurationMs,
                                    voiceNoteStore = voiceStore,
                                    modifier = Modifier.weight(1f).testTag("description_voice_player"),
                                )
                                TextButton(
                                    onClick = { requestRecording() },
                                    modifier = Modifier.testTag("description_voice_rerecord"),
                                ) {
                                    Text(stringResource(R.string.description_voice_rerecord))
                                }
                                TextButton(
                                    onClick = {
                                        deleteUnsavedVoice()
                                        voicePath = null
                                        voiceDurationMs = null
                                    },
                                    modifier = Modifier.testTag("description_voice_delete"),
                                ) {
                                    Text(stringResource(R.string.description_voice_delete))
                                }
                            }
                        } else {
                            Button(
                                onClick = { requestRecording() },
                                modifier = Modifier.testTag("description_voice_record"),
                                shape = MaterialTheme.shapes.medium,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor = MaterialTheme.colorScheme.onSurface,
                                ),
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_mic),
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.description_voice_record))
                            }
                        }
                    }
                    if (recordError) {
                        Text(
                            text = stringResource(R.string.description_voice_error),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Button(
                        onClick = { handleDismiss() },
                        modifier = Modifier.weight(1f).testTag("description_cancel"),
                        shape = MaterialTheme.shapes.medium,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                        ),
                    ) {
                        Text(stringResource(R.string.cancel), style = MaterialTheme.typography.labelLarge)
                    }
                    Button(
                        onClick = {
                            if (isRecording) {
                                recorder.cancel()
                                isRecording = false
                                recordingFile = null
                            }
                            val cleaned = blocks.filter { it.text.isNotBlank() || it is DescriptionBlock.ChecklistItem }
                            if (initialVoicePath != null && initialVoicePath != voicePath) {
                                voiceStore.delete(initialVoicePath)
                            }
                            onSave(cleaned, voicePath, voiceDurationMs)
                        },
                        modifier = Modifier.weight(1f).testTag("description_save"),
                        shape = MaterialTheme.shapes.medium,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                    ) {
                        Text(stringResource(R.string.save), style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}
