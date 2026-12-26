package com.pomni.app.data

import com.pomni.app.data.db.Recurrence
import com.pomni.app.data.db.Urgency
import com.pomni.app.data.db.resolvedCompletionPhotoPaths
import com.pomni.app.testutil.FakeCompletionVersionDao
import com.pomni.app.testutil.FakeReminderDao
import com.pomni.app.testutil.FakeTopicDao
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneId

class SoftDeleteRepositoryTest {

    private val zone: ZoneId = ZoneId.of("Europe/Moscow")
    private val nowMillis: Long = Instant.parse("2026-12-21T10:00:00Z").toEpochMilli()
    private val clock: Clock = Clock.fixed(Instant.ofEpochMilli(nowMillis), zone)
    private val dayMs = 24L * 60L * 60L * 1000L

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

    private suspend fun newReminder(text: String = "Купить продукты"): Long = repository.createReminder(
        text = text,
        dueAtUtc = nowMillis + 3_600_000L,
        urgency = Urgency.NORMAL,
        topicId = null,
        recurrence = Recurrence.NONE,
        repeatDays = emptySet(),
        requirePhotoConfirmation = false,
    )

    @Test
    fun `soft delete moves reminder to deleted and restore brings it back`() = runBlocking {
        val id = newReminder()
        repository.softDeleteReminder(id)

        assertTrue(repository.observeActive().first().isEmpty())
        assertEquals(listOf(id), repository.observeDeleted().first().map { it.id })
        assertEquals(nowMillis, reminderDao.getById(id)!!.deletedAtUtc)

        repository.restoreDeletedReminder(id)

        assertEquals(listOf(id), repository.observeActive().first().map { it.id })
        assertTrue(repository.observeDeleted().first().isEmpty())
        assertNull(reminderDao.getById(id)!!.deletedAtUtc)
    }

    @Test
    fun `soft deleting completed reminder keeps versions and photos until restore`() = runBlocking {
        val id = newReminder()
        repository.completeReminder(id, listOf("photos/done.jpg"))
        repository.softDeleteReminder(id)

        assertTrue(repository.observeActive().first().isEmpty())
        assertTrue(repository.observeCompleted().first().isEmpty())
        assertEquals(listOf(id), repository.observeDeleted().first().map { it.id })
        assertTrue(deletedFiles.isEmpty())

        repository.restoreDeletedReminder(id)

        val restored = repository.observeCompleted().first().single()
        assertEquals(id, restored.id)
        assertEquals(listOf("photos/done.jpg"), restored.resolvedCompletionPhotoPaths)
        assertEquals(1, repository.getVersions(id).size)
        assertTrue(deletedFiles.isEmpty())
    }

    @Test
    fun `permanent delete removes versions and unreferenced photos`() = runBlocking {
        val id = newReminder()
        repository.completeReminder(id, listOf("photos/done.jpg"))
        repository.softDeleteReminder(id)

        repository.deleteReminderPermanently(id)

        assertNull(reminderDao.getById(id))
        assertTrue(repository.getVersions(id).isEmpty())
        assertEquals(listOf("photos/done.jpg"), deletedFiles)
    }

    @Test
    fun `clear trash and purge expired remove old deleted reminders only`() = runBlocking {
        val oldId = newReminder("Старое")
        val freshId = newReminder("Новое")
        repository.softDeleteReminder(oldId)
        // Сдвигаем время удаления старого напоминания на 40 дней назад.
        val old = reminderDao.getById(oldId)!!
        reminderDao.update(old.copy(deletedAtUtc = nowMillis - 40 * dayMs))
        repository.softDeleteReminder(freshId)

        val purged = repository.purgeExpiredDeleted(retentionDays = 30, nowMillis = nowMillis)
        assertEquals(1, purged)
        assertNull(reminderDao.getById(oldId))
        assertNotNull(reminderDao.getById(freshId))

        val cleared = repository.clearDeletedReminders()
        assertEquals(1, cleared)
        assertTrue(repository.observeDeleted().first().isEmpty())
        assertFalse(reminderDao.snapshot().any { it.id == freshId })
    }
}
