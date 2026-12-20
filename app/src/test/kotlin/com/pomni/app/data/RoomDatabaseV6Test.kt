package com.pomni.app.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.pomni.app.data.db.PomniDatabase
import com.pomni.app.data.db.Reminder
import com.pomni.app.data.db.resolvedCompletionPhotoPaths
import com.pomni.app.data.db.resolvedTopicIds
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

@RunWith(RobolectricTestRunner::class)
class RoomDatabaseV6Test {

    private lateinit var db: PomniDatabase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, PomniDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        if (::db.isInitialized) {
            db.close()
        }
    }

    @Test
    fun `database version is 7`() {
        assertEquals(7, db.openHelper.readableDatabase.version)
    }

    @Test
    fun `reminder round-trips completion fields including nulls`() = runBlocking {
        val withComment = db.reminderDao().insert(
            Reminder(
                text = "Готово",
                dueAtUtc = 100,
                isCompleted = true,
                completionPhotoPath = "photos/a.jpg",
                createdAtUtc = 1,
                completedAtUtc = 12345L,
                completionComment = "Сделано",
            ),
        )
        val stored = db.reminderDao().getById(withComment)!!
        assertEquals(12345L, stored.completedAtUtc)
        assertEquals("Сделано", stored.completionComment)
        assertEquals(listOf("photos/a.jpg"), stored.resolvedCompletionPhotoPaths)

        val withPhotosId = db.reminderDao().insert(
            Reminder(
                text = "Несколько фото",
                dueAtUtc = 100,
                isCompleted = true,
                completionPhotoPath = "photos/first.jpg",
                completionPhotoPaths = listOf("photos/first.jpg", "photos/second.jpg"),
                createdAtUtc = 1,
            ),
        )
        val withPhotos = db.reminderDao().getById(withPhotosId)!!
        assertEquals(listOf("photos/first.jpg", "photos/second.jpg"), withPhotos.completionPhotoPaths)
        assertEquals(listOf("photos/first.jpg", "photos/second.jpg"), withPhotos.resolvedCompletionPhotoPaths)

        val withoutComment = db.reminderDao().insert(
            Reminder(text = "Без", dueAtUtc = 100, createdAtUtc = 1),
        )
        val storedWithout = db.reminderDao().getById(withoutComment)!!
        assertNull(storedWithout.completedAtUtc)
        assertNull(storedWithout.completionComment)
        assertFalse(storedWithout.isCompleted)
    }

    @Test
    fun `topic style fields and alarm flag round-trip with defaults`() = runBlocking {
        val topicId = db.topicDao().insert(
            com.pomni.app.data.db.Topic(
                name = "Спорт",
                createdAtUtc = 1,
                iconKey = "sport",
                colorKey = "teal",
                customIconPath = "topic_icons/x.svg",
            ),
        )
        val topic = db.topicDao().getById(topicId)!!
        assertEquals("sport", topic.iconKey)
        assertEquals("teal", topic.colorKey)
        assertEquals("topic_icons/x.svg", topic.customIconPath)

        val defaultTopicId = db.topicDao().insert(
            com.pomni.app.data.db.Topic(name = "Другое", createdAtUtc = 1),
        )
        val defaultTopic = db.topicDao().getById(defaultTopicId)!!
        assertEquals("other", defaultTopic.iconKey)
        assertEquals("blue", defaultTopic.colorKey)
        assertNull(defaultTopic.customIconPath)

        val reminderId = db.reminderDao().insert(
            Reminder(text = "Будильник", dueAtUtc = 100, createdAtUtc = 1, alarmEnabled = true),
        )
        val reminder = db.reminderDao().getById(reminderId)!!
        assertEquals(true, reminder.alarmEnabled)

        val defaultReminderId = db.reminderDao().insert(
            Reminder(text = "Без будильника", dueAtUtc = 100, createdAtUtc = 1),
        )
        assertEquals(false, db.reminderDao().getById(defaultReminderId)!!.alarmEnabled)
    }

    @Test
    fun `description fields round-trip including nulls`() = runBlocking {
        val withDesc = db.reminderDao().insert(
            Reminder(
                text = "С описанием",
                dueAtUtc = 100,
                createdAtUtc = 1,
                description = "P|0|0|0KLQ_Qs",
                descriptionVoicePath = "voice_notes/a.m4a",
                descriptionVoiceDurationMs = 5000L,
            ),
        )
        val stored = db.reminderDao().getById(withDesc)!!
        assertEquals("P|0|0|0KLQ_Qs", stored.description)
        assertEquals("voice_notes/a.m4a", stored.descriptionVoicePath)
        assertEquals(5000L, stored.descriptionVoiceDurationMs)

        val plainId = db.reminderDao().insert(Reminder(text = "Без", dueAtUtc = 100, createdAtUtc = 1))
        val plain = db.reminderDao().getById(plainId)!!
        assertNull(plain.description)
        assertNull(plain.descriptionVoicePath)
        assertNull(plain.descriptionVoiceDurationMs)
    }

    @Test
    fun `topicIds list round-trips through Room`() = runBlocking {
        db.topicDao().insert(com.pomni.app.data.db.Topic(id = 2, name = "Дом", createdAtUtc = 1))
        db.topicDao().insert(com.pomni.app.data.db.Topic(id = 3, name = "Работа", createdAtUtc = 1))
        val id = db.reminderDao().insert(
            Reminder(
                text = "Несколько тем",
                dueAtUtc = 100,
                createdAtUtc = 1,
                topicId = 2,
                topicIds = listOf(2L, 5L, 7L),
            ),
        )
        val stored = db.reminderDao().getById(id)!!
        assertEquals(listOf(2L, 5L, 7L), stored.topicIds)
        assertEquals(2L, stored.resolvedTopicIds.first())

        val legacyId = db.reminderDao().insert(
            Reminder(text = "Старая", dueAtUtc = 100, topicId = 3, createdAtUtc = 1),
        )
        val legacy = db.reminderDao().getById(legacyId)!!
        assertTrue(legacy.topicIds.isEmpty())
        assertEquals(listOf(3L), legacy.resolvedTopicIds)
    }
}
