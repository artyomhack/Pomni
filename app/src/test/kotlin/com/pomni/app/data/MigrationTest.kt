package com.pomni.app.data

import android.content.Context
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.pomni.app.data.db.MIGRATION_1_2
import com.pomni.app.data.db.PomniDatabase
import com.pomni.app.data.db.Reminder
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MigrationTest {

    // На Windows Robolectric SupportSQLiteDriver сравнивает имя БД после последнего '/', а
    // getDatabasePath(...).absolutePath содержит '\' — передаём полный путь как имя БД,
    // тогда openHelper.getDatabaseName() совпадает с запрошенным путём.
    private fun dbPath(): String =
        ApplicationProvider.getApplicationContext<Context>().getDatabasePath("migration-test.db").absolutePath

    @get:Rule
    val helper: MigrationTestHelper by lazy {
        MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), PomniDatabase::class.java)
    }

    private fun createVersion1WithRows(): SupportSQLiteDatabase {
        val db = helper.createDatabase(dbPath(), 1)
        db.execSQL("INSERT INTO topics (id, name, createdAtUtc) VALUES (1, 'Работа', 100)")
        db.execSQL(
            "INSERT INTO reminders (id, text, dueAtUtc, urgency, topicId, isCompleted, recurrence, " +
                "repeatDays, requirePhotoConfirmation, completionPhotoPath, createdAtUtc) " +
                "VALUES (1, 'Старое', 5000, 'NORMAL', 1, 1, 'NONE', '', 0, 'photos/reminder_1_1.jpg', 100)",
        )
        return db
    }

    @Test
    fun `migration 1 to 2 preserves existing rows and adds nullable columns`() {
        createVersion1WithRows().close()

        val db = helper.runMigrationsAndValidate(dbPath(), 2, true, MIGRATION_1_2)

        db.query("SELECT id, text, isCompleted, completionPhotoPath, completedAtUtc, completionComment FROM reminders").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(1L, cursor.getLong(0))
            assertEquals("Старое", cursor.getString(1))
            assertEquals(1, cursor.getInt(2))
            assertEquals("photos/reminder_1_1.jpg", cursor.getString(3))
            assertTrue(cursor.isNull(4))
            assertTrue(cursor.isNull(5))
            assertEquals(1, cursor.count)
        }
        db.query("SELECT id, name, createdAtUtc FROM topics").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(1L, cursor.getLong(0))
            assertEquals("Работа", cursor.getString(1))
            assertEquals(100L, cursor.getLong(2))
        }
        db.close()
    }

    @Test
    fun `room v2 opens migrated database and reads old row with null completion fields`() {
        createVersion1WithRows().close()
        helper.runMigrationsAndValidate(dbPath(), 2, true, MIGRATION_1_2).close()

        val context = ApplicationProvider.getApplicationContext<Context>()
        val room = Room.databaseBuilder(context, PomniDatabase::class.java, dbPath())
            .addMigrations(MIGRATION_1_2)
            .allowMainThreadQueries()
            .build()
        try {
            val old = runBlocking { room.reminderDao().getById(1) }
            assertNotNull(old)
            assertEquals("Старое", old!!.text)
            assertTrue(old.isCompleted)
            assertEquals("photos/reminder_1_1.jpg", old.completionPhotoPath)
            assertNull(old.completedAtUtc)
            assertNull(old.completionComment)
        } finally {
            room.close()
        }
    }

    @Test
    fun `migrated database stores and reads new completion fields`() {
        createVersion1WithRows().close()
        helper.runMigrationsAndValidate(dbPath(), 2, true, MIGRATION_1_2).close()

        val context = ApplicationProvider.getApplicationContext<Context>()
        val room = Room.databaseBuilder(context, PomniDatabase::class.java, dbPath())
            .addMigrations(MIGRATION_1_2)
            .allowMainThreadQueries()
            .build()
        try {
            val id = runBlocking {
                room.reminderDao().insert(
                    Reminder(
                        text = "Новое",
                        dueAtUtc = 9000,
                        isCompleted = true,
                        createdAtUtc = 200,
                        completedAtUtc = 12345L,
                        completionComment = "готово",
                    ),
                )
            }
            val fresh = runBlocking { room.reminderDao().getById(id) }
            assertNotNull(fresh)
            assertEquals(12345L, fresh!!.completedAtUtc)
            assertEquals("готово", fresh.completionComment)
        } finally {
            room.close()
        }
    }
}
