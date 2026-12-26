package com.pomni.app.ui.description

import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue

import android.Manifest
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
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pomni.app.R
import com.pomni.app.data.DescriptionBlock
import com.pomni.app.data.VoiceNoteRecorder
import com.pomni.app.data.VoiceNoteStore
import com.pomni.app.ui.capitalizeFirstLetter
import com.pomni.app.ui.hasRecordAudioPermission
import com.pomni.app.ui.list.RecordingWaves
import com.pomni.app.ui.list.VoiceInputUiState
import com.pomni.app.ui.list.VoiceInputViewModel
import com.pomni.app.ui.openAppDetailsSettings
import kotlinx.coroutines.delay
import java.io.File


@Composable
fun DescriptionEditorDialog(
    initialBlocks: List<DescriptionBlock>,
    onDismiss: () -> Unit,
    onSave: (List<DescriptionBlock>) -> Unit,
    voiceViewModel: VoiceInputViewModel? = null,
) {
    val context = LocalContext.current
    val voiceStore = remember { VoiceNoteStore(context) }
    val recorder = remember { VoiceNoteRecorder(context) }
    val voiceState = voiceViewModel
        ?.let { vm -> vm.uiState.collectAsStateWithLifecycle().value }
        ?: VoiceInputUiState()
    var nextId by remember { mutableLongStateOf(1L) }
    var blocks by remember {
        val initial = initialBlocks.ifEmpty { listOf(DescriptionBlock.Paragraph("")) }
        val withTextLine = if (initial.any {
                it is DescriptionBlock.Paragraph || it is DescriptionBlock.ChecklistItem
            }
        ) {
            initial
        } else {
            // Описание только из голосовых: добавляем пустую строку, чтобы сразу был курсор для ввода.
            initial + DescriptionBlock.Paragraph("")
        }
        mutableStateOf(withTextLine.map { EditableBlock(nextId++, it) })
    }
    val initialVoicePaths = remember {
        initialBlocks.filterIsInstance<DescriptionBlock.VoiceNote>().map { it.relativePath }.toSet()
    }
    val initialFocusId = remember {
        blocks.firstOrNull {
            it.block is DescriptionBlock.Paragraph || it.block is DescriptionBlock.ChecklistItem
        }?.id
    }
    var activeId by remember { mutableStateOf(initialFocusId ?: blocks.first().id) }
    var pendingFocusId by remember { mutableStateOf<Long?>(initialFocusId) }
    val focusRequesters = remember { mutableMapOf<Long, FocusRequester>() }
    val textSelections = remember { mutableStateMapOf<Long, TextRange>() }
    val textLayouts = remember { mutableMapOf<Long, TextLayoutResult>() }

    var isRecording by remember { mutableStateOf(false) }
    var recordingFile by remember { mutableStateOf<File?>(null) }
    var recordStartedAt by remember { mutableLongStateOf(0L) }
    var elapsedMs by remember { mutableLongStateOf(0L) }
    var recordError by remember { mutableStateOf(false) }
    var permissionDenied by remember { mutableStateOf(false) }
    var deletionTargetId by remember { mutableStateOf<Long?>(null) }
    var deletionSourceId by remember { mutableStateOf<Long?>(null) }
    var deletionTick by remember { mutableIntStateOf(0) }
    var speechError by remember { mutableStateOf<String?>(null) }
    val speechRecognizing = voiceState.isRecognizing


    fun focusTextBlock(id: Long) {
        val text = blocks.firstOrNull { it.id == id }?.block?.text.orEmpty()
        textSelections[id] = TextRange(text.length)
        activeId = id
        pendingFocusId = id
        focusRequesters[id]?.requestFocus()
    }

    /** Ручная обработка Backspace: работает одинаково для текста, пустых строк и переноса через строки. */
    fun deleteBackwardFrom(id: Long): Boolean {
        val currentText = blocks.firstOrNull { it.id == id }?.block?.text.orEmpty()
        val selection = textSelections[id] ?: TextRange(currentText.length)
        val wasEmptyLine = currentText.isEmpty() && selection.collapsed && selection.start == 0
        val result = deleteBackwardInBlocks(blocks, id, selection.start, selection.end) ?: return false
        blocks = result.blocks
        textSelections[id] = TextRange(result.selection)
        activeId = result.blockId
        if (wasEmptyLine) {
            val sourceIndex = result.blocks.indexOfFirst { it.id == id }
            val isText: (EditableBlock) -> Boolean = {
                it.block is DescriptionBlock.Paragraph || it.block is DescriptionBlock.ChecklistItem
            }
            deletionTargetId = result.blocks
                .subList(0, sourceIndex.coerceIn(0, result.blocks.size))
                .lastOrNull(isText)
                ?.id
            deletionSourceId = id
            deletionTick++
        }
        return true
    }

    fun currentVoicePaths(): Set<String> =
        blocks.mapNotNull { (it.block as? DescriptionBlock.VoiceNote)?.relativePath }.toSet()

    fun insertAfterActive(newBlock: DescriptionBlock): Long {
        val (updated, newId) = insertBlockAfterActive(blocks, activeId, newBlock, nextId++)
        blocks = updated
        activeId = newId
        pendingFocusId = newId
        return newId
    }

    fun addVoiceAfterActive(note: DescriptionBlock.VoiceNote) {
        val result = insertVoiceAfterActive(blocks, activeId, note, nextId)
        blocks = result.blocks
        nextId = result.nextId
        focusTextBlock(result.focusBlockId)
    }

    fun insertParagraphBeforeVoice(voiceId: Long, text: String = "") {
        val index = blocks.indexOfFirst { it.id == voiceId }
        if (index < 0) return
        val newId = nextId++
        val paragraph = EditableBlock(newId, DescriptionBlock.Paragraph(text))
        blocks = blocks.toMutableList().also { it.add(index, paragraph) }
        textSelections[newId] = TextRange(text.length)
        activeId = newId
        pendingFocusId = newId
    }

    fun focusVoiceStart(id: Long) {
        activeId = id
        pendingFocusId = id
        focusRequesters[id]?.requestFocus()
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

    /** Вставляет распознанный голосом текст в активный текстовый блок (или создаёт абзац). */
    fun appendSpeechText(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        val targetId = textTargetId()
        if (targetId == null) {
            val newId = nextId++
            blocks = blocks + EditableBlock(newId, DescriptionBlock.Paragraph(trimmed))
            textSelections[newId] = TextRange(trimmed.length)
            activeId = newId
            pendingFocusId = newId
            return
        }
        val target = blocks.firstOrNull { it.id == targetId } ?: return
        val currentText = target.block.text
        val selection = textSelections[targetId]
        val start = (selection?.min ?: currentText.length).coerceIn(0, currentText.length)
        val end = (selection?.max ?: currentText.length).coerceIn(0, currentText.length)
        val insertion = when {
            currentText.isBlank() -> capitalizeFirstLetter(trimmed)
            start == 0 -> "$trimmed "
            else -> {
                val needsSpaceBefore = start > 0 && !currentText[start - 1].isWhitespace()
                val needsSpaceAfter = end < currentText.length && !currentText[end].isWhitespace()
                (if (needsSpaceBefore) " " else "") + trimmed + (if (needsSpaceAfter) " " else "")
            }
        }
        val updatedText = currentText.replaceRange(start, end, insertion)
        blocks = blocks.map {
            if (it.id != targetId) {
                it
            } else {
                val updated = when (val b = it.block) {
                    is DescriptionBlock.Paragraph -> b.copy(text = updatedText)
                    is DescriptionBlock.ChecklistItem -> b.copy(text = updatedText)
                    is DescriptionBlock.VoiceNote -> b
                }
                it.copy(block = updated)
            }
        }
        textSelections[targetId] = TextRange(start + insertion.length)
        activeId = targetId
        pendingFocusId = targetId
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
        if (granted) {
            permissionDenied = false
            startRecording()
        } else {
            permissionDenied = true
            recordError = false
        }
    }

    val requestRecording: () -> Unit = {
        if (hasRecordAudioPermission(context)) {
            permissionDenied = false
            startRecording()
        } else {
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val speechPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            speechError = null
            voiceViewModel?.recognize()
        } else {
            speechError = context.getString(R.string.speech_error_permission)
        }
    }

    val requestSpeechInput: () -> Unit = {
        val vm = voiceViewModel
        if (vm != null) {
            if (vm.uiState.value.isRecognizing) {
                vm.cancelRecognition()
            } else {
                speechError = null
                if (hasRecordAudioPermission(context)) {
                    vm.recognize()
                } else {
                    speechPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            }
        }
    }

    LaunchedEffect(voiceState.resultText) {
        val vm = voiceViewModel ?: return@LaunchedEffect
        val text = voiceState.resultText ?: return@LaunchedEffect
        vm.consumeResult()
        appendSpeechText(text)
    }
    LaunchedEffect(voiceState.hasError) {
        val vm = voiceViewModel ?: return@LaunchedEffect
        if (voiceState.hasError) {
            val code = voiceState.errorCode
            val offline = voiceState.offlinePackagesRequired
            vm.consumeError()
            speechError = context.getString(
                when {
                    code == android.speech.SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                        R.string.speech_error_permission
                    offline -> R.string.speech_offline_message
                    else -> R.string.speech_error_generic
                },
            )
        }
    }
    DisposableEffect(voiceViewModel) {
        onDispose { voiceViewModel?.cancelRecognition() }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && hasRecordAudioPermission(context)) {
                permissionDenied = false
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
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
        // Не сбрасываем pendingFocusId до кадра: иначе ключ эффекта меняется,
        // эффект отменяется и фокус не успевает перейти на новую строку.
        withFrameNanos { }
        focusRequesters[id]?.requestFocus()
        pendingFocusId = null
    }

    // После отпускания Backspace на пустой строке убираем эту строку и переносим
    // фокус на строку выше, чтобы курсор оказался в конце только что удалённого текста.
    // Эффект привязан только к deletionTick: при повторном Backspace таймер перезапускается,
    // а если строки выше не осталось (deletionTargetId == null) — просто возвращаем курсор.
    LaunchedEffect(deletionTick) {
        val sourceId = deletionSourceId ?: return@LaunchedEffect
        val targetId = deletionTargetId
        delay(350)
        // Состояние удаления могли сбросить (пользователь начал печатать или перешёл в другое поле).
        if (deletionSourceId != sourceId) return@LaunchedEffect
        val isText: (EditableBlock) -> Boolean = {
            it.block is DescriptionBlock.Paragraph || it.block is DescriptionBlock.ChecklistItem
        }
        val sourceBlock = blocks.firstOrNull { it.id == sourceId }
        val sourceStillEmpty = sourceBlock != null && isText(sourceBlock) && sourceBlock.block.text.isEmpty()
        val focusStillOnSource = activeId == sourceId
        val target = targetId?.let { id -> blocks.firstOrNull { it.id == id && isText(it) } }
        when {
            sourceStillEmpty && target != null && focusStillOnSource -> {
                blocks = blocks.filterNot { it.id == sourceId }
                deletionTargetId = null
                deletionSourceId = null
                focusTextBlock(target.id)
            }
            sourceStillEmpty && focusStillOnSource -> {
                // Текстовой строки выше не осталось: пустую строку оставляем и показываем её курсор.
                deletionTargetId = null
                deletionSourceId = null
                focusTextBlock(sourceId)
            }
            else -> {
                // Не удаляем строку и не забираем фокус: пользователь уже редактирует в другом месте.
                deletionTargetId = null
                deletionSourceId = null
            }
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
                speechError?.let { message ->
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("description_speech_error"),
                    )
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
                            // Нижний отступ резервирует место под кнопку микрофона в углу:
                            // текст заканчивается выше неё и не перекрывает иконку.
                            .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 76.dp)
                            .testTag("description_editor_field"),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        blocks.forEachIndexed { index, item ->
                            key(item.id) {
                                val block = item.block
                                when (block) {
                                    is DescriptionBlock.VoiceNote -> {
                                        val startFocusRequester = focusRequesters.getOrPut(item.id) { FocusRequester() }
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { focusVoiceStart(item.id) }
                                                .padding(vertical = 2.dp)
                                                .testTag("description_voice_block_${item.id}"),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            BasicTextField(
                                                value = TextFieldValue("", selection = TextRange(0)),
                                                onValueChange = { newValue ->
                                                    if (newValue.text.isNotEmpty()) {
                                                        insertParagraphBeforeVoice(
                                                            item.id,
                                                            newValue.text.replace('\n', ' '),
                                                        )
                                                    }
                                                },
                                                singleLine = true,
                                                textStyle = MaterialTheme.typography.bodyLarge.copy(
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                ),
                                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                                                keyboardActions = KeyboardActions(
                                                    onNext = { insertParagraphBeforeVoice(item.id) },
                                                ),
                                                modifier = Modifier
                                                    .width(16.dp)
                                                    .focusRequester(startFocusRequester)
                                                    .onFocusChanged { if (it.isFocused) activeId = item.id }
                                                    .onPreviewKeyEvent { event ->
                                                        if (event.type != KeyEventType.KeyDown) {
                                                            false
                                                        } else if (event.key == Key.Enter || event.key == Key.NumPadEnter) {
                                                            insertParagraphBeforeVoice(item.id)
                                                            true
                                                        } else if (event.key == Key.Backspace) {
                                                            val voiceIndex = blocks.indexOfFirst { it.id == item.id }
                                                            val immediatePrevious = blocks.getOrNull(voiceIndex - 1)
                                                            if (immediatePrevious != null &&
                                                                immediatePrevious.block is DescriptionBlock.Paragraph &&
                                                                immediatePrevious.block.text.isEmpty()
                                                            ) {
                                                                // Пустую строку над ГС убираем целиком: запись сдвигается
                                                                // на строку выше, курсор остаётся на её начале.
                                                                blocks = blocks.filterNot { it.id == immediatePrevious.id }
                                                                activeId = item.id
                                                                pendingFocusId = item.id
                                                            } else {
                                                                val isTextBlock: (EditableBlock) -> Boolean = {
                                                                    it.block is DescriptionBlock.Paragraph ||
                                                                        it.block is DescriptionBlock.ChecklistItem
                                                                }
                                                                val previousText = if (voiceIndex > 0) {
                                                                    blocks.subList(0, voiceIndex).lastOrNull(isTextBlock)
                                                                } else {
                                                                    null
                                                                }
                                                                if (previousText != null) {
                                                                    // Курсор перед ГС: переходим в конец текста выше и
                                                                    // сразу удаляем последний символ, как на границе строк.
                                                                    focusTextBlock(previousText.id)
                                                                    deleteBackwardFrom(previousText.id)
                                                                }
                                                            }
                                                            true
                                                        } else if (event.key == Key.DirectionUp ||
                                                            event.key == Key.DirectionDown
                                                        ) {
                                                            val voiceIndex = blocks.indexOfFirst { it.id == item.id }
                                                            val isTextBlock: (EditableBlock) -> Boolean = {
                                                                it.block is DescriptionBlock.Paragraph ||
                                                                    it.block is DescriptionBlock.ChecklistItem
                                                            }
                                                            val target = if (event.key == Key.DirectionUp) {
                                                                if (voiceIndex > 0) {
                                                                    blocks.subList(0, voiceIndex).lastOrNull(isTextBlock)
                                                                } else {
                                                                    null
                                                                }
                                                            } else {
                                                                blocks.drop(voiceIndex + 1).firstOrNull(isTextBlock)
                                                            }
                                                            if (target != null) {
                                                                focusTextBlock(target.id)
                                                                true
                                                            } else if (event.key == Key.DirectionUp &&
                                                                voiceIndex > 0 &&
                                                                blocks[voiceIndex - 1].block is DescriptionBlock.VoiceNote
                                                            ) {
                                                                focusVoiceStart(blocks[voiceIndex - 1].id)
                                                                true
                                                            } else {
                                                                false
                                                            }
                                                        } else {
                                                            false
                                                        }
                                                    }
                                                    .testTag("description_voice_cursor_${item.id}"),
                                            )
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
                                        val caretColor = MaterialTheme.colorScheme.primary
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
                                                        if (deletionSourceId == item.id && newValue.text.isNotEmpty()) {
                                                            deletionTargetId = null
                                                            deletionSourceId = null
                                                        }
                                                        var newText = newValue.text.replace('\n', ' ')
                                                        if (block.text.isEmpty() && newText.isNotEmpty()) {
                                                            newText = capitalizeFirstLetter(newText)
                                                        }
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
                                                    // Многострочный перенос внутри абзаца: длинный текст
                                                    // (в том числе из голоса) переносится по словам,
                                                    // а Enter по-прежнему создаёт новый блок.
                                                    singleLine = false,
                                                    textStyle = textStyle,
                                                    cursorBrush = if (deletionSourceId == item.id) {
                                                        SolidColor(Color.Transparent)
                                                    } else {
                                                        SolidColor(caretColor)
                                                    },
                                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                                                    keyboardActions = KeyboardActions(onNext = { onEnterFrom(item) }),
                                                    onTextLayout = { textLayouts[item.id] = it },
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .focusRequester(focusRequester)
                                                        .onFocusChanged { focusState ->
                                                            if (focusState.isFocused) {
                                                                if (activeId != item.id &&
                                                                    deletionSourceId != null &&
                                                                    item.id != deletionSourceId
                                                                ) {
                                                                    deletionTargetId = null
                                                                    deletionSourceId = null
                                                                }
                                                                activeId = item.id
                                                            }
                                                        }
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
                                                                } else if (event.key == Key.DirectionUp && currentIndex > 0) {
                                                                    val previous = blocks.getOrNull(currentIndex - 1)
                                                                    if (previous != null &&
                                                                        previous.block is DescriptionBlock.VoiceNote
                                                                    ) {
                                                                        focusVoiceStart(previous.id)
                                                                        true
                                                                    } else {
                                                                        false
                                                                    }
                                                                } else {
                                                                    false
                                                                }
                                                            } else if (event.key == Key.Backspace) {
                                                                val liveText = blocks.firstOrNull { it.id == item.id }
                                                                    ?.block?.text.orEmpty()
                                                                val selection = textSelections[item.id]
                                                                    ?: TextRange(liveText.length)
                                                                if (selection.collapsed && selection.start == 0) {
                                                                    if (deleteBackwardFrom(item.id)) {
                                                                        true
                                                                    } else {
                                                                        val currentIndex = blocks.indexOfFirst { it.id == item.id }
                                                                        val next = blocks.getOrNull(currentIndex + 1)
                                                                        if (liveText.isEmpty() &&
                                                                            next?.block is DescriptionBlock.VoiceNote
                                                                        ) {
                                                                            // Пустая строка над голосовым: убираем её,
                                                                            // голосовое поднимается, курсор — в его начало.
                                                                            blocks = blocks.filterNot { it.id == item.id }
                                                                            focusVoiceStart(next.id)
                                                                            true
                                                                        } else {
                                                                            false
                                                                        }
                                                                    }
                                                                } else {
                                                                    // Внутри строки и для выделения — штатное удаление
                                                                    // BasicTextField (с повтором при удержании).
                                                                    false
                                                                }
                                                            } else {
                                                                false
                                                            }
                                                        }
                                                        .padding(vertical = 8.dp)
                                                        .drawWithContent {
                                                            drawContent()
                                                            if (deletionTargetId == item.id) {
                                                                val layout = textLayouts[item.id]
                                                                if (layout != null) {
                                                                    val offset = block.text.length
                                                                        .coerceIn(0, layout.layoutInput.text.length)
                                                                    val caret = layout.getCursorRect(offset)
                                                                    drawRect(
                                                                        color = caretColor,
                                                                        topLeft = Offset(caret.left, caret.top),
                                                                        size = Size(2.dp.toPx(), caret.height),
                                                                    )
                                                                }
                                                            }
                                                        }
                                                        .testTag("description_block_$index"),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (voiceViewModel != null) {
                        val micDescription = stringResource(R.string.mic_content_description)
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(end = 10.dp, bottom = 8.dp)
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(
                                    if (speechRecognizing) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        MaterialTheme.colorScheme.primary
                                    },
                                )
                                .clickable(onClick = requestSpeechInput)
                                .semantics { contentDescription = micDescription }
                                .testTag("description_voice_input"),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (speechRecognizing) {
                                RecordingWaves(color = MaterialTheme.colorScheme.onError)
                            } else {
                                Icon(
                                    painter = painterResource(R.drawable.ic_mic),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(22.dp),
                                )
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
                    if (permissionDenied) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.microphone_permission_title),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("description_voice_permission_error"),
                            )
                            TextButton(
                                onClick = { openAppDetailsSettings(context) },
                                modifier = Modifier.testTag("description_voice_settings"),
                            ) {
                                Text(stringResource(R.string.microphone_settings))
                            }
                        }
                    } else if (recordError) {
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
