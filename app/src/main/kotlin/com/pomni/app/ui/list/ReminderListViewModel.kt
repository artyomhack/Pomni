package com.pomni.app.ui.list

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pomni.app.data.PhotoRequiredException
import com.pomni.app.data.ReminderRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

class ReminderListViewModel(private val repository: ReminderRepository) : ViewModel() {

    private val showCompleted = MutableStateFlow(false)

    val uiState: StateFlow<ReminderListUiState> =
        combine(repository.observeActive(), repository.observeCompleted(), showCompleted) { active, completed, show ->
            ReminderListUiState(active = active, completed = completed, showCompleted = show)
        }.stateIn(viewModelScope, SharingStarted.Eagerly, ReminderListUiState())

    fun setShowCompleted(show: Boolean) {
        showCompleted.value = show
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

    fun completeWithPhoto(id: Long, photoPath: String): Boolean =
        runBlocking { repository.completeReminder(id, photoPath) }

    fun updateCompletionComment(id: Long, comment: String?) {
        viewModelScope.launch {
            repository.updateCompletionComment(id, comment)
        }
    }
}
