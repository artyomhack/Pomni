package com.pomni.app.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.pomni.app.data.db.PomniDatabase
import com.pomni.app.data.db.Reminder
import com.pomni.app.data.db.Topic
import com.pomni.app.data.db.Urgency
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BackupManagerTest {

    @Test
    fun `export and restore round trip restores reminders topics files and settings`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, PomniDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val settings = AppSettings(context)
            settings.setTheme(AppTheme.DARK)
            settings.setTimeFormat(TimeFormat.HOURS_12)

            val photoDir = File(context.filesDir, PhotoStore.PHOTOS_DIR).apply { mkdirs() }
            File(photoDir, "backup_test_photo.jpg").writeBytes(byteArrayOf(1, 2, 3))
            val iconDir = File(context.filesDir, TopicIconStore.TOPIC_ICONS_DIR).apply { mkdirs() }
            File(iconDir, "backup_test_icon.png").writeBytes(byteArrayOf(4, 5))

            db.topicDao().insertAll(
                listOf(
                    Topic(
                        id = 1L,
                        name = "Дом",
                        createdAtUtc = 10L,
                        iconKey = "home",
                        colorKey = "green",
                        customIconPath = "topic_icons/backup_test_icon.png",
                    ),
                ),
            )
            db.reminderDao().insertAll(
                listOf(
                    Reminder(
                        id = 5L,
                        text = "Купить продукты",
                        dueAtUtc = 123_456L,
                        urgency = Urgency.IMPORTANT,
                        topicId = 1L,
                        topicIds = listOf(1L),
                        description = DescriptionCodec.encode(
                            listOf(DescriptionBlock.ChecklistItem("Хлеб", checked = true)),
                        ),
                        completionPhotoPath = "photos/backup_test_photo.jpg",
                        completionPhotoPaths = listOf("photos/backup_test_photo.jpg"),
                        createdAtUtc = 1L,
                    ),
                ),
            )
            var restoredCalled = false
            val manager = BackupManager(context, db, settings) { restoredCalled = true }

            val output = ByteArrayOutputStream()
            manager.exportToStream(output)

            db.reminderDao().deleteAll()
            db.topicDao().deleteAll()
            File(context.filesDir, "photos/backup_test_photo.jpg").delete()
            File(context.filesDir, "topic_icons/backup_test_icon.png").delete()
            settings.setTheme(AppTheme.LIGHT)
            settings.setTimeFormat(TimeFormat.HOURS_24)

            val result = manager.restoreFromStream(ByteArrayInputStream(output.toByteArray()))

            assertEquals(1, result.reminders)
            assertEquals(1, result.topics)
            assertEquals(2, result.files)
            val topic = db.topicDao().getAll().single()
            assertEquals("Дом", topic.name)
            assertEquals("topic_icons/backup_test_icon.png", topic.customIconPath)
            val reminder = db.reminderDao().getAll().single()
            assertEquals("Купить продукты", reminder.text)
            assertEquals(Urgency.IMPORTANT, reminder.urgency)
            assertEquals(listOf(1L), reminder.topicIds)
            assertEquals(listOf("photos/backup_test_photo.jpg"), reminder.completionPhotoPaths)
            val decoded = DescriptionCodec.decode(reminder.description)
                .filterIsInstance<DescriptionBlock.ChecklistItem>()
            assertEquals(listOf("Хлеб"), decoded.map { it.text })
            assertTrue(decoded.single().checked)
            assertTrue(
                File(context.filesDir, "photos/backup_test_photo.jpg").readBytes()
                    .contentEquals(byteArrayOf(1, 2, 3)),
            )
            assertTrue(File(context.filesDir, "topic_icons/backup_test_icon.png").exists())
            assertEquals(AppTheme.DARK, settings.theme.value)
            assertEquals(TimeFormat.HOURS_12, settings.timeFormat.value)
            assertTrue(restoredCalled)
        } finally {
            db.close()
        }
    }

    @Test
    fun `backup restores completion versions and their photo files`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, PomniDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val photoDir = File(context.filesDir, PhotoStore.PHOTOS_DIR).apply { mkdirs() }
            File(photoDir, "version_old.jpg").writeBytes(byteArrayOf(7, 8))
            File(photoDir, "version_new.jpg").writeBytes(byteArrayOf(9, 10))

            db.reminderDao().insertAll(
                listOf(
                    Reminder(
                        id = 7L,
                        text = "Купить продукты",
                        dueAtUtc = 1000L,
                        isCompleted = true,
                        completionPhotoPath = "photos/version_new.jpg",
                        completionPhotoPaths = listOf("photos/version_new.jpg"),
                        createdAtUtc = 1L,
                        completedAtUtc = 2000L,
                        completionComment = "Новый результат",
                    ),
                ),
            )
            db.completionVersionDao().insertAll(
                listOf(
                    com.pomni.app.data.db.CompletionVersion(
                        id = 11L,
                        reminderId = 7L,
                        completedAtUtc = 1500L,
                        dueAtUtc = 900L,
                        completionComment = "Старый результат",
                        completionPhotoPaths = listOf("photos/version_old.jpg"),
                        isCurrent = false,
                    ),
                    com.pomni.app.data.db.CompletionVersion(
                        id = 12L,
                        reminderId = 7L,
                        completedAtUtc = 2000L,
                        dueAtUtc = 1000L,
                        completionComment = "Новый результат",
                        completionPhotoPaths = listOf("photos/version_new.jpg"),
                        isCurrent = true,
                    ),
                ),
            )
            val manager = BackupManager(context, db, AppSettings(context))
            val output = ByteArrayOutputStream()
            manager.exportToStream(output)

            db.completionVersionDao().deleteAll()
            db.reminderDao().deleteAll()
            File(context.filesDir, "photos/version_old.jpg").delete()
            File(context.filesDir, "photos/version_new.jpg").delete()

            val result = manager.restoreFromStream(ByteArrayInputStream(output.toByteArray()))

            assertEquals(1, result.reminders)
            assertEquals(2, result.files)
            val versions = db.completionVersionDao().getForReminder(7L)
            assertEquals(2, versions.size)
            val current = versions.first { it.isCurrent }
            assertEquals("Новый результат", current.completionComment)
            assertEquals(listOf("photos/version_new.jpg"), current.completionPhotoPaths)
            val old = versions.first { !it.isCurrent }
            assertEquals("Старый результат", old.completionComment)
            assertEquals(listOf("photos/version_old.jpg"), old.completionPhotoPaths)
            assertTrue(File(context.filesDir, "photos/version_old.jpg").exists())
            assertTrue(File(context.filesDir, "photos/version_new.jpg").exists())
        } finally {
            db.close()
        }
    }

    @Test
    fun `legacy v6 backup without versions seeds current version for completed reminder`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, PomniDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val photoDir = File(context.filesDir, PhotoStore.PHOTOS_DIR).apply { mkdirs() }
            File(photoDir, "legacy.jpg").writeBytes(byteArrayOf(1, 2))
            val manifest = org.json.JSONObject().apply {
                put("format", BackupManager.FORMAT_NAME)
                put("formatVersion", BackupManager.FORMAT_VERSION)
                put("databaseVersion", 6)
                put("topics", org.json.JSONArray())
                put(
                    "reminders",
                    org.json.JSONArray().put(
                        org.json.JSONObject().apply {
                            put("id", 3L)
                            put("text", "Старое выполненное")
                            put("dueAtUtc", 500L)
                            put("urgency", "NORMAL")
                            put("topicIds", org.json.JSONArray())
                            put("isCompleted", true)
                            put("recurrence", "NONE")
                            put("repeatDays", org.json.JSONArray())
                            put("requirePhotoConfirmation", false)
                            put("alarmEnabled", false)
                            put("completionPhotoPaths", org.json.JSONArray().put("photos/legacy.jpg"))
                            put("createdAtUtc", 1L)
                            put("completedAtUtc", 700L)
                            put("completionComment", "Готово")
                        },
                    ),
                )
            }
            val zipBytes = ByteArrayOutputStream().also { out ->
                java.util.zip.ZipOutputStream(out).use { zip ->
                    zip.putNextEntry(java.util.zip.ZipEntry("manifest.json"))
                    zip.write(manifest.toString().toByteArray(Charsets.UTF_8))
                    zip.closeEntry()
                    zip.putNextEntry(java.util.zip.ZipEntry("files/photos/legacy.jpg"))
                    zip.write(byteArrayOf(1, 2))
                    zip.closeEntry()
                }
            }.toByteArray()

            val manager = BackupManager(context, db, AppSettings(context))
            val result = manager.restoreFromStream(ByteArrayInputStream(zipBytes))

            assertEquals(1, result.reminders)
            val versions = db.completionVersionDao().getForReminder(3L)
            assertEquals(1, versions.size)
            val version = versions.single()
            assertTrue(version.isCurrent)
            assertEquals(700L, version.completedAtUtc)
            assertEquals("Готово", version.completionComment)
            assertEquals(listOf("photos/legacy.jpg"), version.completionPhotoPaths)
        } finally {
            db.close()
        }
    }

    @Test
    fun `invalid backup file is rejected`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, PomniDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val manager = BackupManager(context, db, AppSettings(context))
            val result = runCatching {
                manager.restoreFromStream(ByteArrayInputStream("not a zip".toByteArray()))
            }
            assertTrue(result.isFailure)
        } finally {
            db.close()
        }
    }
}
