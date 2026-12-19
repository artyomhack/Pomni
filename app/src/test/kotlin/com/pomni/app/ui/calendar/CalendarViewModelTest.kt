package com.pomni.app.ui.calendar

import com.pomni.app.data.db.Reminder
import com.pomni.app.testutil.FakeReminderRepository
import com.pomni.app.testutil.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId

class CalendarViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val zone: ZoneId = ZoneId.of("Europe/Moscow")
    private val nowMillis: Long =
        LocalDateTime.of(2026, 12, 20, 10, 0).atZone(zone).toInstant().toEpochMilli()
    private val clock: Clock = Clock.fixed(Instant.ofEpochMilli(nowMillis), zone)

    private lateinit var repository: FakeReminderRepository
    private lateinit var viewModel: CalendarViewModel

    @Before
    fun setUp() {
        repository = FakeReminderRepository(clock)
        viewModel = CalendarViewModel(repository, clock, zone)
    }

    private fun advance() = mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

    private fun state() = viewModel.uiState.value

    private fun epoch(iso: String): Long = Instant.parse(iso).toEpochMilli()

    @Test
    fun `initial state uses today from clock`() {
        advance()

        val current = state()
        assertEquals(LocalDate.of(2026, 12, 20), current.today)
        assertEquals(YearMonth.of(2026, 12), current.month)
        assertEquals(LocalDate.of(2026, 12, 20), current.selectedDay)
        assertTrue(current.completedByDay.isEmpty())
    }

    @Test
    fun `completed reminders are grouped by day`() {
        repository.seed(
            Reminder(id = 1, text = "A", dueAtUtc = 1, isCompleted = true, createdAtUtc = 1, completedAtUtc = epoch("2026-12-20T08:00:00Z")),
            Reminder(id = 2, text = "B", dueAtUtc = 1, isCompleted = true, createdAtUtc = 1, completedAtUtc = epoch("2026-12-20T18:00:00Z")),
            Reminder(id = 3, text = "C", dueAtUtc = 1, isCompleted = true, createdAtUtc = 1, completedAtUtc = epoch("2026-12-18T09:00:00Z")),
            Reminder(id = 4, text = "D", dueAtUtc = epoch("2026-12-20T09:00:00Z"), isCompleted = false, createdAtUtc = 1),
        )
        advance()

        val grouped = state().completedByDay.mapValues { entry -> entry.value.map { it.id } }
        assertEquals(
            mapOf(
                LocalDate.of(2026, 12, 18) to listOf(3L),
                LocalDate.of(2026, 12, 20) to listOf(1L, 2L),
            ),
            grouped,
        )
    }

    @Test
    fun `completedByDay reacts to repository changes`() {
        advance()
        assertTrue(state().completedByDay.isEmpty())

        repository.seed(
            Reminder(id = 1, text = "A", dueAtUtc = 1, isCompleted = true, createdAtUtc = 1, completedAtUtc = epoch("2026-12-20T08:00:00Z")),
        )
        advance()

        assertEquals(
            mapOf(LocalDate.of(2026, 12, 20) to listOf(1L)),
            state().completedByDay.mapValues { entry -> entry.value.map { it.id } },
        )
    }

    @Test
    fun `selectDay changes selected day`() {
        advance()

        viewModel.selectDay(LocalDate.of(2026, 12, 15))
        advance()

        assertEquals(LocalDate.of(2026, 12, 15), state().selectedDay)
    }

    @Test
    fun `showNextMonth moves to january and resets selected day outside month`() {
        advance()

        viewModel.showNextMonth()
        advance()
        assertEquals(YearMonth.of(2027, 1), state().month)
        assertNull(state().selectedDay)

        viewModel.showPreviousMonth()
        advance()
        assertEquals(YearMonth.of(2026, 12), state().month)
        assertNull(state().selectedDay)
    }

    @Test
    fun `showPreviousMonth moves to november and resets selected day`() {
        advance()

        viewModel.showPreviousMonth()
        advance()

        assertEquals(YearMonth.of(2026, 11), state().month)
        assertNull(state().selectedDay)
    }

    @Test
    fun `month navigation keeps selected day that belongs to new month`() {
        advance()
        viewModel.selectDay(LocalDate.of(2027, 1, 15))
        advance()

        viewModel.showNextMonth()
        advance()

        assertEquals(YearMonth.of(2027, 1), state().month)
        assertEquals(LocalDate.of(2027, 1, 15), state().selectedDay)
    }

    @Test
    fun `updateCompletionComment updates repository and clears blank`() {
        repository.seed(
            Reminder(id = 1, text = "A", dueAtUtc = 1, isCompleted = true, createdAtUtc = 1, completedAtUtc = epoch("2026-12-20T08:00:00Z")),
        )
        advance()

        viewModel.updateCompletionComment(1, "  готово  ")
        advance()
        assertEquals("готово", repository.currentReminders().single { it.id == 1L }.completionComment)

        viewModel.updateCompletionComment(1, "   ")
        advance()
        assertNull(repository.currentReminders().single { it.id == 1L }.completionComment)
    }
}
