package com.pomni.app.ui.list

import com.pomni.app.data.db.Reminder
import com.pomni.app.testutil.FakeReminderRepository
import com.pomni.app.testutil.MainDispatcherRule
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneId

class ReminderListViewModelCompletePhotoTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val clock: Clock = Clock.fixed(Instant.ofEpochMilli(1_000_000L), ZoneId.of("UTC"))
    private lateinit var repository: FakeReminderRepository

    @Before
    fun setUp() {
        repository = FakeReminderRepository(clock)
    }

    private fun advance() = mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

    @Test
    fun `completeWithPhoto returns repository result for existing and missing reminder`() {
        repository.seed(
            Reminder(
                id = 5L,
                text = "Фото",
                dueAtUtc = 2_000_000L,
                requirePhotoConfirmation = true,
                createdAtUtc = 1L,
            ),
        )
        val viewModel = ReminderListViewModel(repository)
        advance()

        val completed = runBlocking { viewModel.completeWithPhoto(5L, "photos/reminder_5_1.jpg") }
        advance()
        assertTrue(completed)
        assertTrue(repository.currentReminders().single().isCompleted)

        val missing = runBlocking { viewModel.completeWithPhoto(999L, "photos/missing.jpg") }
        assertFalse(missing)
    }

    @Test
    fun `completeWithPhoto accepts list of up to five photos`() {
        repository.seed(
            Reminder(
                id = 6L,
                text = "Фото",
                dueAtUtc = 2_000_000L,
                requirePhotoConfirmation = true,
                createdAtUtc = 1L,
            ),
        )
        val viewModel = ReminderListViewModel(repository)
        advance()
        val photos = listOf("photos/a.jpg", "photos/b.jpg")

        val completed = runBlocking { viewModel.completeWithPhoto(6L, photos) }
        advance()

        assertTrue(completed)
        val stored = repository.currentReminders().single()
        assertTrue(stored.isCompleted)
        org.junit.Assert.assertEquals(photos, stored.completionPhotoPaths)
    }
}
