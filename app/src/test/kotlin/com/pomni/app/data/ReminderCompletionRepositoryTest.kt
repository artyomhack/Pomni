package com.pomni.app.data

import com.pomni.app.data.db.Reminder
import com.pomni.app.data.db.Urgency
import com.pomni.app.testutil.FakeCompletionVersionDao
import com.pomni.app.testutil.FakeReminderDao
import com.pomni.app.testutil.FakeTopicDao
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

class ReminderCompletionRepositoryTest {

    private val nowMillis = 1_700_000_000_000L
    private val clock: Clock = Clock.fixed(Instant.ofEpochMilli(nowMillis), ZoneOffset.UTC)

    private lateinit var reminderDao: FakeReminderDao
    private lateinit var topicDao: FakeTopicDao
    private lateinit var repository: LocalReminderRepository

    @Before
    fun setUp() {
        reminderDao = FakeReminderDao()
        topicDao = FakeTopicDao()
        repository = LocalReminderRepository(reminderDao, topicDao, FakeCompletionVersionDao(), clock)
    }

    @Test
    fun `completeReminder with photo sets completedAt from clock and clears comment`() = runBlocking {
        val id = reminderDao.seed(
            Reminder(
                text = "Прибраться",
                dueAtUtc = 1,
                requirePhotoConfirmation = true,
                completionComment = "старый",
                createdAtUtc = 1,
            ),
        )

        assertTrue(repository.completeReminder(id, "photos/reminder_1_1.jpg"))

        val stored = reminderDao.snapshot().single()
        assertTrue(stored.isCompleted)
        assertEquals("photos/reminder_1_1.jpg", stored.completionPhotoPath)
        assertEquals(nowMillis, stored.completedAtUtc)
        assertNull(stored.completionComment)
    }

    @Test
    fun `completeReminder without photo for photo required reminder throws and keeps completion fields`() {
        val id = reminderDao.seed(
            Reminder(
                text = "Фото",
                dueAtUtc = 1,
                requirePhotoConfirmation = true,
                completionComment = "был",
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
        assertNull(stored.completedAtUtc)
        assertEquals("был", stored.completionComment)
    }

    @Test
    fun `setCompleted true sets completedAt from clock and clears comment`() = runBlocking {
        val id = reminderDao.seed(
            Reminder(text = "Обычное", dueAtUtc = 1, completionComment = "старый", createdAtUtc = 1),
        )

        repository.setCompleted(id, true)

        val stored = reminderDao.snapshot().single()
        assertTrue(stored.isCompleted)
        assertEquals(nowMillis, stored.completedAtUtc)
        assertNull(stored.completionPhotoPath)
        assertNull(stored.completionComment)
    }

    @Test
    fun `repeating completion updates timestamp and clears previous comment`() = runBlocking {
        val id = reminderDao.seed(
            Reminder(
                text = "Повторно",
                dueAtUtc = 1,
                isCompleted = true,
                completedAtUtc = 123L,
                completionComment = "прежний",
                createdAtUtc = 1,
            ),
        )

        repository.setCompleted(id, true)

        val stored = reminderDao.snapshot().single()
        assertEquals(nowMillis, stored.completedAtUtc)
        assertNull(stored.completionComment)
    }

    @Test
    fun `setCompleted false clears photo completedAt and comment`() = runBlocking {
        val id = reminderDao.seed(
            Reminder(
                text = "Фото",
                dueAtUtc = 1,
                isCompleted = true,
                requirePhotoConfirmation = true,
                completionPhotoPath = "photos/a.jpg",
                createdAtUtc = 1,
                completedAtUtc = 555L,
                completionComment = "коммент",
            ),
        )

        repository.setCompleted(id, false)

        val stored = reminderDao.snapshot().single()
        assertFalse(stored.isCompleted)
        assertNull(stored.completionPhotoPath)
        assertNull(stored.completedAtUtc)
        assertNull(stored.completionComment)
    }

    @Test
    fun `setCompleted false for unknown id is no-op`() = runBlocking {
        reminderDao.seed(Reminder(text = "Обычное", dueAtUtc = 1, createdAtUtc = 1))
        val before = reminderDao.snapshot()

        repository.setCompleted(999L, false)

        assertEquals(before, reminderDao.snapshot())
    }

    @Test
    fun `updateCompletionComment trims text and keeps other fields`() = runBlocking {
        val original = Reminder(
            id = 7,
            text = "Отчёт",
            dueAtUtc = 42,
            urgency = Urgency.IMPORTANT,
            isCompleted = true,
            requirePhotoConfirmation = true,
            completionPhotoPath = "photos/x.jpg",
            createdAtUtc = 7,
            completedAtUtc = 555L,
            completionComment = null,
        )
        reminderDao.seed(original)

        repository.updateCompletionComment(7, "  текст  ")

        assertEquals(original.copy(completionComment = "текст"), reminderDao.snapshot().single())
    }

    @Test
    fun `updateCompletionComment stores null for null blank and whitespace`() = runBlocking {
        val id = reminderDao.seed(
            Reminder(text = "X", dueAtUtc = 1, isCompleted = true, completionComment = "было", createdAtUtc = 1),
        )

        repository.updateCompletionComment(id, null)
        assertNull(reminderDao.snapshot().single().completionComment)

        repository.updateCompletionComment(id, "  снова  ")
        assertEquals("снова", reminderDao.snapshot().single().completionComment)

        repository.updateCompletionComment(id, "")
        assertNull(reminderDao.snapshot().single().completionComment)

        repository.updateCompletionComment(id, "  снова  ")
        repository.updateCompletionComment(id, "   ")
        assertNull(reminderDao.snapshot().single().completionComment)
    }

    @Test
    fun `updateCompletionComment for unknown id is no-op`() = runBlocking {
        reminderDao.seed(
            Reminder(text = "X", dueAtUtc = 1, isCompleted = true, completionComment = "было", createdAtUtc = 1),
        )
        val before = reminderDao.snapshot()

        repository.updateCompletionComment(999L, "текст")

        assertEquals(before, reminderDao.snapshot())
    }

    @Test
    fun `completeReminder stores normalized list of photo paths and syncs legacy field`() = runBlocking {
        val id = reminderDao.seed(
            Reminder(text = "Фото", dueAtUtc = 1, requirePhotoConfirmation = true, createdAtUtc = 1),
        )

        assertTrue(
            repository.completeReminder(
                id,
                listOf(" photos/a.jpg ", "photos/b.jpg", "photos/a.jpg"),
            ),
        )

        val stored = reminderDao.snapshot().single()
        assertEquals(listOf("photos/a.jpg", "photos/b.jpg"), stored.completionPhotoPaths)
        assertEquals("photos/a.jpg", stored.completionPhotoPath)
    }

    @Test
    fun `completeReminder rejects more than five photos and keeps reminder active`() {
        val id = reminderDao.seed(
            Reminder(text = "Фото", dueAtUtc = 1, requirePhotoConfirmation = true, createdAtUtc = 1),
        )
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking {
                repository.completeReminder(id, (1..6).map { "photos/$it.jpg" })
            }
        }
        val stored = reminderDao.snapshot().single()
        assertFalse(stored.isCompleted)
        assertTrue(stored.completionPhotoPaths.isEmpty())
    }

    @Test
    fun `setCompleted false clears multiple completion photos`() = runBlocking {
        val id = reminderDao.seed(
            Reminder(
                text = "Фото",
                dueAtUtc = 1,
                isCompleted = true,
                completionPhotoPath = "photos/a.jpg",
                completionPhotoPaths = listOf("photos/a.jpg", "photos/b.jpg"),
                createdAtUtc = 1,
                completedAtUtc = 555L,
            ),
        )

        repository.setCompleted(id, false)

        val stored = reminderDao.snapshot().single()
        assertFalse(stored.isCompleted)
        assertNull(stored.completionPhotoPath)
        assertTrue(stored.completionPhotoPaths.isEmpty())
    }
}
