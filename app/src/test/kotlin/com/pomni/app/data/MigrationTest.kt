package com.pomni.app.data

import android.content.Context
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.pomni.app.data.db.MIGRATION_1_2
import com.pomni.app.data.db.MIGRATION_2_3
import com.pomni.app.data.db.MIGRATION_3_4
import com.pomni.app.data.db.MIGRATION_4_5
import com.pomni.app.data.db.MIGRATION_5_6
import com.pomni.app.data.db.MIGRATION_6_7
import com.pomni.app.data.db.MIGRATION_7_8
import com.pomni.app.data.db.MIGRATION_8_9
import com.pomni.app.data.db.PomniDatabase
import com.pomni.app.data.db.Reminder
import com.pomni.app.data.db.resolvedCompletionPhotoPaths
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
    fun `room v3 opens migrated database and reads old row with default new fields`() {
        createVersion1WithRows().close()
        helper.runMigrationsAndValidate(dbPath(), 9, true, MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9).close()

        val context = ApplicationProvider.getApplicationContext<Context>()
        val room = Room.databaseBuilder(context, PomniDatabase::class.java, dbPath())
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9)
            .allowMainThreadQueries()
            .build()
        try {
            val old = runBlocking { room.reminderDao().getById(1) }
            assertNotNull(old)
            assertEquals("Старое", old!!.text)
            assertTrue(old.isCompleted)
            assertEquals("photos/reminder_1_1.jpg", old.completionPhotoPath)
            assertEquals(listOf("photos/reminder_1_1.jpg"), old.resolvedCompletionPhotoPaths)
            assertNull(old.completedAtUtc)
            assertNull(old.completionComment)
            assertTrue(!old.alarmEnabled)
            assertNull(old.description)
            assertNull(old.descriptionVoicePath)
            assertNull(old.descriptionVoiceDurationMs)

            val topic = runBlocking { room.topicDao().getById(1) }
            assertNotNull(topic)
            assertEquals("work", topic!!.iconKey)
            assertEquals("blue", topic.colorKey)
            assertNull(topic.customIconPath)
        } finally {
            room.close()
        }
    }

    @Test
    fun `migrated database stores and reads new completion fields`() {
        createVersion1WithRows().close()
        helper.runMigrationsAndValidate(dbPath(), 9, true, MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9).close()

        val context = ApplicationProvider.getApplicationContext<Context>()
        val room = Room.databaseBuilder(context, PomniDatabase::class.java, dbPath())
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9)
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
                        alarmEnabled = true,
                        completedAtUtc = 12345L,
                        completionComment = "готово",
                    ),
                )
            }
            val fresh = runBlocking { room.reminderDao().getById(id) }
            assertNotNull(fresh)
            assertTrue(fresh!!.alarmEnabled)
            assertEquals(12345L, fresh.completedAtUtc)
            assertEquals("готово", fresh.completionComment)
        } finally {
            room.close()
        }
    }

    @Test
    fun `migration 2 to 3 preserves rows and fills topic style and alarm defaults`() {
        val db = helper.createDatabase(dbPath(), 2)
        db.execSQL("INSERT INTO topics (id, name, createdAtUtc) VALUES (1, 'Работа', 100)")
        db.execSQL("INSERT INTO topics (id, name, createdAtUtc) VALUES (2, 'Дом', 101)")
        db.execSQL("INSERT INTO topics (id, name, createdAtUtc) VALUES (3, 'Личное', 102)")
        db.execSQL("INSERT INTO topics (id, name, createdAtUtc) VALUES (4, 'Своя', 103)")
        db.execSQL(
            "INSERT INTO reminders (id, text, dueAtUtc, urgency, topicId, isCompleted, recurrence, " +
                "repeatDays, requirePhotoConfirmation, completionPhotoPath, createdAtUtc, completedAtUtc, completionComment) " +
                "VALUES (1, 'Старое', 5000, 'NORMAL', 4, 1, 'NONE', '', 1, 'photos/a.jpg', 100, 200, 'коммент')",
        )
        db.close()

        val migrated = helper.runMigrationsAndValidate(dbPath(), 3, true, MIGRATION_2_3)
        try {
            migrated.query("SELECT id, name, iconKey, colorKey, customIconPath FROM topics ORDER BY id").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("Работа", cursor.getString(1))
                assertEquals("work", cursor.getString(2))
                assertEquals("blue", cursor.getString(3))
                assertTrue(cursor.isNull(4))
                assertTrue(cursor.moveToNext())
                assertEquals("Дом", cursor.getString(1))
                assertEquals("home", cursor.getString(2))
                assertEquals("green", cursor.getString(3))
                assertTrue(cursor.moveToNext())
                assertEquals("Личное", cursor.getString(1))
                assertEquals("personal", cursor.getString(2))
                assertEquals("amber", cursor.getString(3))
                assertTrue(cursor.moveToNext())
                assertEquals("Своя", cursor.getString(1))
                assertEquals("other", cursor.getString(2))
                assertEquals("blue", cursor.getString(3))
                assertTrue(cursor.isNull(4))
            }
            migrated.query(
                "SELECT text, topicId, alarmEnabled, completionPhotoPath, completedAtUtc, completionComment FROM reminders WHERE id = 1",
            ).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("Старое", cursor.getString(0))
                assertEquals(4L, cursor.getLong(1))
                assertEquals(0, cursor.getInt(2))
                assertEquals("photos/a.jpg", cursor.getString(3))
                assertEquals(200L, cursor.getLong(4))
                assertEquals("коммент", cursor.getString(5))
            }
        } finally {
            migrated.close()
        }
    }

    @Test
    fun `migration 3 to 4 preserves rows and adds null description columns`() {
        val db = helper.createDatabase(dbPath(), 3)
        db.execSQL(
            "INSERT INTO reminders (id, text, dueAtUtc, urgency, topicId, isCompleted, recurrence, " +
                "repeatDays, requirePhotoConfirmation, alarmEnabled, completionPhotoPath, createdAtUtc, completedAtUtc, completionComment) " +
                "VALUES (1, 'Старое', 5000, 'NORMAL', NULL, 0, 'NONE', '', 1, 1, NULL, 100, NULL, NULL)",
        )
        db.close()

        val migrated = helper.runMigrationsAndValidate(dbPath(), 4, true, MIGRATION_3_4)
        try {
            migrated.query(
                "SELECT text, alarmEnabled, description, descriptionVoicePath, descriptionVoiceDurationMs FROM reminders WHERE id = 1",
            ).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("Старое", cursor.getString(0))
                assertEquals(1, cursor.getInt(1))
                assertTrue(cursor.isNull(2))
                assertTrue(cursor.isNull(3))
                assertTrue(cursor.isNull(4))
            }
        } finally {
            migrated.close()
        }
    }

    @Test
    fun `migration 4 to 5 copies single topicId into topicIds list`() {
        val db = helper.createDatabase(dbPath(), 4)
        db.execSQL(
            "INSERT INTO topics (id, name, createdAtUtc, iconKey, colorKey, customIconPath) " +
                "VALUES (4, 'Дом', 1, 'home', 'green', NULL)",
        )
        db.execSQL(
            "INSERT INTO reminders (id, text, dueAtUtc, urgency, topicId, isCompleted, recurrence, " +
                "repeatDays, requirePhotoConfirmation, alarmEnabled, description, descriptionVoicePath, " +
                "descriptionVoiceDurationMs, completionPhotoPath, createdAtUtc, completedAtUtc, completionComment) " +
                "VALUES (1, 'С темой', 5000, 'NORMAL', 4, 0, 'NONE', '', 0, 0, NULL, NULL, NULL, NULL, 100, NULL, NULL)",
        )
        db.execSQL(
            "INSERT INTO reminders (id, text, dueAtUtc, urgency, topicId, isCompleted, recurrence, " +
                "repeatDays, requirePhotoConfirmation, alarmEnabled, description, descriptionVoicePath, " +
                "descriptionVoiceDurationMs, completionPhotoPath, createdAtUtc, completedAtUtc, completionComment) " +
                "VALUES (2, 'Без темы', 5000, 'NORMAL', NULL, 0, 'NONE', '', 0, 0, NULL, NULL, NULL, NULL, 100, NULL, NULL)",
        )
        db.close()

        val migrated = helper.runMigrationsAndValidate(dbPath(), 5, true, MIGRATION_4_5)
        try {
            migrated.query("SELECT id, topicId, topicIds FROM reminders ORDER BY id").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(4L, cursor.getLong(1))
                assertEquals("4", cursor.getString(2))
                assertTrue(cursor.moveToNext())
                assertTrue(cursor.isNull(1))
                assertEquals("", cursor.getString(2))
            }
        } finally {
            migrated.close()
        }
    }

    @Test
    fun `migration 5 to 6 copies single completion photo into photo list`() {
        val db = helper.createDatabase(dbPath(), 5)
        db.execSQL(
            "INSERT INTO reminders (id, text, dueAtUtc, urgency, topicId, topicIds, isCompleted, recurrence, " +
                "repeatDays, requirePhotoConfirmation, alarmEnabled, description, descriptionVoicePath, " +
                "descriptionVoiceDurationMs, completionPhotoPath, createdAtUtc, completedAtUtc, completionComment) " +
                "VALUES (1, 'С фото', 5000, 'NORMAL', NULL, '', 1, 'NONE', '', 1, 0, NULL, NULL, NULL, " +
                "'photos/reminder_1_1.jpg', 100, 200, NULL)",
        )
        db.execSQL(
            "INSERT INTO reminders (id, text, dueAtUtc, urgency, topicId, topicIds, isCompleted, recurrence, " +
                "repeatDays, requirePhotoConfirmation, alarmEnabled, description, descriptionVoicePath, " +
                "descriptionVoiceDurationMs, completionPhotoPath, createdAtUtc, completedAtUtc, completionComment) " +
                "VALUES (2, 'Без фото', 5000, 'NORMAL', NULL, '', 0, 'NONE', '', 0, 0, NULL, NULL, NULL, " +
                "NULL, 100, NULL, NULL)",
        )
        db.close()

        val migrated = helper.runMigrationsAndValidate(dbPath(), 6, true, MIGRATION_5_6)
        try {
            migrated.query("SELECT id, completionPhotoPath, completionPhotoPaths FROM reminders ORDER BY id").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("photos/reminder_1_1.jpg", cursor.getString(1))
                assertEquals("photos/reminder_1_1.jpg", cursor.getString(2))
                assertTrue(cursor.moveToNext())
                assertTrue(cursor.isNull(1))
                assertEquals("", cursor.getString(2))
            }
        } finally {
            migrated.close()
        }
    }

    @Test
    fun `migration 6 to 7 creates completion versions for completed reminders`() {
        val db = helper.createDatabase(dbPath(), 6)
        db.execSQL(
            "INSERT INTO reminders (id, text, dueAtUtc, urgency, topicId, topicIds, isCompleted, recurrence, " +
                "repeatDays, requirePhotoConfirmation, alarmEnabled, description, descriptionVoicePath, " +
                "descriptionVoiceDurationMs, completionPhotoPath, completionPhotoPaths, createdAtUtc, " +
                "completedAtUtc, completionComment) " +
                "VALUES (1, 'С фото', 5000, 'NORMAL', NULL, '', 1, 'NONE', '', 1, 0, NULL, NULL, NULL, " +
                "'photos/a.jpg', 'photos/a.jpg,photos/b.jpg', 100, 700, 'Готово')",
        )
        db.execSQL(
            "INSERT INTO reminders (id, text, dueAtUtc, urgency, topicId, topicIds, isCompleted, recurrence, " +
                "repeatDays, requirePhotoConfirmation, alarmEnabled, description, descriptionVoicePath, " +
                "descriptionVoiceDurationMs, completionPhotoPath, completionPhotoPaths, createdAtUtc, " +
                "completedAtUtc, completionComment) " +
                "VALUES (2, 'Активное', 6000, 'NORMAL', NULL, '', 0, 'NONE', '', 0, 0, NULL, NULL, NULL, " +
                "NULL, '', 100, NULL, NULL)",
        )
        db.close()

        val migrated = helper.runMigrationsAndValidate(dbPath(), 7, true, MIGRATION_6_7)
        try {
            migrated.query(
                "SELECT reminderId, completedAtUtc, dueAtUtc, completionComment, completionPhotoPaths, isCurrent " +
                    "FROM completion_versions ORDER BY reminderId",
            ).use { cursor ->
                assertEquals(1, cursor.count)
                assertTrue(cursor.moveToFirst())
                assertEquals(1L, cursor.getLong(0))
                assertEquals(700L, cursor.getLong(1))
                assertEquals(5000L, cursor.getLong(2))
                assertEquals("Готово", cursor.getString(3))
                assertEquals("photos/a.jpg,photos/b.jpg", cursor.getString(4))
                assertEquals(1, cursor.getInt(5))
            }
        } finally {
            migrated.close()
        }
    }

    @Test
    fun `migration 7 to 8 adds nullable deletedAtUtc`() {
        val db = helper.createDatabase(dbPath(), 7)
        db.execSQL(
            "INSERT INTO reminders (id, text, dueAtUtc, urgency, topicId, topicIds, isCompleted, recurrence, " +
                "repeatDays, requirePhotoConfirmation, alarmEnabled, description, descriptionVoicePath, " +
                "descriptionVoiceDurationMs, completionPhotoPath, completionPhotoPaths, createdAtUtc, " +
                "completedAtUtc, completionComment) " +
                "VALUES (1, 'Старое', 5000, 'NORMAL', NULL, '', 0, 'NONE', '', 0, 0, NULL, NULL, NULL, " +
                "NULL, '', 100, NULL, NULL)",
        )
        db.close()

        val migrated = helper.runMigrationsAndValidate(dbPath(), 8, true, MIGRATION_7_8)
        try {
            migrated.query("SELECT deletedAtUtc FROM reminders WHERE id = 1").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertTrue(cursor.isNull(0))
            }
        } finally {
            migrated.close()
        }
    }

    @Test
    fun `migration 8 to 9 adds nullable advanceReminderMinutes`() {
        val db = helper.createDatabase(dbPath(), 8)
        db.execSQL(
            "INSERT INTO reminders (id, text, dueAtUtc, urgency, topicId, topicIds, isCompleted, recurrence, " +
                "repeatDays, requirePhotoConfirmation, alarmEnabled, description, descriptionVoicePath, " +
                "descriptionVoiceDurationMs, completionPhotoPath, completionPhotoPaths, createdAtUtc, " +
                "completedAtUtc, completionComment, deletedAtUtc) " +
                "VALUES (1, 'Старое', 5000, 'NORMAL', NULL, '', 0, 'NONE', '', 0, 0, NULL, NULL, NULL, " +
                "NULL, '', 100, NULL, NULL, NULL)",
        )
        db.close()

        val migrated = helper.runMigrationsAndValidate(dbPath(), 9, true, MIGRATION_8_9)
        try {
            migrated.query("SELECT advanceReminderMinutes FROM reminders WHERE id = 1").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertTrue(cursor.isNull(0))
            }
        } finally {
            migrated.close()
        }
    }
}
