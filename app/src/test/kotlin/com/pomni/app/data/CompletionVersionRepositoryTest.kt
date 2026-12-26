package com.pomni.app.data

import com.pomni.app.data.db.CompletionVersion
import com.pomni.app.data.db.MAX_COMPLETION_VERSIONS
import com.pomni.app.data.db.Recurrence
import com.pomni.app.data.db.Urgency
import com.pomni.app.data.db.resolvedCompletionPhotoPaths
import com.pomni.app.testutil.FakeCompletionVersionDao
import com.pomni.app.testutil.FakeReminderDao
import com.pomni.app.testutil.FakeTopicDao
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneId

class CompletionVersionRepositoryTest {

    private val zone: ZoneId = ZoneId.of("Europe/Moscow")
    private val nowMillis: Long = Instant.parse("2026-12-21T10:00:00Z").toEpochMilli()
    private val clock: Clock = Clock.fixed(Instant.ofEpochMilli(nowMillis), zone)

    private lateinit var reminderDao: FakeReminderDao
    private lateinit var versionDao: FakeCompletionVersionDao
    private lateinit var deletedFiles: MutableList<String>
    private lateinit var repository: LocalReminderRepository

    @Before
    fun setUp() {
        reminderDao = FakeReminderDao()
        versionDao = FakeCompletionVersionDao()
        deletedFiles = mutableListOf()
        repository = LocalReminderRepository(
            reminderDao = reminderDao,
            topicDao = FakeTopicDao(),
            versionDao = versionDao,
            clock = clock,
            onDeletePhotoFiles = { paths -> deletedFiles.addAll(paths) },
        )
    }

    private suspend fun newReminder(): Long = repository.createReminder(
        text = "Купить продукты",
        dueAtUtc = nowMillis + 3_600_000L,
        urgency = Urgency.NORMAL,
        topicId = null,
        recurrence = Recurrence.NONE,
        repeatDays = emptySet(),
        requirePhotoConfirmation = false,
    )

    @Test
    fun `completing creates current version and cancel keeps it without deleting photos`() = runBlocking {
        val id = newReminder()
        repository.completeReminder(id, listOf("photos/a.jpg"))
        repository.updateCompletionComment(id, "Купила всё")

        val versionsAfterComplete = repository.getVersions(id)
        assertEquals(1, versionsAfterComplete.size)
        assertTrue(versionsAfterComplete.single().isCurrent)
        assertEquals("Купила всё", versionsAfterComplete.single().completionComment)
        assertEquals(listOf("photos/a.jpg"), versionsAfterComplete.single().completionPhotoPaths)

        repository.setCompleted(id, false)

        val reminder = reminderDao.getById(id)!!
        assertFalse(reminder.isCompleted)
        assertTrue(reminder.resolvedCompletionPhotoPaths.isEmpty())
        assertNull(reminder.completionComment)
        assertNull(reminder.completedAtUtc)
        val versionsAfterCancel = repository.getVersions(id)
        assertEquals(1, versionsAfterCancel.size)
        assertEquals(listOf("photos/a.jpg"), versionsAfterCancel.single().completionPhotoPaths)
        assertEquals("Купила всё", versionsAfterCancel.single().completionComment)
        assertTrue(deletedFiles.isEmpty())

        assertTrue(repository.restoreLatestVersion(id))
        val restored = reminderDao.getById(id)!!
        assertTrue(restored.isCompleted)
        assertEquals(listOf("photos/a.jpg"), restored.resolvedCompletionPhotoPaths)
        assertEquals("Купила всё", restored.completionComment)
        assertEquals(nowMillis, restored.completedAtUtc)
    }

    @Test
    fun `restoring an older version keeps current as version and makes selected current`() = runBlocking {
        val id = newReminder()
        repository.completeReminder(id, listOf("photos/first.jpg"))
        repository.updateCompletionComment(id, "Первый раз")
        val first = repository.getVersions(id).single()

        repository.completeReminder(id, listOf("photos/second.jpg"))
        repository.updateCompletionComment(id, "Второй раз")
        val second = repository.getVersions(id).first { it.isCurrent }

        assertTrue(repository.restoreVersion(first.id))

        val reminder = reminderDao.getById(id)!!
        assertEquals(listOf("photos/first.jpg"), reminder.resolvedCompletionPhotoPaths)
        assertEquals("Первый раз", reminder.completionComment)
        val versions = repository.getVersions(id)
        assertEquals(2, versions.size)
        val restoredFirst = versions.first { it.id == first.id }
        val keptSecond = versions.first { it.id == second.id }
        assertTrue(restoredFirst.isCurrent)
        assertFalse(keptSecond.isCurrent)
        assertEquals("Второй раз", keptSecond.completionComment)
        assertEquals(listOf("photos/second.jpg"), keptSecond.completionPhotoPaths)
    }

    @Test
    fun `completing again keeps previous versions and trim stores at most ten`() = runBlocking {
        val id = newReminder()
        repeat(MAX_COMPLETION_VERSIONS + 3) { index ->
            repository.completeReminder(id, listOf("photos/$index.jpg"))
        }
        val versions = repository.getVersions(id)
        assertEquals(MAX_COMPLETION_VERSIONS, versions.size)
        assertTrue(versions.first().isCurrent)
        // Самые старые версии удалены вместе с файлами.
        assertEquals(3, deletedFiles.size)
        assertTrue(versions.none { it.completionPhotoPaths.contains("photos/0.jpg") })
    }

    @Test
    fun `deleting current version marks reminder active and promotes latest remaining`() = runBlocking {
        val id = newReminder()
        repository.completeReminder(id, listOf("photos/old.jpg"))
        val old = repository.getVersions(id).single()
        repository.completeReminder(id, listOf("photos/new.jpg"))
        val current = repository.getVersions(id).first { it.isCurrent }

        assertTrue(repository.deleteVersion(current.id))

        val reminder = reminderDao.getById(id)!!
        assertFalse(reminder.isCompleted)
        assertTrue(reminder.resolvedCompletionPhotoPaths.isEmpty())
        val versions = repository.getVersions(id)
        assertEquals(1, versions.size)
        assertEquals(old.id, versions.single().id)
        assertTrue(versions.single().isCurrent)
        assertTrue(deletedFiles.contains("photos/new.jpg"))
    }

    @Test
    fun `clear history keeps current and deletes other versions with their files`() = runBlocking {
        val id = newReminder()
        repository.completeReminder(id, listOf("photos/old.jpg"))
        repository.completeReminder(id, listOf("photos/mid.jpg"))
        repository.completeReminder(id, listOf("photos/current.jpg"))
        val current = repository.getVersions(id).first { it.isCurrent }

        val removed = repository.clearVersionHistory(id)

        assertEquals(2, removed)
        val versions = repository.getVersions(id)
        assertEquals(listOf(current.id), versions.map { it.id })
        assertTrue(versions.single().isCurrent)
        assertEquals(setOf("photos/old.jpg", "photos/mid.jpg"), deletedFiles.toSet())
        // Текущий результат напоминания не тронут.
        val reminder = reminderDao.getById(id)!!
        assertTrue(reminder.isCompleted)
        assertEquals(listOf("photos/current.jpg"), reminder.resolvedCompletionPhotoPaths)
    }

    @Test
    fun `deleting reminder removes all versions and unreferenced photos`() = runBlocking {
        val id = newReminder()
        repository.completeReminder(id, listOf("photos/old.jpg"))
        repository.completeReminder(id, listOf("photos/current.jpg"))

        repository.deleteReminder(id)

        assertTrue(versionDao.getAll().isEmpty())
        assertEquals(setOf("photos/old.jpg", "photos/current.jpg"), deletedFiles.toSet())
    }

    @Test
    fun `version rows start empty for new reminder`() = runBlocking {
        val id = newReminder()
        val versions: List<CompletionVersion> = repository.getVersions(id)
        assertTrue(versions.isEmpty())
    }

    @Test
    fun `urgent photo-confirmation reminder can be completed without photo`() = runBlocking {
        val id = repository.createReminder(
            text = "Срочное без фото",
            dueAtUtc = nowMillis + 3_600_000L,
            urgency = Urgency.URGENT,
            topicId = null,
            recurrence = Recurrence.NONE,
            repeatDays = emptySet(),
            requirePhotoConfirmation = true,
        )

        assertTrue(repository.completeReminder(id, emptyList()))

        val stored = reminderDao.getById(id)!!
        assertTrue(stored.isCompleted)
        assertTrue(stored.resolvedCompletionPhotoPaths.isEmpty())
        val version = repository.getVersions(id).single()
        assertTrue(version.isCurrent)
        assertTrue(version.completionPhotoPaths.isEmpty())
    }
}
