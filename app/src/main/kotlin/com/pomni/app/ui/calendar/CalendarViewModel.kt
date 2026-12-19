package com.pomni.app.ui.calendar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pomni.app.data.ReminderRepository
import com.pomni.app.data.db.Reminder
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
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

    val uiState: StateFlow<CalendarUiState> =
        combine(month, selectedDay, completedByDay, activeByDay) { month, selectedDay, completed, active ->
            CalendarUiState(
                month = month,
                today = today,
                selectedDay = selectedDay,
                completedByDay = completed,
                activeByDay = active,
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

    fun deleteReminder(id: Long) {
        viewModelScope.launch {
            repository.deleteReminder(id)
        }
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
