package com.pomni.app.notifications

import com.pomni.app.data.db.Reminder
import com.pomni.app.testutil.FakeReminderRepository
import com.pomni.app.testutil.FakeReminderScheduler
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

class SchedulingReminderRepositoryCommentTest {

    private lateinit var delegate: FakeReminderRepository
    private lateinit var scheduler: FakeReminderScheduler
    private lateinit var repository: SchedulingReminderRepository

    @Before
    fun setUp() {
        delegate = FakeReminderRepository(Clock.fixed(Instant.ofEpochMilli(1_000L), ZoneOffset.UTC))
        scheduler = FakeReminderScheduler()
        repository = SchedulingReminderRepository(delegate, scheduler)
    }

    @Test
    fun `updateCompletionComment delegates and does not touch scheduler`() = runBlocking {
        delegate.seed(
            Reminder(id = 1, text = "X", dueAtUtc = 1_000, isCompleted = true, createdAtUtc = 1),
        )

        repository.updateCompletionComment(1, "  ок  ")

        assertEquals("ок", delegate.currentReminders().single().completionComment)
        assertEquals(listOf(1L to "  ок  "), delegate.updateCompletionCommentCalls)
        assertTrue(scheduler.scheduled.isEmpty())
        assertTrue(scheduler.cancelled.isEmpty())
    }
}
