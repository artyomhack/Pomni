package com.pomni.app.ui.analytics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pomni.app.data.ReminderRepository
import com.pomni.app.data.db.CompletionVersion
import com.pomni.app.data.db.Reminder
import com.pomni.app.data.db.Topic
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class AnalyticsUiState(
    val active: List<Reminder> = emptyList(),
    val completed: List<Reminder> = emptyList(),
    val versions: List<CompletionVersion> = emptyList(),
    val topics: List<Topic> = emptyList(),
    val isLoading: Boolean = true,
)

class AnalyticsViewModel(repository: ReminderRepository) : ViewModel() {
    val uiState: StateFlow<AnalyticsUiState> = combine(
        repository.observeActive(),
        repository.observeCompleted(),
        repository.observeAllVersions(),
        repository.observeTopics(),
    ) { active, completed, versions, topics ->
        AnalyticsUiState(
            active = active,
            completed = completed,
            versions = versions,
            topics = topics,
            isLoading = false,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AnalyticsUiState())
}
