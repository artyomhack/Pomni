package com.pomni.app.data

import com.pomni.app.data.db.Topic
import com.pomni.app.testutil.FakeCompletionVersionDao
import com.pomni.app.testutil.FakeReminderDao
import com.pomni.app.testutil.FakeTopicDao
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneId

class LocalReminderRepositoryTopicTest {

    private val clock: Clock = Clock.fixed(Instant.ofEpochMilli(10_000L), ZoneId.of("Europe/Moscow"))
    private lateinit var topicDao: FakeTopicDao
    private lateinit var repository: LocalReminderRepository

    @Before
    fun setUp() {
        topicDao = FakeTopicDao()
        repository = LocalReminderRepository(FakeReminderDao(), topicDao, FakeCompletionVersionDao(), clock)
    }

    @Test
    fun `ensureDefaultTopics creates styled defaults once`() = runBlocking {
        repository.ensureDefaultTopics()
        repository.ensureDefaultTopics()

        val topics = topicDao.snapshot().associateBy { it.name }
        assertEquals(3, topics.size)
        assertEquals(TopicIconKeys.WORK, topics.getValue("Работа").iconKey)
        assertEquals(TopicColorKeys.BLUE, topics.getValue("Работа").colorKey)
        assertEquals(TopicIconKeys.HOME, topics.getValue("Дом").iconKey)
        assertEquals(TopicColorKeys.GREEN, topics.getValue("Дом").colorKey)
        assertEquals(TopicIconKeys.PERSONAL, topics.getValue("Личное").iconKey)
        assertEquals(TopicColorKeys.AMBER, topics.getValue("Личное").colorKey)
    }

    @Test
    fun `createTopic trims name and stores icon color and custom path`() = runBlocking {
        val result = repository.createTopic(
            name = "  Спорт  ",
            iconKey = TopicIconKeys.CUSTOM,
            colorKey = TopicColorKeys.TEAL,
            customIconPath = "topic_icons/abc.svg",
        )

        assertTrue(result is TopicSaveResult.Saved)
        val stored = topicDao.snapshot().single()
        assertEquals((result as TopicSaveResult.Saved).id, stored.id)
        assertEquals("Спорт", stored.name)
        assertEquals(TopicIconKeys.CUSTOM, stored.iconKey)
        assertEquals(TopicColorKeys.TEAL, stored.colorKey)
        assertEquals("topic_icons/abc.svg", stored.customIconPath)
        assertEquals(10_000L, stored.createdAtUtc)
    }

    @Test
    fun `createTopic clears custom path for built-in icon`() = runBlocking {
        repository.createTopic(
            name = "Дом",
            iconKey = TopicIconKeys.HOME,
            colorKey = TopicColorKeys.GREEN,
            customIconPath = "topic_icons/old.png",
        )

        assertNull(topicDao.snapshot().single().customIconPath)
    }

    @Test
    fun `createTopic rejects invalid input`() = runBlocking {
        assertEquals(
            TopicSaveResult.EmptyName,
            repository.createTopic("   ", TopicIconKeys.HOME, TopicColorKeys.BLUE, null),
        )
        assertEquals(
            TopicSaveResult.NameTooLong,
            repository.createTopic("x".repeat(TOPIC_NAME_MAX_LENGTH + 1), TopicIconKeys.HOME, TopicColorKeys.BLUE, null),
        )
        assertEquals(
            TopicSaveResult.InvalidIcon,
            repository.createTopic("Тема", "unknown", TopicColorKeys.BLUE, null),
        )
        assertEquals(
            TopicSaveResult.InvalidIcon,
            repository.createTopic("Тема", TopicIconKeys.CUSTOM, TopicColorKeys.BLUE, null),
        )
        assertEquals(
            TopicSaveResult.InvalidColor,
            repository.createTopic("Тема", TopicIconKeys.HOME, "unknown", null),
        )
        assertTrue(topicDao.snapshot().isEmpty())
    }

    @Test
    fun `createTopic rejects duplicate name ignoring case`() = runBlocking {
        topicDao.seed(Topic(id = 1, name = "Работа", createdAtUtc = 1))

        val result = repository.createTopic("  работа ", TopicIconKeys.WORK, TopicColorKeys.BLUE, null)

        assertEquals(TopicSaveResult.DuplicateName, result)
        assertEquals(1, topicDao.snapshot().size)
    }

    @Test
    fun `updateTopic changes fields and keeps createdAt`() = runBlocking {
        topicDao.seed(Topic(id = 5, name = "Старая", createdAtUtc = 123, iconKey = TopicIconKeys.OTHER, colorKey = TopicColorKeys.BLUE))

        val result = repository.updateTopic(
            id = 5,
            name = " Новая ",
            iconKey = TopicIconKeys.FINANCE,
            colorKey = TopicColorKeys.OLIVE,
            customIconPath = null,
        )

        assertEquals(TopicSaveResult.Saved(5), result)
        val stored = topicDao.snapshot().single()
        assertEquals("Новая", stored.name)
        assertEquals(TopicIconKeys.FINANCE, stored.iconKey)
        assertEquals(TopicColorKeys.OLIVE, stored.colorKey)
        assertEquals(123, stored.createdAtUtc)
    }

    @Test
    fun `updateTopic returns NotFound and rejects duplicate of other topic`() = runBlocking {
        topicDao.seed(Topic(id = 1, name = "Работа", createdAtUtc = 1))
        topicDao.seed(Topic(id = 2, name = "Дом", createdAtUtc = 2))

        assertEquals(
            TopicSaveResult.NotFound,
            repository.updateTopic(99, "X", TopicIconKeys.HOME, TopicColorKeys.BLUE, null),
        )
        assertEquals(
            TopicSaveResult.DuplicateName,
            repository.updateTopic(2, "работа", TopicIconKeys.HOME, TopicColorKeys.BLUE, null),
        )
        assertEquals(
            TopicSaveResult.Saved(1),
            repository.updateTopic(1, "РАБОТА", TopicIconKeys.WORK, TopicColorKeys.BLUE, null),
        )
    }

    @Test
    fun `deleteTopic removes topic`() = runBlocking {
        topicDao.seed(Topic(id = 3, name = "Лишняя", createdAtUtc = 1))

        repository.deleteTopic(3)

        assertTrue(topicDao.snapshot().isEmpty())
    }

    @Test
    fun `getOrCreateTopic creates topic with default style`() = runBlocking {
        val id = repository.getOrCreateTopic(" Новая ")

        val stored = topicDao.snapshot().single()
        assertEquals(id, stored.id)
        assertEquals("Новая", stored.name)
        assertEquals(TopicIconKeys.OTHER, stored.iconKey)
        assertEquals(TopicColorKeys.BLUE, stored.colorKey)
        assertNull(stored.customIconPath)
    }
}
