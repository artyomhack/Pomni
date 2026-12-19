package com.pomni.app.ui.edit

import androidx.lifecycle.ViewModel
import com.pomni.app.data.ReminderRepository
import com.pomni.app.data.db.Recurrence
import com.pomni.app.data.db.Urgency
import kotlinx.coroutines.flow.StateFlow
import java.time.Clock
import java.time.DayOfWeek

class ReminderEditViewModel(
    private val repository: ReminderRepository,
    private val clock: Clock,
) : ViewModel() {
    val uiState: StateFlow<ReminderEditUiState> get() = TODO()

    fun start(reminderId: Long?) {
        TODO()
    }

    fun onTextChange(value: String) {
        TODO()
    }

    fun onDueAtChange(dueAtUtc: Long) {
        TODO()
    }

    fun onUrgencyChange(urgency: Urgency) {
        TODO()
    }

    fun onRecurrenceChange(recurrence: Recurrence) {
        TODO()
    }

    fun onRepeatDayToggle(day: DayOfWeek) {
        TODO()
    }

    fun onTopicSelect(topicId: Long?) {
        TODO()
    }

    fun onNewTopicNameChange(value: String) {
        TODO()
    }

    fun onRequirePhotoChange(checked: Boolean) {
        TODO()
    }

    fun save() {
        TODO()
    }

    fun delete() {
        TODO()
    }
}
