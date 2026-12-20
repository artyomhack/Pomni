package com.pomni.app.data

import com.pomni.app.data.db.Recurrence
import com.pomni.app.data.db.Reminder
import com.pomni.app.data.db.Topic
import com.pomni.app.data.db.Urgency
import com.pomni.app.testutil.FakeCompletionVersionDao
import com.pomni.app.testutil.FakeReminderDao
import com.pomni.app.testutil.FakeTopicDao
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Clock
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

class LocalReminderRepositoryTest {

    private val zone: ZoneId = ZoneId.of("Europe/Moscow")
    private val nowMillis: Long =
        LocalDateTime.of(2026, 12, 19, 10, 0).atZone(zone).toInstant().toEpochMilli()
    private val clock: Clock = Clock.fixed(Instant.ofEpochMilli(nowMillis), zone)

    private lateinit var reminderDao: FakeReminderDao
    private lateinit var topicDao: FakeTopicDao
    private lateinit var repository: LocalReminderRepository

    @Before
    fun setUp() {
        reminderDao = FakeReminderDao()
        topicDao = FakeTopicDao()
        repository = LocalReminderRepository(reminderDao, topicDao, FakeCompletionVersionDao(), clock)
    }

    // --- createReminder / updateReminder ---

    @Test
    fun `createReminder stores createdAt from clock and returns new id`() = runBlocking {
        val due = nowMillis + 60_000L
        val id = repository.createReminder(
            text = "Купить хлеб",
            dueAtUtc = due,
            urgency = Urgency.NORMAL,
            topicId = null,
            recurrence = Recurrence.NONE,
            repeatDays = emptySet(),
            requirePhotoConfirmation = false,
        )
        val stored = reminderDao.snapshot().single()
        assertEquals(id, stored.id)
        assertEquals("Купить хлеб", stored.text)
        assertEquals(due, stored.dueAtUtc)
        assertEquals(nowMillis, stored.createdAtUtc)
        assertFalse(stored.isCompleted)
    }

    @Test
    fun `createReminder persists urgency topic and photo flag`() = runBlocking {
        val id = repository.createReminder(
            text = "Отчёт",
            dueAtUtc = nowMillis + 60_000L,
            urgency = Urgency.IMPORTANT,
            topicId = 7L,
            recurrence = Recurrence.NONE,
            repeatDays = emptySet(),
            requirePhotoConfirmation = true,
        )
        val stored = reminderDao.snapshot().single { it.id == id }
        assertEquals(Urgency.IMPORTANT, stored.urgency)
        assertEquals(7L, stored.topicId)
        assertTrue(stored.requirePhotoConfirmation)
    }

    @Test
    fun `createReminder stores repeatDays only for CUSTOM_DAYS`() = runBlocking {
        val dailyId = repository.createReminder(
            text = "Ежедневно",
            dueAtUtc = nowMillis + 60_000L,
            urgency = Urgency.NORMAL,
            topicId = null,
            recurrence = Recurrence.DAILY,
            repeatDays = setOf(DayOfWeek.MONDAY),
            requirePhotoConfirmation = false,
        )
        val customId = repository.createReminder(
            text = "По дням",
            dueAtUtc = nowMillis + 60_000L,
            urgency = Urgency.NORMAL,
            topicId = null,
            recurrence = Recurrence.CUSTOM_DAYS,
            repeatDays = setOf(DayOfWeek.MONDAY, DayOfWeek.FRIDAY),
            requirePhotoConfirmation = false,
        )
        assertTrue(reminderDao.snapshot().single { it.id == dailyId }.repeatDays.isEmpty())
        assertEquals(
            setOf(DayOfWeek.MONDAY, DayOfWeek.FRIDAY),
            reminderDao.snapshot().single { it.id == customId }.repeatDays,
        )
    }

    @Test
    fun `getReminder returns stored reminder or null`() = runBlocking {
        val id = reminderDao.seed(Reminder(text = "X", dueAtUtc = 5, createdAtUtc = 1))
        assertEquals("X", repository.getReminder(id)?.text)
        assertNull(repository.getReminder(id + 100))
    }

    @Test
    fun `updateReminder persists all changed fields`() = runBlocking {
        val id = reminderDao.seed(
            Reminder(text = "Старое", dueAtUtc = 100, topicId = null, createdAtUtc = 1),
        )
        val updated = reminderDao.snapshot().single().copy(
            text = "Новое",
            dueAtUtc = 777,
            urgency = Urgency.URGENT,
            topicId = 3L,
            recurrence = Recurrence.CUSTOM_DAYS,
            repeatDays = setOf(DayOfWeek.TUESDAY, DayOfWeek.THURSDAY),
            requirePhotoConfirmation = true,
            completionPhotoPath = "photos/a.jpg",
        )
        repository.updateReminder(updated)
        assertEquals(updated, reminderDao.snapshot().single { it.id == id })
    }

    @Test
    fun `getActiveReminders returns only not completed reminders`() = runBlocking {
        val active = reminderDao.seed(Reminder(text = "Активное", dueAtUtc = 1, createdAtUtc = 1))
        reminderDao.seed(Reminder(text = "Готово", dueAtUtc = 2, isCompleted = true, createdAtUtc = 1))
        assertEquals(listOf(active), repository.getActiveReminders().map { it.id })
    }

    @Test
    fun `deleteReminder removes reminder`() = runBlocking {
        val id = reminderDao.seed(Reminder(text = "Удалить", dueAtUtc = 1, createdAtUtc = 1))
        repository.deleteReminder(id)
        assertTrue(reminderDao.snapshot().isEmpty())
    }

    // --- Темы ---

    @Test
    fun `getOrCreateTopic trims name and stores createdAt from clock`() = runBlocking {
        val id = repository.getOrCreateTopic("  Работа  ")
        val topic = topicDao.snapshot().single()
        assertEquals(id, topic.id)
        assertEquals("Работа", topic.name)
        assertEquals(nowMillis, topic.createdAtUtc)
    }

    @Test
    fun `getOrCreateTopic returns existing topic with same name without duplicate`() = runBlocking {
        val first = repository.getOrCreateTopic("Дом")
        val second = repository.getOrCreateTopic("  Дом  ")
        assertEquals(first, second)
        assertEquals(1, topicDao.snapshot().size)
    }

    @Test
    fun `getOrCreateTopic rejects blank name`() {
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { repository.getOrCreateTopic("   ") }
        }
        assertTrue(topicDao.snapshot().isEmpty())
    }

    @Test
    fun `ensureDefaultTopics creates work home personal with clock time`() = runBlocking {
        repository.ensureDefaultTopics()
        val topics = topicDao.snapshot()
        assertEquals(3, topics.size)
        assertEquals(setOf("Работа", "Дом", "Личное"), topics.map { it.name }.toSet())
        assertTrue(topics.all { it.createdAtUtc == nowMillis })
    }

    @Test
    fun `ensureDefaultTopics is idempotent`() = runBlocking {
        repository.ensureDefaultTopics()
        repository.ensureDefaultTopics()
        assertEquals(3, topicDao.snapshot().size)
    }

    @Test
    fun `ensureDefaultTopics keeps existing topic with the same name`() = runBlocking {
        val existingId = topicDao.seed(Topic(name = "Работа", createdAtUtc = 123L))
        repository.ensureDefaultTopics()
        val topics = topicDao.snapshot()
        assertEquals(3, topics.size)
        val work = topics.single { it.name == "Работа" }
        assertEquals(existingId, work.id)
        assertEquals(123L, work.createdAtUtc)
    }

    @Test
    fun `observeActive and observeCompleted delegate to reminder dao`() = runBlocking {
        val active = reminderDao.seed(Reminder(text = "Активное", dueAtUtc = 1, createdAtUtc = 1))
        val completed = reminderDao.seed(
            Reminder(text = "Готово", dueAtUtc = 2, isCompleted = true, createdAtUtc = 1),
        )
        assertEquals(listOf(active), repository.observeActive().first().map { it.id })
        assertEquals(listOf(completed), repository.observeCompleted().first().map { it.id })
    }

    @Test
    fun `observeTopics delegates to topic dao`() = runBlocking {
        topicDao.seed(Topic(name = "Дом", createdAtUtc = 1))
        assertEquals(listOf("Дом"), repository.observeTopics().first().map { it.name })
    }

    // --- Фото-подтверждение ---

    @Test
    fun `completeReminder with photo marks completed and stores path`() = runBlocking {
        val id = reminderDao.seed(
            Reminder(
                text = "Прибраться",
                dueAtUtc = 1,
                requirePhotoConfirmation = true,
                createdAtUtc = 1,
            ),
        )
        val result = repository.completeReminder(id, "photos/reminder_1_123.jpg")
        assertTrue(result)
        val stored = reminderDao.snapshot().single()
        assertTrue(stored.isCompleted)
        assertEquals("photos/reminder_1_123.jpg", stored.completionPhotoPath)
    }

    @Test
    fun `completeReminder without photo for photo required reminder throws`() {
        val id = reminderDao.seed(
            Reminder(
                text = "Прибраться",
                dueAtUtc = 1,
                requirePhotoConfirmation = true,
                createdAtUtc = 1,
            ),
        )
        assertThrows(PhotoRequiredException::class.java) {
            runBlocking { repository.completeReminder(id, null) }
        }
        assertThrows(PhotoRequiredException::class.java) {
            runBlocking { repository.completeReminder(id, "   ") }
        }
        val stored = reminderDao.snapshot().single()
        assertFalse(stored.isCompleted)
        assertNull(stored.completionPhotoPath)
    }

    @Test
    fun `completeReminder without photo for regular reminder succeeds with null path`() = runBlocking {
        val id = reminderDao.seed(Reminder(text = "Обычное", dueAtUtc = 1, createdAtUtc = 1))
        assertTrue(repository.completeReminder(id, null))
        val stored = reminderDao.snapshot().single()
        assertTrue(stored.isCompleted)
        assertNull(stored.completionPhotoPath)
    }

    @Test
    fun `completeReminder returns false for unknown id`() = runBlocking {
        assertFalse(repository.completeReminder(999L, null))
    }

    @Test
    fun `setCompleted true on photo required reminder throws and keeps status`() {
        val id = reminderDao.seed(
            Reminder(
                text = "Фото",
                dueAtUtc = 1,
                requirePhotoConfirmation = true,
                createdAtUtc = 1,
            ),
        )
        assertThrows(PhotoRequiredException::class.java) {
            runBlocking { repository.setCompleted(id, true) }
        }
        assertFalse(reminderDao.snapshot().single().isCompleted)
    }

    @Test
    fun `setCompleted false clears completion photo path`() = runBlocking {
        val id = reminderDao.seed(
            Reminder(
                text = "Фото",
                dueAtUtc = 1,
                isCompleted = true,
                requirePhotoConfirmation = true,
                completionPhotoPath = "photos/reminder_1_1.jpg",
                createdAtUtc = 1,
            ),
        )
        repository.setCompleted(id, false)
        val stored = reminderDao.snapshot().single()
        assertFalse(stored.isCompleted)
        assertNull(stored.completionPhotoPath)
    }

    @Test
    fun `setCompleted true on regular reminder marks it completed`() = runBlocking {
        val id = reminderDao.seed(Reminder(text = "Обычное", dueAtUtc = 1, createdAtUtc = 1))
        repository.setCompleted(id, true)
        assertTrue(reminderDao.snapshot().single().isCompleted)
    }
}
