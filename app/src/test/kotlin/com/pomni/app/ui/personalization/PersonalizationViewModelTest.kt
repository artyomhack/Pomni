package com.pomni.app.ui.personalization

import android.graphics.Bitmap
import android.net.Uri
import com.pomni.app.data.CustomIconError
import com.pomni.app.data.CustomIconResult
import com.pomni.app.data.TopicColorKeys
import com.pomni.app.data.TopicIconKeys
import com.pomni.app.data.TopicIconStorage
import com.pomni.app.data.db.Topic
import com.pomni.app.testutil.FakeReminderRepository
import com.pomni.app.testutil.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Clock
import java.time.Instant
import java.time.ZoneId

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class PersonalizationViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private class FakeTopicIconStorage : TopicIconStorage {
        var saveResult: CustomIconResult = CustomIconResult.Saved("topic_icons/new.png")
        val deleted = mutableListOf<String?>()
        val pickedUris = mutableListOf<Uri>()

        override suspend fun saveFromUri(uri: Uri): CustomIconResult {
            pickedUris += uri
            return saveResult
        }

        override suspend fun loadBitmap(relativePath: String, targetPx: Int): Bitmap? = null

        override fun delete(relativePath: String?) {
            deleted += relativePath
        }
    }

    private val clock: Clock = Clock.fixed(Instant.ofEpochMilli(50_000L), ZoneId.of("Europe/Moscow"))
    private lateinit var repository: FakeReminderRepository
    private lateinit var storage: FakeTopicIconStorage
    private lateinit var viewModel: PersonalizationViewModel

    @Before
    fun setUp() {
        repository = FakeReminderRepository(clock)
        storage = FakeTopicIconStorage()
        viewModel = PersonalizationViewModel(repository, storage)
    }

    private fun advance() = mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()

    private fun editor() = viewModel.editor.value

    private fun uri(path: String = "icon.png"): Uri = Uri.parse("content://test/$path")

    @Test
    fun `openCreate starts with default style and saves valid topic`() {
        viewModel.openCreate()
        assertEquals("", editor()!!.name)
        assertEquals(TopicIconKeys.OTHER, editor()!!.iconKey)
        assertEquals(TopicColorKeys.BLUE, editor()!!.colorKey)
        assertNull(editor()!!.customIconPath)

        viewModel.onNameChange("  Спорт ")
        viewModel.onIconSelect(TopicIconKeys.SPORT)
        viewModel.onColorSelect(TopicColorKeys.TEAL)
        viewModel.save()
        advance()

        assertNull(editor())
        val saved = repository.currentTopics().single()
        assertEquals("Спорт", saved.name)
        assertEquals(TopicIconKeys.SPORT, saved.iconKey)
        assertEquals(TopicColorKeys.TEAL, saved.colorKey)
        assertNull(saved.customIconPath)
        assertEquals(listOf(saved), viewModel.topics.value)
    }

    @Test
    fun `save reports name validation errors`() {
        viewModel.openCreate()
        viewModel.onNameChange("   ")
        viewModel.save()
        advance()
        assertEquals(TopicEditorError.EMPTY_NAME, editor()!!.error)
        assertFalse(editor()!!.isSaving)

        viewModel.onNameChange("x".repeat(51))
        viewModel.save()
        advance()
        assertEquals(TopicEditorError.NAME_TOO_LONG, editor()!!.error)

        repository.seedTopics(Topic(id = 1, name = "Работа", createdAtUtc = 1))
        viewModel.onNameChange(" работа ")
        viewModel.save()
        advance()
        assertEquals(TopicEditorError.DUPLICATE_NAME, editor()!!.error)
    }

    @Test
    fun `openEdit loads fields and updates topic`() {
        repository.seedTopics(
            Topic(id = 7, name = "Дом", createdAtUtc = 1, iconKey = TopicIconKeys.HOME, colorKey = TopicColorKeys.GREEN),
        )
        viewModel.openEdit(repository.currentTopics().single())
        assertEquals(7L, editor()!!.topicId)
        assertEquals("Дом", editor()!!.name)
        assertEquals(TopicIconKeys.HOME, editor()!!.iconKey)
        assertEquals(TopicColorKeys.GREEN, editor()!!.colorKey)

        viewModel.onNameChange("Квартира")
        viewModel.onColorSelect(TopicColorKeys.RED)
        viewModel.save()
        advance()

        assertNull(editor())
        val updated = repository.currentTopics().single()
        assertEquals("Квартира", updated.name)
        assertEquals(TopicIconKeys.HOME, updated.iconKey)
        assertEquals(TopicColorKeys.RED, updated.colorKey)
    }

    @Test
    fun `custom icon pick stores path and save persists it`() {
        storage.saveResult = CustomIconResult.Saved("topic_icons/new.png")
        viewModel.openCreate()
        viewModel.onNameChange("Хобби")
        viewModel.onCustomIconPicked(uri())
        advance()

        assertEquals(TopicIconKeys.CUSTOM, editor()!!.iconKey)
        assertEquals("topic_icons/new.png", editor()!!.customIconPath)
        assertEquals(listOf(uri()), storage.pickedUris)

        viewModel.save()
        advance()

        val saved = repository.currentTopics().single()
        assertEquals(TopicIconKeys.CUSTOM, saved.iconKey)
        assertEquals("topic_icons/new.png", saved.customIconPath)
        assertTrue(storage.deleted.isEmpty())
    }

    @Test
    fun `custom icon rejection maps to editor error and keeps previous icon`() {
        storage.saveResult = CustomIconResult.Rejected(CustomIconError.FILE_TOO_LARGE)
        viewModel.openCreate()
        viewModel.onIconSelect(TopicIconKeys.WORK)
        viewModel.onCustomIconPicked(uri())
        advance()

        assertEquals(TopicEditorError.ICON_FILE_TOO_LARGE, editor()!!.error)
        assertEquals(TopicIconKeys.WORK, editor()!!.iconKey)
        assertNull(editor()!!.customIconPath)

        storage.saveResult = CustomIconResult.Rejected(CustomIconError.DIMENSIONS_TOO_LARGE)
        viewModel.onCustomIconPicked(uri())
        advance()
        assertEquals(TopicEditorError.ICON_DIMENSIONS_TOO_LARGE, editor()!!.error)
    }

    @Test
    fun `picking second custom icon deletes unsaved first one`() {
        viewModel.openCreate()
        storage.saveResult = CustomIconResult.Saved("topic_icons/a.png")
        viewModel.onCustomIconPicked(uri("a.png"))
        advance()
        storage.saveResult = CustomIconResult.Saved("topic_icons/b.png")
        viewModel.onCustomIconPicked(uri("b.png"))
        advance()

        assertEquals("topic_icons/b.png", editor()!!.customIconPath)
        assertEquals(listOf<String?>("topic_icons/a.png"), storage.deleted.filterNotNull())
    }

    @Test
    fun `selecting built-in icon deletes unsaved custom file`() {
        viewModel.openCreate()
        storage.saveResult = CustomIconResult.Saved("topic_icons/a.png")
        viewModel.onCustomIconPicked(uri())
        advance()

        viewModel.onIconSelect(TopicIconKeys.HOME)

        assertEquals(TopicIconKeys.HOME, editor()!!.iconKey)
        assertNull(editor()!!.customIconPath)
        assertTrue(storage.deleted.contains("topic_icons/a.png"))
    }

    @Test
    fun `close editor removes unsaved custom file but keeps original`() {
        viewModel.openCreate()
        storage.saveResult = CustomIconResult.Saved("topic_icons/a.png")
        viewModel.onCustomIconPicked(uri())
        advance()
        viewModel.closeEditor()
        assertTrue(storage.deleted.contains("topic_icons/a.png"))

        storage.deleted.clear()
        repository.seedTopics(
            Topic(
                id = 1,
                name = "Своя",
                createdAtUtc = 1,
                iconKey = TopicIconKeys.CUSTOM,
                colorKey = TopicColorKeys.BLUE,
                customIconPath = "topic_icons/original.png",
            ),
        )
        viewModel.openEdit(repository.currentTopics().single())
        viewModel.closeEditor()
        assertTrue(storage.deleted.isEmpty())
    }

    @Test
    fun `saving topic with replaced custom icon deletes old file`() {
        repository.seedTopics(
            Topic(
                id = 1,
                name = "Своя",
                createdAtUtc = 1,
                iconKey = TopicIconKeys.CUSTOM,
                colorKey = TopicColorKeys.BLUE,
                customIconPath = "topic_icons/original.png",
            ),
        )
        viewModel.openEdit(repository.currentTopics().single())
        storage.saveResult = CustomIconResult.Saved("topic_icons/new.png")
        viewModel.onCustomIconPicked(uri())
        advance()
        viewModel.save()
        advance()

        assertEquals("topic_icons/new.png", repository.currentTopics().single().customIconPath)
        assertTrue(storage.deleted.contains("topic_icons/original.png"))
        assertFalse(storage.deleted.contains("topic_icons/new.png"))
    }

    @Test
    fun `switching from custom to built-in deletes old file on save`() {
        repository.seedTopics(
            Topic(
                id = 1,
                name = "Своя",
                createdAtUtc = 1,
                iconKey = TopicIconKeys.CUSTOM,
                colorKey = TopicColorKeys.BLUE,
                customIconPath = "topic_icons/original.png",
            ),
        )
        viewModel.openEdit(repository.currentTopics().single())
        viewModel.onIconSelect(TopicIconKeys.OTHER)
        viewModel.save()
        advance()

        assertNull(repository.currentTopics().single().customIconPath)
        assertTrue(storage.deleted.contains("topic_icons/original.png"))
    }

    @Test
    fun `delete flow removes topic and its custom file`() {
        repository.seedTopics(
            Topic(
                id = 1,
                name = "Своя",
                createdAtUtc = 1,
                iconKey = TopicIconKeys.CUSTOM,
                colorKey = TopicColorKeys.BLUE,
                customIconPath = "topic_icons/original.png",
            ),
        )
        viewModel.requestDelete(repository.currentTopics().single())
        assertEquals(1L, viewModel.deleteTarget.value?.id)
        viewModel.dismissDelete()
        assertNull(viewModel.deleteTarget.value)
        assertTrue(repository.currentTopics().isNotEmpty())

        viewModel.requestDelete(repository.currentTopics().single())
        viewModel.confirmDelete()
        advance()

        assertNull(viewModel.deleteTarget.value)
        assertTrue(repository.currentTopics().isEmpty())
        assertTrue(storage.deleted.contains("topic_icons/original.png"))
    }
}
