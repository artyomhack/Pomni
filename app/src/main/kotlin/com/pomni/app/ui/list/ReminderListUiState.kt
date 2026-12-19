package com.pomni.app.ui.list

import com.pomni.app.data.db.Reminder

data class ReminderListUiState(
    val active: List<Reminder> = emptyList(),
    val completed: List<Reminder> = emptyList(),
    val showCompleted: Boolean = false,
    val filter: ReminderFilterState = ReminderFilterState(),
)
