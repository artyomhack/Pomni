package com.pomni.app.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.pomni.app.data.db.PomniDatabase
import com.pomni.app.data.db.Recurrence
import com.pomni.app.data.db.Reminder
import com.pomni.app.data.db.ReminderDao
import com.pomni.app.data.db.Topic
import com.pomni.app.data.db.TopicDao
import com.pomni.app.data.db.Urgency
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.DayOfWeek

@RunWith(RobolectricTestRunner::class)
class RoomDatabaseTest {

    private lateinit var db: PomniDatabase
    private lateinit var reminderDao: ReminderDao
    private lateinit var topicDao: TopicDao

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, PomniDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        reminderDao = db.reminderDao()
        topicDao = db.topicDao()
    }

    @After
    fun tearDown() {
        if (::db.isInitialized) {
            db.close()
        }
    }

    @Test
    fun `observeActive returns active reminders sorted by dueAt ascending`() = runBlocking {
        val late = reminderDao.insert(Reminder(text = "позже", dueAtUtc = 3000, createdAtUtc = 1))
        val early = reminderDao.insert(Reminder(text = "раньше", dueAtUtc = 1000, createdAtUtc = 1))
        val mid = reminderDao.insert(Reminder(text = "середина", dueAtUtc = 2000, createdAtUtc = 1))
        reminderDao.insert(Reminder(text = "готово", dueAtUtc = 500, isCompleted = true, createdAtUtc = 1))

        assertEquals(listOf(early, mid, late), reminderDao.observeActive().first().map { it.id })
    }

    @Test
    fun `observeCompleted returns completed reminders sorted by dueAt ascending`() = runBlocking {
        val laterCompleted =
            reminderDao.insert(Reminder(text = "позже", dueAtUtc = 2000, isCompleted = true, createdAtUtc = 1))
        val earlierCompleted =
            reminderDao.insert(Reminder(text = "раньше", dueAtUtc = 1000, isCompleted = true, createdAtUtc = 1))
        reminderDao.insert(Reminder(text = "активное", dueAtUtc = 500, createdAtUtc = 1))

        assertEquals(
            listOf(earlierCompleted, laterCompleted),
            reminderDao.observeCompleted().first().map { it.id },
        )
    }

    @Test
    fun `insert assigns id and round-trips all fields including enums and repeat days`() = runBlocking {
        val topicId = topicDao.insert(Topic(name = "Работа", createdAtUtc = 1))
        val reminder = Reminder(
            text = "Отчёт",
            dueAtUtc = 1_700_000_000_000L,
            urgency = Urgency.URGENT,
            topicId = topicId,
            isCompleted = false,
            recurrence = Recurrence.CUSTOM_DAYS,
            repeatDays = setOf(DayOfWeek.MONDAY, DayOfWeek.FRIDAY),
            requirePhotoConfirmation = true,
            completionPhotoPath = "photos/reminder_1_1700000000000.jpg",
            createdAtUtc = 1_600_000_000_000L,
        )
        val id = reminderDao.insert(reminder)
        assertTrue(id > 0)
        assertEquals(reminder.copy(id = id), reminderDao.getById(id))
    }

    @Test
    fun `update overwrites all fields`() = runBlocking {
        val id = reminderDao.insert(Reminder(text = "Старое", dueAtUtc = 100, createdAtUtc = 1))
        val original = reminderDao.getById(id)!!
        val updated = original.copy(
            text = "Новое",
            dueAtUtc = 9000,
            urgency = Urgency.IMPORTANT,
            recurrence = Recurrence.WEEKLY,
            repeatDays = emptySet(),
        )
        reminderDao.update(updated)
        assertEquals(updated, reminderDao.getById(id))
    }

    @Test
    fun `setCompleted moves reminder between active and completed`() = runBlocking {
        val id = reminderDao.insert(Reminder(text = "X", dueAtUtc = 100, createdAtUtc = 1))

        reminderDao.setCompleted(id, true)
        assertTrue(reminderDao.getById(id)!!.isCompleted)
        assertEquals(listOf(id), reminderDao.observeCompleted().first().map { it.id })
        assertTrue(reminderDao.observeActive().first().isEmpty())

        reminderDao.setCompleted(id, false)
        assertFalse(reminderDao.getById(id)!!.isCompleted)
        assertEquals(listOf(id), reminderDao.observeActive().first().map { it.id })
        assertTrue(reminderDao.observeCompleted().first().isEmpty())
    }

    @Test
    fun `deleteById removes reminder`() = runBlocking {
        val id = reminderDao.insert(Reminder(text = "Удалить", dueAtUtc = 100, createdAtUtc = 1))
        reminderDao.deleteById(id)
        assertNull(reminderDao.getById(id))
        assertTrue(reminderDao.observeActive().first().isEmpty())
    }

    @Test
    fun `getActive returns only not completed reminders`() = runBlocking {
        val active = reminderDao.insert(Reminder(text = "Активное", dueAtUtc = 100, createdAtUtc = 1))
        reminderDao.insert(Reminder(text = "Готово", dueAtUtc = 200, isCompleted = true, createdAtUtc = 1))
        assertEquals(listOf(active), reminderDao.getActive().map { it.id })
    }

    @Test
    fun `topic insert ignores duplicate name`() = runBlocking {
        val first = topicDao.insert(Topic(name = "Работа", createdAtUtc = 1))
        val second = topicDao.insert(Topic(name = "Работа", createdAtUtc = 2))
        assertTrue(first > 0)
        assertEquals(-1L, second)
        assertEquals(1, topicDao.observeAll().first().size)
    }

    @Test
    fun `findByName and getById return topic or null`() = runBlocking {
        val id = topicDao.insert(Topic(name = "Дом", createdAtUtc = 5))
        assertEquals(id, topicDao.findByName("Дом")?.id)
        assertEquals(id, topicDao.getById(id)?.id)
        assertNull(topicDao.findByName("Нет такой"))
        assertNull(topicDao.getById(999L))
    }
}
