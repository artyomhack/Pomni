package com.pomni.app.notifications

import com.pomni.app.data.PhotoRequiredException
import com.pomni.app.data.db.Recurrence
import com.pomni.app.data.db.Reminder
import com.pomni.app.data.db.Topic
import com.pomni.app.data.db.Urgency
import com.pomni.app.testutil.FakeReminderRepository
import com.pomni.app.testutil.FakeReminderScheduler
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Clock
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

class SchedulingReminderRepositoryTest {

    private val zone: ZoneId = ZoneId.of("Europe/Moscow")
    private val nowMillis: Long =
        LocalDateTime.of(2026, 12, 19, 10, 0).atZone(zone).toInstant().toEpochMilli()
    private val clock: Clock = Clock.fixed(Instant.ofEpochMilli(nowMillis), zone)

    private lateinit var delegate: FakeReminderRepository
    private lateinit var scheduler: FakeReminderScheduler
    private lateinit var repository: SchedulingReminderRepository

    @Before
    fun setUp() {
        delegate = FakeReminderRepository(clock)
        scheduler = FakeReminderScheduler()
        repository = SchedulingReminderRepository(delegate, scheduler)
    }

    private fun seed(id: Long, isCompleted: Boolean = false, requirePhoto: Boolean = false): Reminder =
        Reminder(
            id = id,
            text = "Напоминание",
            dueAtUtc = nowMillis + 3_600_000L,
            isCompleted = isCompleted,
            requirePhotoConfirmation = requirePhoto,
            createdAtUtc = 1L,
        ).also { delegate.seed(it) }

    @Test
    fun `createReminder schedules created reminder`() = runBlocking {
        val id = repository.createReminder(
            text = "Купить хлеб",
            dueAtUtc = nowMillis + 3_600_000L,
            urgency = Urgency.NORMAL,
            topicId = null,
            recurrence = Recurrence.NONE,
            repeatDays = emptySet(),
            requirePhotoConfirmation = false,
        )

        val scheduled = scheduler.scheduled.single()
        assertEquals(id, scheduled.id)
        assertEquals(nowMillis + 3_600_000L, scheduled.dueAtUtc)
        assertTrue(scheduler.cancelled.isEmpty())
    }

    @Test
    fun `updateReminder schedules updated reminder`() = runBlocking {
        seed(10L)

        repository.updateReminder(delegate.currentReminders().single { it.id == 10L }.copy(text = "Новое"))

        assertEquals(10L, scheduler.scheduled.single().id)
        assertEquals("Новое", scheduler.scheduled.single().text)
    }

    @Test
    fun `completeReminder cancels alarm when delegate completes reminder`() = runBlocking {
        seed(11L)

        val result = repository.completeReminder(11L, null)

        assertTrue(result)
        assertTrue(scheduler.cancelled.contains(11L))
    }

    @Test
    fun `completeReminder propagates photo required exception without cancel`() {
        seed(12L, requirePhoto = true)

        assertThrows(PhotoRequiredException::class.java) {
            runBlocking { repository.completeReminder(12L, null) }
        }
        assertTrue(scheduler.cancelled.isEmpty())
    }

    @Test
    fun `setCompleted true cancels alarm`() = runBlocking {
        seed(13L)

        repository.setCompleted(13L, true)

        assertTrue(scheduler.cancelled.contains(13L))
    }

    @Test
    fun `setCompleted false schedules reminder again`() = runBlocking {
        seed(14L, isCompleted = true)

        repository.setCompleted(14L, false)

        assertEquals(14L, scheduler.scheduled.single().id)
        assertFalse(delegate.currentReminders().single { it.id == 14L }.isCompleted)
    }

    @Test
    fun `deleteReminder cancels alarm`() = runBlocking {
        seed(15L)

        repository.deleteReminder(15L)

        assertTrue(scheduler.cancelled.contains(15L))
    }

    @Test
    fun `read and topic methods delegate without touching scheduler`() = runBlocking {
        seed(16L)
        delegate.seedTopics(Topic(1L, "Дом", 1L))
        delegate.nextCreatedTopicId = 777L

        assertEquals("Дом", repository.observeTopics().first().single().name)
        assertEquals(listOf(16L), repository.observeActive().first().map { it.id })
        assertTrue(repository.observeCompleted().first().isEmpty())
        assertEquals(16L, repository.getReminder(16L)?.id)
        assertEquals(listOf(16L), repository.getActiveReminders().map { it.id })
        assertEquals(777L, repository.getOrCreateTopic("Новая"))
        repository.ensureDefaultTopics()

        assertTrue(delegate.getOrCreateTopicCalls.contains("Новая"))
        assertTrue(delegate.ensureDefaultTopicsCalled)
        assertTrue(scheduler.scheduled.isEmpty())
        assertTrue(scheduler.cancelled.isEmpty())
    }
}
