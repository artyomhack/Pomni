package com.pomni.app.ui.edit

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pomni.app.data.DescriptionBlock
import com.pomni.app.data.AppSettings
import com.pomni.app.data.DescriptionCodec
import com.pomni.app.data.MAX_COMPLETION_PHOTOS
import com.pomni.app.data.decodeReminderDescription
import com.pomni.app.data.descriptionNotes
import com.pomni.app.data.normalizeCompletionPhotoPaths
import com.pomni.app.data.setDescriptionNotes
import com.pomni.app.data.ReminderRepository
import com.pomni.app.data.db.Recurrence
import com.pomni.app.data.db.Reminder
import com.pomni.app.data.db.Urgency
import com.pomni.app.data.db.resolvedCompletionPhotoPaths
import com.pomni.app.data.db.resolvedTopicIds
import com.pomni.app.ui.capitalizeFirstLetter
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.DayOfWeek
import java.time.Instant

class ReminderEditViewModel(
    private val repository: ReminderRepository,
    private val clock: Clock,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ReminderEditUiState())
    val uiState: StateFlow<ReminderEditUiState> = _uiState.asStateFlow()

    private var loadedReminder: Reminder? = null
    private var loadedDueAtUtc: Long? = null
    private var allowPastDue = false
    private var initialSnapshot: EditSnapshot? = null

    private data class EditSnapshot(
        val text: String,
        val dueAtUtc: Long?,
        val urgency: Urgency,
        val recurrence: Recurrence,
        val repeatDays: Set<DayOfWeek>,
        val topicIds: Set<Long>,
        val requirePhotoConfirmation: Boolean,
        val alarmEnabled: Boolean,
        val advanceReminderMinutes: List<Int>?,
        val description: List<DescriptionBlock>,
        val completionPhotos: List<String>,
        val completionComment: String,
        val returnToActive: Boolean,
    )

    private fun snapshotOf(state: ReminderEditUiState): EditSnapshot = EditSnapshot(
        text = state.text,
        dueAtUtc = state.dueAtUtc,
        urgency = state.urgency,
        recurrence = state.recurrence,
        repeatDays = state.repeatDays,
        topicIds = state.topicIds,
        requirePhotoConfirmation = state.requirePhotoConfirmation,
        alarmEnabled = state.alarmEnabled,
        advanceReminderMinutes = state.advanceReminderMinutes,
        description = state.description,
        completionPhotos = state.completionPhotos,
        completionComment = state.completionComment,
        returnToActive = state.returnToActive,
    )

    /** Есть ли в форме несохранённые изменения относительно открытого состояния. */
    fun hasUnsavedChanges(): Boolean {
        val initial = initialSnapshot ?: return false
        return initial != snapshotOf(_uiState.value)
    }

    private fun isReturnToActiveAllowed(dueAtUtc: Long?): Boolean {
        val value = dueAtUtc ?: return false
        val zone = clock.zone
        val today = Instant.ofEpochMilli(clock.millis()).atZone(zone).toLocalDate()
        val dueDate = Instant.ofEpochMilli(value).atZone(zone).toLocalDate()
        return !dueDate.isBefore(today)
    }
    private var topicsJob: Job? = null
    private var saveJob: Job? = null

    fun start(reminderId: Long?, allowPastDue: Boolean = false, initialDueAtUtc: Long? = null) {
        this.allowPastDue = allowPastDue
        topicsJob?.cancel()
        topicsJob = viewModelScope.launch {
            repository.observeTopics().collect { topics ->
                _uiState.update { it.copy(topics = topics) }
            }
        }
        if (reminderId == null) {
            loadedReminder = null
            loadedDueAtUtc = null
            _uiState.value = ReminderEditUiState(
                topics = _uiState.value.topics,
                dueAtUtc = initialDueAtUtc ?: (clock.millis() + DEFAULT_NEW_DUE_OFFSET_MS),
            )
            initialSnapshot = snapshotOf(_uiState.value)
            return
        }
        _uiState.value = ReminderEditUiState(topics = _uiState.value.topics, isLoading = true)
        viewModelScope.launch {
            val reminder = repository.getReminder(reminderId)
            if (reminder == null) {
                _uiState.update { it.copy(isLoading = false) }
                return@launch
            }
            loadedReminder = reminder
            loadedDueAtUtc = reminder.dueAtUtc
            _uiState.update { current ->
                current.copy(
                    reminderId = reminder.id,
                    text = reminder.text,
                    dueAtUtc = reminder.dueAtUtc,
                    urgency = reminder.urgency,
                    recurrence = reminder.recurrence,
                    repeatDays = reminder.repeatDays,
                    topicIds = reminder.resolvedTopicIds.toSet(),
                    requirePhotoConfirmation = reminder.requirePhotoConfirmation,
                    alarmEnabled = reminder.alarmEnabled,
                    advanceReminderMinutes = reminder.advanceReminderMinutes,
                    description = decodeReminderDescription(reminder),
                    isCompleted = reminder.isCompleted,
                    completionPhotos = reminder.resolvedCompletionPhotoPaths,
                    originalCompletionPhotos = reminder.resolvedCompletionPhotoPaths,
                    completionComment = reminder.completionComment.orEmpty(),
                    returnToActive = false,
                    returnToActiveAllowed = reminder.isCompleted &&
                        isReturnToActiveAllowed(reminder.dueAtUtc),
                    uncompletedOnSave = false,
                    calendarDateUtc = if (reminder.isCompleted) {
                        reminder.completedAtUtc ?: reminder.dueAtUtc
                    } else {
                        reminder.dueAtUtc
                    },
                    textError = null,
                    dueAtError = null,
                    repeatDaysError = null,
                    isSaved = false,
                    isDeleted = false,
                    isLoading = false,
                )
            }
            initialSnapshot = snapshotOf(_uiState.value)
        }
    }

    fun onTextChange(value: String) {
        // Название ограничено 30 символами; лишнее не вводится, счётчик показывает N / 30.
        // Первая буква в пустом поле сразу заглавная.
        _uiState.update { state ->
            val next = if (state.text.isEmpty()) capitalizeFirstLetter(value) else value
            state.copy(text = next.take(MAX_TEXT_LENGTH))
        }
    }

    fun onDueAtChange(dueAtUtc: Long) {
        _uiState.update { state ->
            val allowed = state.isCompleted && isReturnToActiveAllowed(dueAtUtc)
            state.copy(
                dueAtUtc = dueAtUtc,
                returnToActiveAllowed = allowed,
                returnToActive = if (allowed) state.returnToActive else false,
            )
        }
    }

    fun onReturnToActiveChange(checked: Boolean) {
        _uiState.update { state ->
            if (!state.isCompleted) return@update state
            if (checked && !state.returnToActiveAllowed) return@update state
            state.copy(returnToActive = checked)
        }
    }

    fun onUrgencyChange(urgency: Urgency) {
        _uiState.update { it.copy(urgency = urgency) }
    }

    fun onRecurrenceChange(recurrence: Recurrence) {
        _uiState.update { state ->
            if (recurrence == Recurrence.CUSTOM_DAYS) {
                state.copy(recurrence = recurrence)
            } else {
                state.copy(
                    recurrence = recurrence,
                    repeatDays = emptySet(),
                    repeatDaysError = null,
                )
            }
        }
    }

    fun onRepeatDayToggle(day: DayOfWeek) {
        _uiState.update { state ->
            val days = if (day in state.repeatDays) state.repeatDays - day else state.repeatDays + day
            state.copy(repeatDays = days)
        }
    }

    fun onTopicSelect(topicId: Long?) {
        _uiState.update { it.copy(topicIds = topicId?.let { setOf(it) } ?: emptySet()) }
    }

    fun onTopicToggle(topicId: Long) {
        _uiState.update { current ->
            val ids = if (topicId in current.topicIds) current.topicIds - topicId else current.topicIds + topicId
            current.copy(topicIds = ids)
        }
    }

    fun onTopicRemove(topicId: Long) {
        _uiState.update { it.copy(topicIds = it.topicIds - topicId) }
    }

    fun onRequirePhotoChange(checked: Boolean) {
        _uiState.update { it.copy(requirePhotoConfirmation = checked) }
    }

    fun onAlarmChange(checked: Boolean) {
        _uiState.update { it.copy(alarmEnabled = checked) }
    }

    fun onAdvanceReminderMinutesChange(minutes: List<Int>) {
        val normalized = minutes
            .filter { it in AppSettings.ADVANCE_REMINDER_OPTIONS }
            .distinct()
            .sorted()
        _uiState.update { it.copy(advanceReminderMinutes = normalized) }
    }

    /** Возвращает наследование интервалов из настроек. */
    fun onAdvanceReminderMinutesReset() {
        _uiState.update { it.copy(advanceReminderMinutes = null) }
    }

    fun onDescriptionChange(blocks: List<DescriptionBlock>) {
        _uiState.update { it.copy(description = blocks) }
    }

    /** Правка поля «Заметки»: абзацы описания, подзадачи и голосовые остаются на месте. */
    fun onNotesChange(value: String) {
        _uiState.update { state ->
            val current = descriptionNotes(state.description)
            val next = if (current.isEmpty()) capitalizeFirstLetter(value) else value
            state.copy(description = setDescriptionNotes(state.description, next))
        }
    }

    /** Голосовой ввод в поле «Заметки»: распознанный текст дописывается в конец заметок. */
    fun onNotesTranscribedText(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        _uiState.update { state ->
            val current = descriptionNotes(state.description)
            val combined = if (current.isBlank()) {
                capitalizeFirstLetter(trimmed)
            } else {
                current.trimEnd() + " " + trimmed
            }
            state.copy(description = setDescriptionNotes(state.description, combined))
        }
    }

    fun onCompletionPhotosChange(paths: List<String>) {
        _uiState.update { state ->
            state.copy(
                completionPhotos = normalizeCompletionPhotoPaths(paths).take(MAX_COMPLETION_PHOTOS),
            )
        }
    }

    fun onCompletionCommentChange(value: String) {
        _uiState.update { it.copy(completionComment = value) }
    }

    fun onTranscribedText(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        _uiState.update { state ->
            val combined = if (state.text.isBlank()) {
                capitalizeFirstLetter(trimmed)
            } else {
                state.text.trimEnd() + " " + trimmed
            }
            if (combined.length <= MAX_TEXT_LENGTH) {
                state.copy(text = combined, textError = null)
            } else {
                // Полный распознанный текст не теряется: в названии остаётся обрезанная
                // строка с многоточием, а сам голосовой текст уходит в описание.
                state.copy(
                    text = truncateTitle(combined),
                    description = state.description + DescriptionBlock.Paragraph(trimmed),
                    textError = null,
                )
            }
        }
    }

    private fun truncateTitle(text: String): String {
        if (text.length <= MAX_TEXT_LENGTH) return text
        val suffix = TITLE_TRUNCATION_SUFFIX
        val prefixLength = (MAX_TEXT_LENGTH - suffix.length).coerceAtLeast(0)
        val raw = text.take(prefixLength).trimEnd()
        // Не режем слово посередине: если ровно на границе не пробел, отступаем к последнему пробелу.
        val boundary = if (raw.length < prefixLength || text.getOrNull(prefixLength)?.isWhitespace() == true) {
            raw
        } else {
            val lastSpace = raw.lastIndexOf(' ')
            if (lastSpace >= prefixLength / 2) raw.substring(0, lastSpace).trimEnd() else raw
        }
        return boundary + suffix
    }

    fun save() {
        if (saveJob?.isActive == true) return
        val state = _uiState.value
        val trimmedText = state.text.trim()
        val textError = when {
            trimmedText.isEmpty() -> FormError.TEXT_EMPTY
            trimmedText.length > MAX_TEXT_LENGTH -> FormError.TEXT_TOO_LONG
            else -> null
        }
        val now = clock.millis()
        val dueAt = state.dueAtUtc
        val dueError = when {
            dueAt == null -> FormError.DUE_REQUIRED
            state.returnToActive && !state.returnToActiveAllowed -> FormError.DUE_IN_PAST
            dueAt <= now && !allowPastDue && loadedReminder?.isCompleted != true &&
                (loadedReminder == null || dueAt != loadedDueAtUtc) -> FormError.DUE_IN_PAST
            else -> null
        }
        val repeatDaysError = if (state.recurrence == Recurrence.CUSTOM_DAYS && state.repeatDays.isEmpty()) {
            FormError.REPEAT_DAYS_REQUIRED
        } else {
            null
        }
        if (textError != null || dueError != null || repeatDaysError != null) {
            _uiState.update {
                it.copy(
                    textError = textError,
                    dueAtError = dueError,
                    repeatDaysError = repeatDaysError,
                    isSaved = false,
                )
            }
            return
        }
        saveJob = viewModelScope.launch {
            val current = _uiState.value
            val topicIds = current.topicIds.toList()
            val topicId = topicIds.firstOrNull()
            val repeatDaysOverride =
                if (current.recurrence == Recurrence.CUSTOM_DAYS) current.repeatDays else emptySet()
            val due = current.dueAtUtc ?: return@launch
            val existingId = loadedReminder?.id
            val returningToActive = loadedReminder?.isCompleted == true &&
                current.returnToActive && current.returnToActiveAllowed
            var savedCalendarDateUtc: Long? = due
            if (existingId == null) {
                repository.createReminder(
                    text = current.text.trim(),
                    dueAtUtc = due,
                    urgency = current.urgency,
                    topicId = topicId,
                    topicIds = topicIds,
                    recurrence = current.recurrence,
                    repeatDays = repeatDaysOverride,
                    requirePhotoConfirmation = current.requirePhotoConfirmation,
                    alarmEnabled = current.alarmEnabled,
                    description = DescriptionCodec.encode(current.description),
                    descriptionVoicePath = null,
                    descriptionVoiceDurationMs = null,
                    advanceReminderMinutes = current.advanceReminderMinutes,
                )
            } else {
                // Перечитываем напоминание: статус/фото могли измениться вне формы (например, из уведомления).
                val fresh = repository.getReminder(existingId)
                if (fresh != null) {
                    val normalizedPhotos = normalizeCompletionPhotoPaths(current.completionPhotos)
                        .take(MAX_COMPLETION_PHOTOS)
                    val editingCompleted = loadedReminder?.isCompleted == true
                    val editedFields = fresh.copy(
                        text = current.text.trim(),
                        dueAtUtc = due,
                        urgency = current.urgency,
                        topicId = topicId,
                        topicIds = topicIds,
                        recurrence = current.recurrence,
                        repeatDays = repeatDaysOverride,
                        requirePhotoConfirmation = current.requirePhotoConfirmation,
                        alarmEnabled = current.alarmEnabled,
                        advanceReminderMinutes = current.advanceReminderMinutes,
                        description = DescriptionCodec.encode(current.description),
                        descriptionVoicePath = null,
                        descriptionVoiceDurationMs = null,
                    )
                    if (returningToActive) {
                        // Возврат в активные не стирает результат: сохраняем отредактированные
                        // фото и комментарий как текущую версию с прежним днём повтора,
                        // и только затем снимаем выполнение и применяем новую дату.
                        val resultKept = editedFields.copy(
                            dueAtUtc = fresh.dueAtUtc,
                            isCompleted = true,
                            completionPhotoPath = normalizedPhotos.firstOrNull(),
                            completionPhotoPaths = normalizedPhotos,
                            completionComment = current.completionComment.trim().takeIf { it.isNotEmpty() },
                            completedAtUtc = fresh.completedAtUtc ?: fresh.dueAtUtc,
                        )
                        repository.updateReminder(resultKept)
                        repository.setCompleted(existingId, false)
                        val active = editedFields.copy(
                            isCompleted = false,
                            completionPhotoPath = null,
                            completionPhotoPaths = emptyList(),
                            completionComment = null,
                            completedAtUtc = null,
                        )
                        repository.updateReminder(active)
                        loadedReminder = active
                        loadedDueAtUtc = active.dueAtUtc
                        savedCalendarDateUtc = active.dueAtUtc
                    } else {
                        val updated = editedFields.copy(
                            isCompleted = fresh.isCompleted,
                            completionPhotoPath = if (editingCompleted) {
                                normalizedPhotos.firstOrNull()
                            } else {
                                fresh.completionPhotoPath
                            },
                            completionPhotoPaths = if (editingCompleted) {
                                normalizedPhotos
                            } else {
                                fresh.completionPhotoPaths
                            },
                            completionComment = if (editingCompleted) {
                                current.completionComment.trim().takeIf { it.isNotEmpty() }
                            } else {
                                fresh.completionComment
                            },
                            // Если у выполненного изменили дату/время в форме — переносим запись
                            // в календаре на выбранный день; иначе дата выполнения остаётся прежней.
                            completedAtUtc = if (editingCompleted && due != loadedDueAtUtc) {
                                due
                            } else {
                                fresh.completedAtUtc
                            },
                        )
                        repository.updateReminder(updated)
                        loadedReminder = updated
                        loadedDueAtUtc = updated.dueAtUtc
                        savedCalendarDateUtc = if (updated.isCompleted) {
                            updated.completedAtUtc ?: updated.dueAtUtc
                        } else {
                            updated.dueAtUtc
                        }
                    }
                }
            }
            _uiState.update {
                it.copy(
                    textError = null,
                    dueAtError = null,
                    repeatDaysError = null,
                    isCompleted = if (returningToActive) false else it.isCompleted,
                    completionPhotos = if (returningToActive) emptyList() else it.completionPhotos,
                    completionComment = if (returningToActive) "" else it.completionComment,
                    returnToActive = if (returningToActive) false else it.returnToActive,
                    uncompletedOnSave = returningToActive,
                    calendarDateUtc = savedCalendarDateUtc,
                    isSaved = true,
                )
            }
        }
    }

    fun delete() {
        val id = _uiState.value.reminderId ?: return
        viewModelScope.launch {
            // Мягкое удаление: запись уходит в корзину архива и может быть восстановлена.
            repository.softDeleteReminder(id)
            _uiState.update { it.copy(isDeleted = true) }
        }
    }

    companion object {
        const val MAX_TEXT_LENGTH = 30
        const val TITLE_TRUNCATION_SUFFIX = "..."
        const val DEFAULT_NEW_DUE_OFFSET_MS = 60_000L
    }
}
