package com.pomni.app.ui.calendar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pomni.app.data.DescriptionCodec
import com.pomni.app.data.PhotoRequiredException
import com.pomni.app.data.ReminderRepository
import com.pomni.app.data.db.CompletionVersion
import com.pomni.app.data.db.Reminder
import com.pomni.app.data.decodeReminderDescription
import com.pomni.app.data.markAllChecklistItems
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

data class CalendarUiState(
    val month: YearMonth,
    val today: LocalDate,
    val selectedDay: LocalDate?,
    val completedByDay: Map<LocalDate, List<Reminder>> = emptyMap(),
    val activeByDay: Map<LocalDate, List<Reminder>> = emptyMap(),
    val versionsByReminder: Map<Long, List<CompletionVersion>> = emptyMap(),
)

class CalendarViewModel(
    private val repository: ReminderRepository,
    private val clock: Clock,
    private val zone: ZoneId = ZoneId.systemDefault(),
) : ViewModel() {

    private val today: LocalDate = Instant.ofEpochMilli(clock.millis()).atZone(zone).toLocalDate()
    private val month = MutableStateFlow(YearMonth.from(today))
    private val selectedDay = MutableStateFlow<LocalDate?>(today)
    private val completedByDay = repository.observeCompleted().map { groupByDay(it, zone) }
    private val activeByDay = repository.observeActive().map { groupActiveByDay(it, zone) }
    private val versionsByReminder = repository.observeAllVersions().map { list -> list.groupBy { it.reminderId } }

    val uiState: StateFlow<CalendarUiState> =
        combine(month, selectedDay, completedByDay, activeByDay, versionsByReminder) { month, selectedDay, completed, active, versions ->
            CalendarUiState(
                month = month,
                today = today,
                selectedDay = selectedDay,
                completedByDay = completed,
                activeByDay = active,
                versionsByReminder = versions,
            )
        }.stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            CalendarUiState(
                month = YearMonth.from(today),
                today = today,
                selectedDay = today,
            ),
        )

    fun selectDay(date: LocalDate) {
        selectedDay.value = date
    }

    fun showPreviousMonth() {
        month.value = month.value.minusMonths(1)
        ensureSelectedDayInMonth()
    }

    fun showNextMonth() {
        month.value = month.value.plusMonths(1)
        ensureSelectedDayInMonth()
    }

    fun goToToday() {
        month.value = YearMonth.from(today)
        selectedDay.value = today
    }

    /** Перевести календарь на локальный день указанного момента (например, после переноса даты формы). */
    fun goToDate(utcMillis: Long) {
        val date = Instant.ofEpochMilli(utcMillis).atZone(zone).toLocalDate()
        month.value = YearMonth.from(date)
        selectedDay.value = date
    }

    fun updateCompletionComment(id: Long, comment: String?) {
        viewModelScope.launch {
            repository.updateCompletionComment(id, comment)
        }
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

    fun updateDescription(id: Long, description: String?) {
        viewModelScope.launch {
            val current = repository.getReminder(id) ?: return@launch
            repository.updateReminder(current.copy(description = description))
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

    fun deleteReminder(id: Long) {
        viewModelScope.launch {
            repository.deleteReminder(id)
        }
    }

    /** Мягкое удаление в корзину архива. */
    fun softDeleteReminder(id: Long) {
        viewModelScope.launch {
            repository.softDeleteReminder(id)
        }
    }

    fun restoreVersion(versionId: Long) {
        viewModelScope.launch { repository.restoreVersion(versionId) }
    }

    fun restoreLatestVersion(reminderId: Long) {
        viewModelScope.launch { repository.restoreLatestVersion(reminderId) }
    }

    fun deleteVersion(versionId: Long) {
        viewModelScope.launch { repository.deleteVersion(versionId) }
    }

    fun clearVersionHistory(reminderId: Long) {
        viewModelScope.launch { repository.clearVersionHistory(reminderId) }
    }

    /** Курсор при смене месяца не теряется: выбранный день → сегодня → первое число месяца. */
    private fun ensureSelectedDayInMonth() {
        val currentMonth = month.value
        val selected = selectedDay.value
        selectedDay.value = when {
            selected != null && YearMonth.from(selected) == currentMonth -> selected
            YearMonth.from(today) == currentMonth -> today
            else -> currentMonth.atDay(1)
        }
    }
}
