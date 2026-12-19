package com.pomni.app.ui.description
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.TextRange
import androidx.compose.runtime.mutableStateMapOf

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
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

private data class EditableBlock(val id: Long, val block: DescriptionBlock)

@Composable
fun DescriptionEditorDialog(
    initialBlocks: List<DescriptionBlock>,
    onDismiss: () -> Unit,
    onSave: (List<DescriptionBlock>) -> Unit,
) {
    val context = LocalContext.current
    val voiceStore = remember { VoiceNoteStore(context) }
    val recorder = remember { VoiceNoteRecorder(context) }
    var nextId by remember { mutableLongStateOf(1L) }
    var blocks by remember {
        val initial = initialBlocks.ifEmpty { listOf(DescriptionBlock.Paragraph("")) }
        mutableStateOf(initial.map { EditableBlock(nextId++, it) })
    }
    val initialVoicePaths = remember {
        initialBlocks.filterIsInstance<DescriptionBlock.VoiceNote>().map { it.relativePath }.toSet()
    }
    var activeId by remember { mutableStateOf(blocks.first().id) }
    var pendingFocusId by remember { mutableStateOf<Long?>(null) }
    val focusRequesters = remember { mutableMapOf<Long, FocusRequester>() }
    val textSelections = remember { mutableStateMapOf<Long, TextRange>() }

    fun focusTextBlock(id: Long) {
        val text = blocks.firstOrNull { it.id == id }?.block?.text.orEmpty()
        textSelections[id] = TextRange(text.length)
        activeId = id
        pendingFocusId = id
        focusRequesters[id]?.requestFocus()
    }
    var isRecording by remember { mutableStateOf(false) }
    var recordingFile by remember { mutableStateOf<File?>(null) }
    var recordStartedAt by remember { mutableLongStateOf(0L) }
    var elapsedMs by remember { mutableLongStateOf(0L) }
    var recordError by remember { mutableStateOf(false) }

    fun currentVoicePaths(): Set<String> =
        blocks.mapNotNull { (it.block as? DescriptionBlock.VoiceNote)?.relativePath }.toSet()

    fun insertAfterActive(newBlock: DescriptionBlock): Long {
        val activeIndex = blocks.indexOfFirst { it.id == activeId }
        var insertAt = if (activeIndex >= 0) activeIndex + 1 else blocks.size
        // При переходе на новую строку «проскакиваем» голосовые блоки, чтобы новая
        // строка появлялась после них, а не разрывала текст перед голосовым.
        while (insertAt < blocks.size && blocks[insertAt].block is DescriptionBlock.VoiceNote) {
            insertAt++
        }
        val editable = EditableBlock(nextId++, newBlock)
        blocks = blocks.toMutableList().also { it.add(insertAt, editable) }
        activeId = editable.id
        pendingFocusId = editable.id
        return editable.id
    }

    fun addVoiceAfterActive(note: DescriptionBlock.VoiceNote) {
        val activeIndex = blocks.indexOfFirst { it.id == activeId }
        var insertAt = if (activeIndex >= 0) activeIndex + 1 else blocks.size
        while (insertAt < blocks.size && blocks[insertAt].block is DescriptionBlock.VoiceNote) {
            insertAt++
        }
        val editable = EditableBlock(nextId++, note)
        blocks = blocks.toMutableList().also { it.add(insertAt, editable) }
        val isText: (EditableBlock) -> Boolean = {
            it.block is DescriptionBlock.Paragraph || it.block is DescriptionBlock.ChecklistItem
        }
        // Курсор переходит на строку ниже голосового (существующую или новую),
        // чтобы можно было сразу продолжать текст и применять стили.
        val nextBlock = blocks.getOrNull(insertAt + 1)
        if (nextBlock != null && isText(nextBlock)) {
            activeId = nextBlock.id
            pendingFocusId = nextBlock.id
        } else {
            val paragraph = EditableBlock(nextId++, DescriptionBlock.Paragraph(""))
            blocks = blocks.toMutableList().also { it.add(insertAt + 1, paragraph) }
            activeId = paragraph.id
            pendingFocusId = paragraph.id
        }
    }

    fun textTargetId(): Long? {
        val index = blocks.indexOfFirst { it.id == activeId }
        fun isText(block: DescriptionBlock) =
            block is DescriptionBlock.Paragraph || block is DescriptionBlock.ChecklistItem
        if (index < 0) return blocks.firstOrNull { isText(it.block) }?.id
        if (isText(blocks[index].block)) return blocks[index].id
        val before = blocks.subList(0, index).lastOrNull { isText(it.block) }
        val after = blocks.drop(index + 1).firstOrNull { isText(it.block) }
        return (before ?: after)?.id
    }

    fun onEnterFrom(item: EditableBlock) {
        val next = when (item.block) {
            is DescriptionBlock.ChecklistItem -> DescriptionBlock.ChecklistItem("", checked = false)
            is DescriptionBlock.VoiceNote -> DescriptionBlock.Paragraph("")
            is DescriptionBlock.Paragraph -> DescriptionBlock.Paragraph("")
        }
        activeId = item.id
        insertAfterActive(next)
    }

    fun handleDismiss() {
        recorder.cancel()
        (currentVoicePaths() - initialVoicePaths).forEach(voiceStore::delete)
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
            addVoiceAfterActive(DescriptionBlock.VoiceNote(newPath, duration))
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

    LaunchedEffect(pendingFocusId) {
        val id = pendingFocusId ?: return@LaunchedEffect
        pendingFocusId = null
        focusRequesters[id]?.requestFocus()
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
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val targetTextId = textTargetId()
                    val activeTextBlock = blocks.firstOrNull { it.id == targetTextId }?.block
                            as? DescriptionBlock.Paragraph
                        ?: blocks.firstOrNull { it.id == targetTextId }?.block as? DescriptionBlock.ChecklistItem
                    FilterChip(
                        selected = activeTextBlock?.bold == true,
                        onClick = {
                            val targetId = textTargetId() ?: return@FilterChip
                            blocks = blocks.map { item ->
                                if (item.id == targetId) {
                                    val toggled = when (val b = item.block) {
                                        is DescriptionBlock.Paragraph -> b.copy(bold = !b.bold)
                                        is DescriptionBlock.ChecklistItem -> b.copy(bold = !b.bold)
                                        is DescriptionBlock.VoiceNote -> b
                                    }
                                    item.copy(block = toggled)
                                } else {
                                    item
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
                        selected = activeTextBlock?.strike == true,
                        onClick = {
                            val targetId = textTargetId() ?: return@FilterChip
                            blocks = blocks.map { item ->
                                if (item.id == targetId) {
                                    val toggled = when (val b = item.block) {
                                        is DescriptionBlock.Paragraph -> b.copy(strike = !b.strike)
                                        is DescriptionBlock.ChecklistItem -> b.copy(strike = !b.strike)
                                        is DescriptionBlock.VoiceNote -> b
                                    }
                                    item.copy(block = toggled)
                                } else {
                                    item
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
                    TextButton(
                        onClick = {
                            insertAfterActive(DescriptionBlock.Paragraph(""))
                        },
                        modifier = Modifier.testTag("description_add_paragraph"),
                    ) {
                        Text(stringResource(R.string.description_add_paragraph))
                    }
                    TextButton(
                        onClick = {
                            val current = blocks.firstOrNull { it.id == activeId }
                            when (val block = current?.block) {
                                is DescriptionBlock.Paragraph -> {
                                    blocks = blocks.map {
                                        if (it.id == activeId) {
                                            it.copy(
                                                block = DescriptionBlock.ChecklistItem(
                                                    text = block.text,
                                                    checked = false,
                                                    bold = block.bold,
                                                    strike = block.strike,
                                                ),
                                            )
                                        } else {
                                            it
                                        }
                                    }
                                }
                                is DescriptionBlock.ChecklistItem -> {
                                    blocks = blocks.map {
                                        if (it.id == activeId) {
                                            it.copy(
                                                block = DescriptionBlock.Paragraph(
                                                    text = block.text,
                                                    bold = block.bold,
                                                    strike = block.strike,
                                                ),
                                            )
                                        } else {
                                            it
                                        }
                                    }
                                }
                                is DescriptionBlock.VoiceNote, null -> {
                                    insertAfterActive(DescriptionBlock.ChecklistItem("", checked = false))
                                }
                            }
                        },
                        modifier = Modifier.testTag("description_add_checklist"),
                    ) {
                        Text(stringResource(R.string.description_add_checklist))
                    }
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(
                            MaterialTheme.colorScheme.surfaceVariant,
                            MaterialTheme.shapes.medium,
                        ),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                            .testTag("description_editor_field"),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        blocks.forEachIndexed { index, item ->
                            key(item.id) {
                                val block = item.block
                                when (block) {
                                    is DescriptionBlock.VoiceNote -> {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { activeId = item.id }
                                                .padding(vertical = 2.dp)
                                                .testTag("description_voice_block_${item.id}"),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            VoiceNotePlayer(
                                                relativePath = block.relativePath,
                                                durationMs = block.durationMs,
                                                voiceNoteStore = voiceStore,
                                                modifier = Modifier.weight(1f),
                                            )
                                            BasicTextField(
                                                value = block.title,
                                                onValueChange = { newTitle ->
                                                    blocks = blocks.map {
                                                        if (it.id == item.id && it.block is DescriptionBlock.VoiceNote) {
                                                            it.copy(
                                                                block = (it.block as DescriptionBlock.VoiceNote).copy(
                                                                    title = newTitle.replace('\n', ' '),
                                                                ),
                                                            )
                                                        } else {
                                                            it
                                                        }
                                                    }
                                                },
                                                singleLine = true,
                                                textStyle = MaterialTheme.typography.bodyMedium.copy(
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                ),
                                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                                decorationBox = { inner ->
                                                    if (block.title.isEmpty()) {
                                                        Text(
                                                            text = stringResource(R.string.description_voice_title_hint),
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        )
                                                    }
                                                    inner()
                                                },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .onFocusChanged { if (it.isFocused) activeId = item.id }
                                                    .padding(vertical = 4.dp)
                                                    .testTag("description_voice_title_${item.id}"),
                                            )
                                            TextButton(
                                                onClick = {
                                                    val removeIndex = blocks.indexOfFirst { it.id == item.id }
                                                    val remaining = blocks.filterNot { it.id == item.id }
                                                    blocks = remaining
                                                    val previousText = remaining.subList(0, removeIndex.coerceIn(0, remaining.size))
                                                        .lastOrNull {
                                                            it.block is DescriptionBlock.Paragraph ||
                                                                it.block is DescriptionBlock.ChecklistItem
                                                        }
                                                    val nextText = remaining.drop(removeIndex.coerceIn(0, remaining.size))
                                                        .firstOrNull {
                                                            it.block is DescriptionBlock.Paragraph ||
                                                                it.block is DescriptionBlock.ChecklistItem
                                                        }
                                                    val target = previousText ?: nextText
                                                    if (target != null) {
                                                        focusTextBlock(target.id)
                                                    } else {
                                                        activeId = remaining.firstOrNull()?.id ?: 0L
                                                    }
                                                },
                                                modifier = Modifier.testTag("description_voice_delete_${item.id}"),
                                            ) {
                                                Text(stringResource(R.string.description_voice_delete))
                                            }
                                        }
                                    }
                                    is DescriptionBlock.Paragraph, is DescriptionBlock.ChecklistItem -> {
                                        val textStyle = MaterialTheme.typography.bodyLarge.copy(
                                            color = MaterialTheme.colorScheme.onSurface,
                                            fontWeight = if (block.bold) FontWeight.Bold else FontWeight.Normal,
                                            textDecoration = if (block.strike) TextDecoration.LineThrough else null,
                                        )
                                        val focusRequester = focusRequesters.getOrPut(item.id) { FocusRequester() }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                                        ) {
                                            if (block is DescriptionBlock.ChecklistItem) {
                                                key("checkbox-${item.id}") {
                                                Checkbox(
                                                    checked = block.checked,
                                                    onCheckedChange = { checked ->
                                                        blocks = blocks.map {
                                                            if (it.id == item.id && it.block is DescriptionBlock.ChecklistItem) {
                                                                it.copy(
                                                                    block = (it.block as DescriptionBlock.ChecklistItem).copy(checked = checked),
                                                                )
                                                            } else {
                                                                it
                                                            }
                                                        }
                                                    },
                                                    modifier = Modifier.testTag("description_checkbox_$index"),
                                                )
                                                }
                                            }
                                            key("field-${item.id}") {
                                            BasicTextField(
                                                value = TextFieldValue(
                                                    text = block.text,
                                                    selection = textSelections[item.id] ?: TextRange(block.text.length),
                                                ),
                                                onValueChange = { newValue ->
                                                    textSelections[item.id] = newValue.selection
                                                    val newText = newValue.text.replace('\n', ' ')
                                                    if (newText != block.text) {
                                                        blocks = blocks.map {
                                                            if (it.id == item.id) {
                                                                val updated = when (val b = it.block) {
                                                                    is DescriptionBlock.Paragraph -> b.copy(text = newText)
                                                                    is DescriptionBlock.ChecklistItem -> b.copy(text = newText)
                                                                    is DescriptionBlock.VoiceNote -> b
                                                                }
                                                                it.copy(block = updated)
                                                            } else {
                                                                it
                                                            }
                                                        }
                                                    }
                                                },
                                                singleLine = true,
                                                textStyle = textStyle,
                                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                                                keyboardActions = KeyboardActions(onNext = { onEnterFrom(item) }),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .focusRequester(focusRequester)
                                                    .onFocusChanged { if (it.isFocused) activeId = item.id }
                                                    .onPreviewKeyEvent { event ->
                                                        if (event.type != KeyEventType.KeyDown) {
                                                            false
                                                        } else if (event.key == Key.Enter || event.key == Key.NumPadEnter) {
                                                            onEnterFrom(item)
                                                            true
                                                        } else if (event.key == Key.DirectionDown ||
                                                            event.key == Key.DirectionUp
                                                        ) {
                                                            val currentIndex = blocks.indexOfFirst { it.id == item.id }
                                                            val isText: (EditableBlock) -> Boolean = {
                                                                it.block is DescriptionBlock.Paragraph ||
                                                                    it.block is DescriptionBlock.ChecklistItem
                                                            }
                                                            val target = if (event.key == Key.DirectionDown) {
                                                                blocks.drop(currentIndex + 1).firstOrNull(isText)
                                                            } else {
                                                                blocks.subList(0, currentIndex.coerceAtLeast(0))
                                                                    .lastOrNull(isText)
                                                            }
                                                            if (target != null) {
                                                                focusTextBlock(target.id)
                                                                true
                                                            } else {
                                                                false
                                                            }
                                                        } else if (event.key == Key.Backspace && block.text.isEmpty()) {
                                                            val currentIndex = blocks.indexOfFirst { it.id == item.id }
                                                            val immediatePrevious = blocks.getOrNull(currentIndex - 1)
                                                            val immediateIsText = immediatePrevious != null &&
                                                                (immediatePrevious.block is DescriptionBlock.Paragraph ||
                                                                    immediatePrevious.block is DescriptionBlock.ChecklistItem)
                                                            if (immediateIsText) {
                                                                // Сливаем с предыдущей строкой в этом же поле, не меняя фокус:
                                                                // удерживаемый Backspace продолжает стирать текст выше.
                                                                val previousBlock = immediatePrevious.block
                                                                blocks = blocks
                                                                    .filterNot { it.id == immediatePrevious.id }
                                                                    .map { editable ->
                                                                        if (editable.id == item.id) {
                                                                            editable.copy(block = previousBlock)
                                                                        } else {
                                                                            editable
                                                                        }
                                                                    }
                                                                textSelections[item.id] = TextRange(previousBlock.text.length)
                                                                activeId = item.id
                                                                true
                                                            } else {
                                                                val previousText = blocks.subList(0, currentIndex.coerceAtLeast(0))
                                                                    .lastOrNull {
                                                                        it.block is DescriptionBlock.Paragraph ||
                                                                            it.block is DescriptionBlock.ChecklistItem
                                                                    }
                                                                if (previousText != null) {
                                                                    blocks = blocks.filterNot { it.id == item.id }
                                                                    focusTextBlock(previousText.id)
                                                                    true
                                                                } else {
                                                                    false
                                                                }
                                                            }
                                                        } else {
                                                            false
                                                        }
                                                    }
                                                    .padding(vertical = 8.dp)
                                                    .testTag("description_block_$index"),
                                            )
                                            }
                                        }
                                    }
                                }
                            }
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
                            val currentPaths = currentVoicePaths()
                            (initialVoicePaths - currentPaths).forEach(voiceStore::delete)
                            val cleaned = blocks.map { it.block }.filter {
                                it is DescriptionBlock.VoiceNote || it.text.isNotBlank() || it is DescriptionBlock.ChecklistItem
                            }
                            onSave(cleaned)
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
