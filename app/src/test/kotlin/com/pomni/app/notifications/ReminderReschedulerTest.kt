package com.pomni.app.notifications

import com.pomni.app.data.db.Recurrence
import com.pomni.app.data.db.Reminder
import com.pomni.app.testutil.FakeReminderRepository
import com.pomni.app.testutil.FakeReminderScheduler
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

class ReminderReschedulerTest {

    private val zone: ZoneId = ZoneId.of("Europe/Moscow")
    private val nowMillis: Long =
        LocalDateTime.of(2026, 12, 19, 10, 0).atZone(zone).toInstant().toEpochMilli()
    private val clock: Clock = Clock.fixed(Instant.ofEpochMilli(nowMillis), zone)

    private lateinit var repository: FakeReminderRepository
    private lateinit var scheduler: FakeReminderScheduler
    private lateinit var rescheduler: ReminderRescheduler

    @Before
    fun setUp() {
        repository = FakeReminderRepository(clock)
        scheduler = FakeReminderScheduler()
        rescheduler = ReminderRescheduler(repository, scheduler, clock, zone)
    }

    @Test
    fun `rescheduleAll schedules active reminders in the future`() = runBlocking {
        val first = nowMillis + 3_600_000L
        val second = nowMillis + 7_200_000L
        repository.seed(
            Reminder(id = 1L, text = "Позже", dueAtUtc = second, createdAtUtc = 1L),
            Reminder(id = 2L, text = "Раньше", dueAtUtc = first, createdAtUtc = 1L),
            Reminder(id = 3L, text = "Готово", dueAtUtc = first, isCompleted = true, createdAtUtc = 1L),
        )

        rescheduler.rescheduleAll()

        assertEquals(setOf(1L, 2L), scheduler.scheduled.map { it.id }.toSet())
        assertTrue(scheduler.cancelled.isEmpty())
    }

    @Test
    fun `rescheduleAll advances overdue recurring reminder to the future and persists it`() = runBlocking {
        // now - 3 суток - 1 час, DAILY → +23 часа — первое время в будущем.
        val previousDue = nowMillis - 3 * 86_400_000L - 3_600_000L
        val expectedNext = nowMillis + 23 * 3_600_000L
        repository.seed(
            Reminder(id = 5L, text = "Повтор", dueAtUtc = previousDue, recurrence = Recurrence.DAILY, createdAtUtc = 1L),
        )

        rescheduler.rescheduleAll()

        val stored = repository.currentReminders().single { it.id == 5L }
        assertEquals(expectedNext, stored.dueAtUtc)
        assertEquals(expectedNext, scheduler.scheduled.single().dueAtUtc)
        assertTrue(scheduler.cancelled.isEmpty())
    }

    @Test
    fun `rescheduleAll cancels alarm for overdue non-recurring reminder`() = runBlocking {
        repository.seed(
            Reminder(id = 6L, text = "Просрочено", dueAtUtc = nowMillis - 1_000L, recurrence = Recurrence.NONE, createdAtUtc = 1L),
        )

        rescheduler.rescheduleAll()

        assertTrue(scheduler.cancelled.contains(6L))
        assertTrue(scheduler.scheduled.isEmpty())
    }

    @Test
    fun `rescheduleAll is idempotent`() = runBlocking {
        val future = nowMillis + 3_600_000L
        val previousDue = nowMillis - 3 * 86_400_000L - 3_600_000L
        repository.seed(
            Reminder(id = 7L, text = "Будущее", dueAtUtc = future, createdAtUtc = 1L),
            Reminder(id = 8L, text = "Повтор", dueAtUtc = previousDue, recurrence = Recurrence.DAILY, createdAtUtc = 1L),
            Reminder(id = 9L, text = "Просрочено", dueAtUtc = nowMillis - 1_000L, createdAtUtc = 1L),
        )

        rescheduler.rescheduleAll()
        val remindersAfterFirst = repository.currentReminders().sortedBy { it.id }
        val scheduledAfterFirst = scheduler.scheduled.toList()
        val cancelledAfterFirst = scheduler.cancelled.toList()
        scheduler.scheduled.clear()
        scheduler.cancelled.clear()

        rescheduler.rescheduleAll()

        assertEquals(remindersAfterFirst, repository.currentReminders().sortedBy { it.id })
        assertEquals(scheduledAfterFirst, scheduler.scheduled.toList())
        assertEquals(cancelledAfterFirst, scheduler.cancelled.toList())
    }

    @Test
    fun `rescheduleAll does not touch future reminders already scheduled`() = runBlocking {
        repository.seed(
            Reminder(id = 10L, text = "Завтра", dueAtUtc = nowMillis + 1_000L, createdAtUtc = 1L),
        )

        rescheduler.rescheduleAll()

        assertFalse(scheduler.cancelled.contains(10L))
        assertEquals(listOf(10L), scheduler.scheduled.map { it.id })
    }
}
