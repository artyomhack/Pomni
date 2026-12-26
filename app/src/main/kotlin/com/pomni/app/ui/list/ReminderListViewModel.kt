package com.pomni.app.ui.list

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pomni.app.data.DescriptionCodec
import com.pomni.app.data.PhotoRequiredException
import com.pomni.app.data.ReminderRepository
import com.pomni.app.data.db.Reminder
import com.pomni.app.data.db.Urgency
import com.pomni.app.data.decodeReminderDescription
import com.pomni.app.data.markAllChecklistItems
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.time.LocalDate

class ReminderListViewModel(private val repository: ReminderRepository) : ViewModel() {
    /** Корзина архива: мягко удалённые напоминания. */
    val deleted: StateFlow<List<Reminder>> = repository.observeDeleted()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())


    private val showCompleted = MutableStateFlow(false)
    private val filter = MutableStateFlow(ReminderFilterState())

    val uiState: StateFlow<ReminderListUiState> =
        combine(
            repository.observeActive(),
            repository.observeCompleted(),
            repository.observeAllVersions(),
            showCompleted,
            filter,
        ) { active, completed, versions, show, filterState ->
            ReminderListUiState(
                active = active,
                completed = completed,
                showCompleted = show,
                filter = filterState,
                versionsByReminder = versions.groupBy { it.reminderId },
            )
        }.stateIn(viewModelScope, SharingStarted.Eagerly, ReminderListUiState())

    fun setShowCompleted(show: Boolean) {
        showCompleted.value = show
    }

    fun toggleDay(day: LocalDate) {
        selectDay(day)
    }

    /** Единственный источник выбранной даты для полосы дней, календаря и списка. */
    fun selectDay(day: LocalDate) {
        filter.value = filter.value.copy(selectedDay = day)
    }

    fun clearDayFilter() {
        filter.value = filter.value.copy(selectedDay = null)
    }

    fun toggleTopic(topicId: Long) {
        filter.value = filter.value.let { current ->
            val ids = if (topicId in current.selectedTopicIds) {
                current.selectedTopicIds - topicId
            } else {
                current.selectedTopicIds + topicId
            }
            current.copy(selectedTopicIds = ids)
        }
    }

    fun toggleUrgency(urgency: Urgency) {
        filter.value = filter.value.let { current ->
            val urgencies = if (urgency in current.selectedUrgencies) {
                current.selectedUrgencies - urgency
            } else {
                current.selectedUrgencies + urgency
            }
            current.copy(selectedUrgencies = urgencies)
        }
    }

    fun toggleAlarmFilter() {
        filter.value = filter.value.let { it.copy(onlyWithAlarm = !it.onlyWithAlarm) }
    }

    fun togglePhotoConfirmationFilter() {
        filter.value = filter.value.let {
            it.copy(onlyWithPhotoConfirmation = !it.onlyWithPhotoConfirmation)
        }
    }

    fun clearFilters() {
        filter.value = ReminderFilterState()
    }

    fun setCompleted(id: Long, completed: Boolean) {
        viewModelScope.launch {
            try {
                repository.setCompleted(id, completed)
            } catch (_: PhotoRequiredException) {
                // Напоминание с фото-подтверждением нельзя выполнить без снимка.
            }
        }
    }

    /** Выполняет напоминание, по желанию закрыв подзадачи и сохранив комментарий о выполнении. */
    fun completeReminder(id: Long, markSubtasksDone: Boolean, comment: String? = null) {
        viewModelScope.launch {
            if (markSubtasksDone) markAllSubtasksDoneInternal(id)
            try {
                repository.setCompleted(id, true)
            } catch (_: PhotoRequiredException) {
                // Напоминание с фото-подтверждением нельзя выполнить без снимка.
                return@launch
            }
            if (!comment.isNullOrBlank()) repository.updateCompletionComment(id, comment)
        }
    }

    /** Закрывает все подзадачи в описании напоминания. */
    fun markSubtasksDone(id: Long) {
        viewModelScope.launch { markAllSubtasksDoneInternal(id) }
    }

    private suspend fun markAllSubtasksDoneInternal(id: Long) {
        val current = repository.getReminder(id) ?: return
        val blocks = decodeReminderDescription(current)
        val updated = markAllChecklistItems(blocks)
        if (updated != blocks) {
            repository.updateReminder(current.copy(description = DescriptionCodec.encode(updated)))
        }
    }

    fun completeWithPhoto(id: Long, photoPaths: List<String>): Boolean =
        runBlocking { repository.completeReminder(id, photoPaths) }

    fun completeWithPhoto(id: Long, photoPath: String): Boolean =
        completeWithPhoto(id, listOf(photoPath))

    fun updateCompletionComment(id: Long, comment: String?) {
        viewModelScope.launch {
            repository.updateCompletionComment(id, comment)
        }
    }

    /** Отменяет отмену: возвращает текущую сохранённую версию как выполнено. */
    fun softDeleteReminder(id: Long) {
        viewModelScope.launch { repository.softDeleteReminder(id) }
    }

    fun restoreDeletedReminder(id: Long) {
        viewModelScope.launch { repository.restoreDeletedReminder(id) }
    }

    fun deleteReminderPermanently(id: Long) {
        viewModelScope.launch { repository.deleteReminderPermanently(id) }
    }

    fun clearDeletedReminders() {
        viewModelScope.launch { repository.clearDeletedReminders() }
    }

    /** Быстрый перенос активного напоминания на новое время. */
    fun reschedule(id: Long, newDueAtUtc: Long) {
        viewModelScope.launch {
            val reminder = repository.getReminder(id) ?: return@launch
            if (reminder.isCompleted) return@launch
            repository.updateReminder(reminder.copy(dueAtUtc = newDueAtUtc))
        }
    }

    fun restoreLatestVersion(reminderId: Long) {
        viewModelScope.launch {
            repository.restoreLatestVersion(reminderId)
        }
    }

    fun restoreVersion(versionId: Long) {
        viewModelScope.launch { repository.restoreVersion(versionId) }
    }

    fun deleteVersion(versionId: Long) {
        viewModelScope.launch { repository.deleteVersion(versionId) }
    }

    fun clearVersionHistory(reminderId: Long) {
        viewModelScope.launch { repository.clearVersionHistory(reminderId) }
    }
}
