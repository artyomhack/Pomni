package com.pomni.app.data

import android.content.Context
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.pomni.app.buildPomniDatabase
import com.pomni.app.data.db.PomniDatabase
import com.pomni.app.data.db.resolvedCompletionPhotoPaths
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AppContainerMigrationTest {

    @get:Rule
    val helper: MigrationTestHelper by lazy {
        MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), PomniDatabase::class.java)
    }

    @Test
    fun `production database builder registers migrations and reads legacy row`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val databaseName = "container-migration-test.db"
        val path = context.getDatabasePath(databaseName).absolutePath
        val v1 = helper.createDatabase(path, 1)
        v1.execSQL(
            "INSERT INTO reminders (id, text, dueAtUtc, urgency, topicId, isCompleted, recurrence, " +
                "repeatDays, requirePhotoConfirmation, completionPhotoPath, createdAtUtc) " +
                "VALUES (1, 'Старое', 5000, 'NORMAL', NULL, 1, 'NONE', '', 0, 'photos/reminder_1_1.jpg', 100)",
        )
        v1.close()

        val db = buildPomniDatabase(context, databaseName)
        try {
            val old = db.reminderDao().getById(1)
            assertNotNull(old)
            assertEquals("Старое", old!!.text)
            assertNull(old.completedAtUtc)
            assertNull(old.completionComment)
            assertEquals(6, db.openHelper.readableDatabase.version)
            assertEquals(false, old.alarmEnabled)
            assertNull(old.description)
            assertEquals(listOf("photos/reminder_1_1.jpg"), old.resolvedCompletionPhotoPaths)
        } finally {
            db.close()
        }
    }
}
