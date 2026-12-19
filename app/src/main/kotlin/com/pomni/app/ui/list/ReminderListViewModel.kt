package com.pomni.app.ui.list

import androidx.lifecycle.ViewModel
import com.pomni.app.data.ReminderRepository
import kotlinx.coroutines.flow.StateFlow

class ReminderListViewModel(private val repository: ReminderRepository) : ViewModel() {
    val uiState: StateFlow<ReminderListUiState> get() = TODO()

    fun setShowCompleted(show: Boolean) {
        TODO()
    }

    fun setCompleted(id: Long, completed: Boolean) {
        TODO()
    }

    fun completeWithPhoto(id: Long, photoPath: String) {
        TODO()
    }
}
