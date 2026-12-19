package com.pomni.app.ui.calendar

import androidx.lifecycle.ViewModel
import com.pomni.app.data.ReminderRepository
import com.pomni.app.data.db.Reminder
import kotlinx.coroutines.flow.StateFlow
import java.time.Clock
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

data class CalendarUiState(
    val month: YearMonth,
    val today: LocalDate,
    val selectedDay: LocalDate?,
    val completedByDay: Map<LocalDate, List<Reminder>> = emptyMap(),
)

class CalendarViewModel(
    private val repository: ReminderRepository,
    private val clock: Clock,
    private val zone: ZoneId = ZoneId.systemDefault(),
) : ViewModel() {

    val uiState: StateFlow<CalendarUiState>
        get() = TODO("not implemented")

    fun selectDay(date: LocalDate) {
        TODO("not implemented")
    }

    fun showPreviousMonth() {
        TODO("not implemented")
    }

    fun showNextMonth() {
        TODO("not implemented")
    }

    fun updateCompletionComment(id: Long, comment: String?) {
        TODO("not implemented")
    }
}
