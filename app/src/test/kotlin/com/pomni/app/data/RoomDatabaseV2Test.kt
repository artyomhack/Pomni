package com.pomni.app.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.pomni.app.data.db.PomniDatabase
import com.pomni.app.data.db.Reminder
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RoomDatabaseV2Test {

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
    fun `database version is 2`() {
        assertEquals(2, db.openHelper.readableDatabase.version)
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

        val withoutComment = db.reminderDao().insert(
            Reminder(text = "Без", dueAtUtc = 100, createdAtUtc = 1),
        )
        val storedWithout = db.reminderDao().getById(withoutComment)!!
        assertNull(storedWithout.completedAtUtc)
        assertNull(storedWithout.completionComment)
        assertFalse(storedWithout.isCompleted)
    }
}
