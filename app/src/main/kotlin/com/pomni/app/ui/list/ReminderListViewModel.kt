package com.pomni.app.ui.list

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pomni.app.data.PhotoRequiredException
import com.pomni.app.data.ReminderRepository
import com.pomni.app.data.db.Urgency
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.time.LocalDate

class ReminderListViewModel(private val repository: ReminderRepository) : ViewModel() {

    private val showCompleted = MutableStateFlow(false)
    private val filter = MutableStateFlow(ReminderFilterState())

    val uiState: StateFlow<ReminderListUiState> =
        combine(
            repository.observeActive(),
            repository.observeCompleted(),
            showCompleted,
            filter,
        ) { active, completed, show, filterState ->
            ReminderListUiState(
                active = active,
                completed = completed,
                showCompleted = show,
                filter = filterState,
            )
        }.stateIn(viewModelScope, SharingStarted.Eagerly, ReminderListUiState())

    fun setShowCompleted(show: Boolean) {
        showCompleted.value = show
    }

    fun toggleDay(day: LocalDate) {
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

    fun completeWithPhoto(id: Long, photoPaths: List<String>): Boolean =
        runBlocking { repository.completeReminder(id, photoPaths) }

    fun completeWithPhoto(id: Long, photoPath: String): Boolean =
        completeWithPhoto(id, listOf(photoPath))

    fun updateCompletionComment(id: Long, comment: String?) {
        viewModelScope.launch {
            repository.updateCompletionComment(id, comment)
        }
    }
}
