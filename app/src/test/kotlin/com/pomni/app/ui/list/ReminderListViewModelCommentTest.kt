package com.pomni.app.ui.list

import com.pomni.app.data.db.Reminder
import com.pomni.app.testutil.FakeReminderRepository
import com.pomni.app.testutil.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

class ReminderListViewModelCommentTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val clock: Clock = Clock.fixed(Instant.ofEpochMilli(1_000L), ZoneOffset.UTC)

    private lateinit var repository: FakeReminderRepository
    private lateinit var viewModel: ReminderListViewModel

    @Before
    fun setUp() {
        repository = FakeReminderRepository(clock)
        viewModel = ReminderListViewModel(repository)
    }

    private fun advance() = mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

    @Test
    fun `updateCompletionComment delegates to repository`() {
        repository.seed(
            Reminder(id = 1, text = "X", dueAtUtc = 1_000, isCompleted = true, createdAtUtc = 1),
        )
        advance()

        viewModel.updateCompletionComment(1, "  ок  ")
        advance()

        assertEquals("ок", repository.currentReminders().single { it.id == 1L }.completionComment)
    }

    @Test
    fun `updateCompletionComment stores null for blank comment`() {
        repository.seed(
            Reminder(
                id = 1,
                text = "X",
                dueAtUtc = 1_000,
                isCompleted = true,
                createdAtUtc = 1,
                completionComment = "было",
            ),
        )
        advance()

        viewModel.updateCompletionComment(1, "   ")
        advance()

        assertNull(repository.currentReminders().single { it.id == 1L }.completionComment)
    }
}
