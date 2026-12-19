package com.pomni.app.ui.list

import com.pomni.app.data.db.Reminder
import com.pomni.app.testutil.FakeReminderRepository
import com.pomni.app.testutil.MainDispatcherRule
import com.pomni.app.ui.edit.ReminderEditViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

class ReminderListViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val zone: ZoneId = ZoneId.of("Europe/Moscow")
    private val nowMillis: Long =
        LocalDateTime.of(2026, 12, 19, 10, 0).atZone(zone).toInstant().toEpochMilli()
    private val clock: Clock = Clock.fixed(Instant.ofEpochMilli(nowMillis), zone)

    private lateinit var repository: FakeReminderRepository
    private lateinit var viewModel: ReminderListViewModel

    @Before
    fun setUp() {
        repository = FakeReminderRepository(clock)
        viewModel = ReminderListViewModel(repository)
    }

    private fun advance() = mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

    private fun state() = viewModel.uiState.value

    @Test
    fun `initial state is empty and completed are hidden`() {
        advance()

        assertTrue(state().active.isEmpty())
        assertTrue(state().completed.isEmpty())
        assertFalse(state().showCompleted)
    }

    @Test
    fun `setShowCompleted changes the flag`() {
        advance()
        viewModel.setShowCompleted(true)
        advance()
        assertTrue(state().showCompleted)

        viewModel.setShowCompleted(false)
        advance()
        assertFalse(state().showCompleted)
    }

    @Test
    fun `setCompleted moves reminder to completed and back`() {
        repository.seed(Reminder(id = 1, text = "X", dueAtUtc = nowMillis + 1000, createdAtUtc = 1))
        advance()
        assertEquals(listOf(1L), state().active.map { it.id })

        viewModel.setCompleted(1, true)
        advance()
        assertTrue(state().active.isEmpty())
        assertEquals(listOf(1L), state().completed.map { it.id })

        viewModel.setCompleted(1, false)
        advance()
        assertEquals(listOf(1L), state().active.map { it.id })
        assertTrue(state().completed.isEmpty())
    }

    @Test
    fun `setCompleted true on photo required reminder keeps it active`() {
        repository.seed(
            Reminder(
                id = 2,
                text = "Фото",
                dueAtUtc = nowMillis + 1000,
                requirePhotoConfirmation = true,
                createdAtUtc = 1,
            ),
        )
        advance()

        viewModel.setCompleted(2, true)
        advance()

        assertEquals(listOf(2L), state().active.map { it.id })
        assertTrue(state().completed.isEmpty())
        assertFalse(repository.currentReminders().single().isCompleted)
    }

    @Test
    fun `completeWithPhoto completes photo required reminder and stores path`() {
        repository.seed(
            Reminder(
                id = 3,
                text = "Фото",
                dueAtUtc = nowMillis + 1000,
                requirePhotoConfirmation = true,
                createdAtUtc = 1,
            ),
        )
        advance()

        viewModel.completeWithPhoto(3, "photos/reminder_3_1700000000000.jpg")
        advance()

        assertTrue(state().active.isEmpty())
        val completed = state().completed.single()
        assertEquals(3L, completed.id)
        assertEquals("photos/reminder_3_1700000000000.jpg", completed.completionPhotoPath)
    }

    @Test
    fun `reminders created through edit view model appear in active sorted by due time`() {
        advance()
        val editViewModel = ReminderEditViewModel(repository, clock)

        editViewModel.start(null)
        advance()
        editViewModel.onTextChange("Позже")
        editViewModel.onDueAtChange(nowMillis + 7_200_000L)
        advance()
        editViewModel.save()
        advance()

        editViewModel.start(null)
        advance()
        editViewModel.onTextChange("Раньше")
        editViewModel.onDueAtChange(nowMillis + 3_600_000L)
        advance()
        editViewModel.save()
        advance()

        assertEquals(listOf("Раньше", "Позже"), state().active.map { it.text })
    }
}
