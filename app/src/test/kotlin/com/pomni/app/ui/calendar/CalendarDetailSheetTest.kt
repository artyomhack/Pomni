package com.pomni.app.ui.calendar

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.test.core.app.ApplicationProvider
import com.pomni.app.data.CustomIconError
import com.pomni.app.data.CustomIconResult
import com.pomni.app.data.DescriptionBlock
import com.pomni.app.data.DescriptionCodec
import com.pomni.app.data.PhotoStore
import com.pomni.app.data.TopicIconStorage
import com.pomni.app.data.VoiceNoteStore
import com.pomni.app.data.db.Recurrence
import com.pomni.app.data.db.Reminder
import com.pomni.app.data.db.Urgency
import com.pomni.app.ui.theme.PomniTheme
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CalendarDetailSheetTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var photoStore: PhotoStore
    private lateinit var voiceStore: VoiceNoteStore
    private val iconStore = object : TopicIconStorage {
        override suspend fun saveFromUri(uri: Uri): CustomIconResult = CustomIconResult.Rejected(CustomIconError.INVALID_IMAGE)
        override suspend fun loadBitmap(relativePath: String, targetPx: Int): Bitmap? = null
        override fun delete(relativePath: String?) = Unit
    }
    private val zone: ZoneId = ZoneId.of("Europe/Moscow")
    private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        photoStore = PhotoStore(context)
        voiceStore = VoiceNoteStore(context)
    }

    private fun createPhoto(reminderId: Long, timestamp: Long): String {
        val file = photoStore.newPhotoFile(reminderId, timestamp)
        val bitmap = Bitmap.createBitmap(32, 24, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.BLUE)
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        return photoStore.toRelativePath(file)
    }

    private fun scrollSheetBy(deltaY: Float) {
        composeRule.onNodeWithTag("calendar_detail_sheet")
            .performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, deltaY) }
        composeRule.waitForIdle()
    }

    @Test
    fun `completed sheet shows photos description comment and actions`() {
        val photo1 = createPhoto(1L, 101L)
        val photo2 = createPhoto(1L, 102L)
        var edited = false
        var deleted = false
        var returnedToActive = false
        var savedPhoto: String? = null
        val reminder = Reminder(
            id = 1L,
            text = "Прогулка",
            dueAtUtc = 1_700_000_000_000L,
            urgency = Urgency.IMPORTANT,
            isCompleted = true,
            description = DescriptionCodec.encode(listOf(DescriptionBlock.Paragraph("Описание прогулки"))),
            completionPhotoPath = photo1,
            completionPhotoPaths = listOf(photo1, photo2),
            createdAtUtc = 1L,
            completedAtUtc = 1_700_000_100_000L,
            completionComment = "Было здорово",
        )
        composeRule.setContent {
            PomniTheme {
                CalendarDetailSheet(
                    reminder = reminder,
                    isCompleted = true,
                    photoStore = photoStore,
                    voiceNoteStore = voiceStore,
                    zone = zone,
                    timeFormatter = timeFormatter,
                    topics = emptyList(),
                    iconStore = iconStore,
                    onSaveComment = {},
                    onDescriptionChange = {},
                    onEdit = { edited = true },
                    onDelete = { deleted = true },
                    onComplete = {},
                    onSavePhoto = { path -> savedPhoto = path; true },
                    onDismiss = {},
                    onReturnToActive = { returnedToActive = true },
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("calendar_detail_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("calendar_detail_status_text").assertTextEquals("Выполнено")
        composeRule.onNodeWithTag("calendar_detail_title").assertTextEquals("Прогулка")
        composeRule.onNodeWithTag("calendar_detail_relative").assertTextEquals("Опоздание на 1 мин")
        composeRule.onNodeWithTag("calendar_detail_photo_counter").assertTextEquals("1 / 2")

        scrollSheetBy(400f)
        composeRule.onNodeWithTag("calendar_detail_photo").assertIsDisplayed()
        composeRule.onNodeWithTag("calendar_detail_description").assertExists()
        composeRule.onNodeWithTag("calendar_detail_comment").assertTextContains("Было здорово")

        scrollSheetBy(200f)
        composeRule.onNodeWithTag("calendar_detail_save_photo").performClick()
        composeRule.waitForIdle()
        assertEquals(photo1, savedPhoto)
        composeRule.onNodeWithTag("calendar_photo_save_result").assertExists()
        composeRule.onNodeWithTag("calendar_detail_complete").assertDoesNotExist()

        // У выполненного нет редактирования и удаления — только возврат в активные.
        composeRule.onNodeWithTag("calendar_detail_edit").assertDoesNotExist()
        composeRule.onNodeWithTag("calendar_detail_delete").assertDoesNotExist()
        assertTrue(!edited)
        assertTrue(!deleted)

        composeRule.onNodeWithTag("calendar_detail_return_active").performClick()
        composeRule.waitForIdle()
        assertTrue(returnedToActive)
    }

    @Test
    fun `sheet content scrolls with vertical swipe starting on photo`() {
        val photo1 = createPhoto(3L, 201L)
        val reminder = Reminder(
            id = 3L,
            text = "С фото",
            dueAtUtc = 1_700_000_000_000L,
            isCompleted = true,
            completionPhotoPath = photo1,
            completionPhotoPaths = listOf(photo1),
            createdAtUtc = 1L,
            completedAtUtc = 1_700_000_100_000L,
            completionComment = "Комментарий",
        )
        composeRule.setContent {
            PomniTheme {
                CalendarDetailSheet(
                    reminder = reminder,
                    isCompleted = true,
                    photoStore = photoStore,
                    voiceNoteStore = voiceStore,
                    zone = zone,
                    timeFormatter = timeFormatter,
                    topics = emptyList(),
                    iconStore = iconStore,
                    onSaveComment = {},
                    onDescriptionChange = {},
                    onEdit = {},
                    onDelete = {},
                    onComplete = {},
                    onSavePhoto = { true },
                    onDismiss = {},
                )
            }
        }
        composeRule.waitForIdle()
        scrollSheetBy(350f)
        composeRule.onNodeWithTag("calendar_detail_photo").performTouchInput {
            swipe(
                start = Offset(centerX, centerY),
                end = Offset(centerX, centerY - 150f),
                durationMillis = 500,
            )
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("calendar_detail_sheet").assertIsDisplayed()
        val scrollRange = composeRule.onNodeWithTag("calendar_detail_sheet")
            .fetchSemanticsNode()
            .config[SemanticsProperties.VerticalScrollAxisRange]
        assertTrue(scrollRange.value() > 350f)
    }

    @Test
    fun `save photo shows progress while saving and result after completion`() {
        val photo1 = createPhoto(4L, 301L)
        val gate = CompletableDeferred<Boolean>()
        var calledPath: String? = null
        val reminder = Reminder(
            id = 4L,
            text = "Сохранение",
            dueAtUtc = 1_700_000_000_000L,
            isCompleted = true,
            completionPhotoPath = photo1,
            completionPhotoPaths = listOf(photo1),
            createdAtUtc = 1L,
            completedAtUtc = 1_700_000_100_000L,
        )
        composeRule.setContent {
            PomniTheme {
                CalendarDetailSheet(
                    reminder = reminder,
                    isCompleted = true,
                    photoStore = photoStore,
                    voiceNoteStore = voiceStore,
                    zone = zone,
                    timeFormatter = timeFormatter,
                    topics = emptyList(),
                    iconStore = iconStore,
                    onSaveComment = {},
                    onDescriptionChange = {},
                    onEdit = {},
                    onDelete = {},
                    onComplete = {},
                    onSavePhoto = { path ->
                        calledPath = path
                        gate.await()
                    },
                    onDismiss = {},
                )
            }
        }
        composeRule.waitForIdle()
        scrollSheetBy(600f)
        composeRule.onNodeWithTag("calendar_detail_save_photo").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodes(hasTestTag("calendar_save_photo_progress"))
                .fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(photo1, calledPath)

        gate.complete(true)
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodes(hasTestTag("calendar_photo_save_result"))
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("calendar_photo_save_result").assertExists()
        composeRule.onNodeWithTag("calendar_save_photo_progress").assertDoesNotExist()
    }

    @Test
    fun `planned sheet shows hero meta actions and completes without photo`() {
        var edited = false
        var deleted = false
        var completed = false
        val reminder = Reminder(
            id = 2L,
            text = "Купить подарок маме",
            dueAtUtc = Instant.parse("2026-12-20T10:20:00Z").toEpochMilli(),
            urgency = Urgency.URGENT,
            recurrence = Recurrence.DAILY,
            alarmEnabled = true,
            isCompleted = false,
            createdAtUtc = 1L,
        )
        composeRule.setContent {
            PomniTheme {
                CalendarDetailSheet(
                    reminder = reminder,
                    isCompleted = false,
                    photoStore = photoStore,
                    voiceNoteStore = voiceStore,
                    zone = zone,
                    timeFormatter = timeFormatter,
                    topics = emptyList(),
                    iconStore = iconStore,
                    onSaveComment = {},
                    onDescriptionChange = {},
                    onEdit = { edited = true },
                    onDelete = { deleted = true },
                    onComplete = { completed = true },
                    onSavePhoto = { true },
                    onDismiss = {},
                    nowMillis = Instant.parse("2026-12-20T07:00:00Z").toEpochMilli(),
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("calendar_detail_status_text").assertTextEquals("Запланировано")
        composeRule.onNodeWithTag("calendar_detail_date").assertTextEquals("Воскресенье, 20 декабря")
        composeRule.onNodeWithTag("calendar_detail_time").assertTextEquals("13:20")
        composeRule.onNodeWithTag("calendar_detail_relative").assertTextEquals("Через 3 ч 20 мин")
        composeRule.onNodeWithTag("calendar_detail_title").assertTextEquals("Купить подарок маме")
        composeRule.onNodeWithText("Каждый день").assertExists()
        composeRule.onNodeWithText("Будильник").assertExists()
        composeRule.onNodeWithTag("calendar_detail_save_photo").assertDoesNotExist()

        composeRule.onNodeWithTag("calendar_detail_complete").assertTextEquals("Выполнить")
        composeRule.onNodeWithTag("calendar_detail_complete").performClick()
        composeRule.waitForIdle()
        assertTrue(completed)

        composeRule.onNodeWithTag("calendar_detail_edit").performClick()
        composeRule.waitForIdle()
        assertTrue(edited)

        composeRule.onNodeWithTag("calendar_detail_delete").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("calendar_detail_delete_confirm").performClick()
        composeRule.waitForIdle()
        assertTrue(deleted)
    }

    @Test
    fun `expand button opens fullscreen photo viewer and close hides it`() {
        val photo1 = createPhoto(8L, 401L)
        val reminder = Reminder(
            id = 8L,
            text = "Фото",
            dueAtUtc = 1_700_000_000_000L,
            isCompleted = true,
            completionPhotoPath = photo1,
            completionPhotoPaths = listOf(photo1),
            createdAtUtc = 1L,
            completedAtUtc = 1_700_000_100_000L,
        )
        composeRule.setContent {
            PomniTheme {
                CalendarDetailSheet(
                    reminder = reminder,
                    isCompleted = true,
                    photoStore = photoStore,
                    voiceNoteStore = voiceStore,
                    zone = zone,
                    timeFormatter = timeFormatter,
                    topics = emptyList(),
                    iconStore = iconStore,
                    onSaveComment = {},
                    onDescriptionChange = {},
                    onEdit = {},
                    onDelete = {},
                    onComplete = {},
                    onSavePhoto = { true },
                    onDismiss = {},
                )
            }
        }
        composeRule.waitForIdle()
        scrollSheetBy(400f)
        composeRule.onNodeWithTag("calendar_detail_photo_expand").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("photo_fullscreen").assertIsDisplayed()
        composeRule.onNodeWithTag("photo_fullscreen_close").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("photo_fullscreen").assertDoesNotExist()
    }

    @Test
    fun `completed sheet shows subtasks separately and they are read-only`() {
        var savedDescription: String? = null
        val reminder = Reminder(
            id = 7L,
            text = "С подзадачами",
            dueAtUtc = 1_700_000_000_000L,
            isCompleted = true,
            description = DescriptionCodec.encode(
                listOf(
                    DescriptionBlock.ChecklistItem("Цветы", checked = false),
                    DescriptionBlock.Paragraph("Заметка"),
                    DescriptionBlock.ChecklistItem("Сертификат", checked = true),
                ),
            ),
            createdAtUtc = 1L,
            completedAtUtc = 1_700_000_100_000L,
        )
        composeRule.setContent {
            PomniTheme {
                CalendarDetailSheet(
                    reminder = reminder,
                    isCompleted = true,
                    photoStore = photoStore,
                    voiceNoteStore = voiceStore,
                    zone = zone,
                    timeFormatter = timeFormatter,
                    topics = emptyList(),
                    iconStore = iconStore,
                    onSaveComment = {},
                    onDescriptionChange = { savedDescription = it },
                    onEdit = {},
                    onDelete = {},
                    onComplete = {},
                    onSavePhoto = { true },
                    onDismiss = {},
                )
            }
        }
        composeRule.waitForIdle()
        scrollSheetBy(350f)
        composeRule.onNodeWithTag("calendar_detail_subtasks").assertExists()
        composeRule.onNodeWithTag("calendar_detail_description").assertExists()

        composeRule.onNodeWithTag("calendar_detail_subtask_checkbox_0")
            .assert(SemanticsMatcher.keyNotDefined(SemanticsActions.OnClick))
        assertNull(savedDescription)
    }

    @Test
    fun `completed sheet saves comment inline without closing`() {
        var savedComment: String? = null
        var dismissed = false
        val reminder = Reminder(
            id = 6L,
            text = "С комментарием",
            dueAtUtc = 1_700_000_000_000L,
            isCompleted = true,
            createdAtUtc = 1L,
            completedAtUtc = 1_700_000_100_000L,
            completionComment = "Старый",
        )
        composeRule.setContent {
            PomniTheme {
                CalendarDetailSheet(
                    reminder = reminder,
                    isCompleted = true,
                    photoStore = photoStore,
                    voiceNoteStore = voiceStore,
                    zone = zone,
                    timeFormatter = timeFormatter,
                    topics = emptyList(),
                    iconStore = iconStore,
                    onSaveComment = { savedComment = it },
                    onDescriptionChange = {},
                    onEdit = {},
                    onDelete = {},
                    onComplete = {},
                    onSavePhoto = { true },
                    onDismiss = { dismissed = true },
                )
            }
        }
        composeRule.waitForIdle()
        scrollSheetBy(2000f)
        composeRule.onNodeWithTag("calendar_detail_comment").performTextReplacement("Новый")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("calendar_detail_comment_save").performClick()
        composeRule.waitForIdle()

        assertEquals("Новый", savedComment)
        composeRule.onNodeWithTag("calendar_detail_sheet").assertIsDisplayed()
        assertTrue(!dismissed)
    }

    @Test
    fun `planned sheet with photo confirmation shows camera meta and complete with photo action`() {
        var completed = false
        val reminder = Reminder(
            id = 5L,
            text = "Срочное с фото",
            dueAtUtc = 1_700_000_000_000L,
            requirePhotoConfirmation = true,
            isCompleted = false,
            createdAtUtc = 1L,
        )
        composeRule.setContent {
            PomniTheme {
                CalendarDetailSheet(
                    reminder = reminder,
                    isCompleted = false,
                    photoStore = photoStore,
                    voiceNoteStore = voiceStore,
                    zone = zone,
                    timeFormatter = timeFormatter,
                    topics = emptyList(),
                    iconStore = iconStore,
                    onSaveComment = {},
                    onDescriptionChange = {},
                    onEdit = {},
                    onDelete = {},
                    onComplete = { completed = true },
                    onSavePhoto = { true },
                    onDismiss = {},
                    nowMillis = 1_700_000_000_000L,
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Нужно фото").assertExists()
        composeRule.onNodeWithTag("calendar_detail_complete").assertTextEquals("Выполнить с фото")
        composeRule.onNodeWithTag("calendar_detail_complete").performClick()
        composeRule.waitForIdle()
        assertTrue(completed)
    }

    private fun completedReminder(id: Long = 9L, recurrence: Recurrence = Recurrence.NONE) = Reminder(
        id = id,
        text = "Купить продукты",
        dueAtUtc = 1_700_000_000_000L,
        isCompleted = true,
        recurrence = recurrence,
        createdAtUtc = 1L,
        completedAtUtc = 1_700_000_100_000L,
        completionComment = "Текущая заметка",
    )

    @Test
    fun `history lists versions and restores selected version after confirmation`() {
        var restoredId: Long? = null
        val photo = createPhoto(9L, 101L)
        val versions = listOf(
            com.pomni.app.data.db.CompletionVersion(
                id = 21L,
                reminderId = 9L,
                completedAtUtc = 1_700_000_100_000L,
                dueAtUtc = 1_700_000_000_000L,
                completionComment = "Текущая заметка",
                completionPhotoPaths = listOf(photo),
                isCurrent = true,
            ),
            com.pomni.app.data.db.CompletionVersion(
                id = 22L,
                reminderId = 9L,
                completedAtUtc = 1_699_000_000_000L,
                dueAtUtc = 1_699_000_000_000L,
                completionComment = "Старая заметка",
                isCurrent = false,
            ),
        )
        composeRule.setContent {
            PomniTheme {
                CalendarDetailSheet(
                    reminder = completedReminder(),
                    isCompleted = true,
                    photoStore = photoStore,
                    voiceNoteStore = voiceStore,
                    zone = zone,
                    timeFormatter = timeFormatter,
                    topics = emptyList(),
                    iconStore = iconStore,
                    onSaveComment = {},
                    onDescriptionChange = {},
                    onEdit = {},
                    onDelete = {},
                    onComplete = {},
                    onSavePhoto = { true },
                    onDismiss = {},
                    versions = versions,
                    onRestoreVersion = { restoredId = it },
                )
            }
        }
        composeRule.waitForIdle()
        scrollSheetBy(3000f)

        composeRule.onNodeWithTag("version_history").assertExists()
        composeRule.onNodeWithTag("version_current_badge", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithText("2 версии").assertExists()

        composeRule.onNodeWithTag("version_card_22").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("version_view").assertExists()
        composeRule.onNodeWithTag("version_view_heading").assertTextEquals("Версия без фото")
        composeRule.onNodeWithTag("version_view_comment").assertTextEquals("Старая заметка")

        composeRule.onNodeWithTag("version_view_restore").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("version_restore_confirm").assertExists()
        composeRule.onNodeWithTag("version_restore_confirm").performClick()
        composeRule.waitForIdle()

        assertEquals(22L, restoredId)
        composeRule.onNodeWithTag("version_view").assertDoesNotExist()
    }

    @Test
    fun `version view deletes version after confirmation`() {
        var deletedId: Long? = null
        val versions = listOf(
            com.pomni.app.data.db.CompletionVersion(
                id = 31L,
                reminderId = 9L,
                completedAtUtc = 1_700_000_100_000L,
                dueAtUtc = 1_700_000_000_000L,
                isCurrent = true,
            ),
        )
        composeRule.setContent {
            PomniTheme {
                CalendarDetailSheet(
                    reminder = completedReminder(),
                    isCompleted = true,
                    photoStore = photoStore,
                    voiceNoteStore = voiceStore,
                    zone = zone,
                    timeFormatter = timeFormatter,
                    topics = emptyList(),
                    iconStore = iconStore,
                    onSaveComment = {},
                    onDescriptionChange = {},
                    onEdit = {},
                    onDelete = {},
                    onComplete = {},
                    onSavePhoto = { true },
                    onDismiss = {},
                    versions = versions,
                    onDeleteVersion = { deletedId = it },
                )
            }
        }
        composeRule.waitForIdle()
        scrollSheetBy(3000f)
        composeRule.onNodeWithTag("version_card_31").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("version_view_empty").assertExists()
        composeRule.onNodeWithTag("version_view_delete").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("version_delete_confirm").performClick()
        composeRule.waitForIdle()

        assertEquals(31L, deletedId)
        composeRule.onNodeWithTag("version_view").assertDoesNotExist()
    }

    @Test
    fun `clear history asks confirmation and reports action`() {
        var cleared = false
        val versions = listOf(
            com.pomni.app.data.db.CompletionVersion(
                id = 41L,
                reminderId = 9L,
                completedAtUtc = 1_700_000_100_000L,
                dueAtUtc = 1_700_000_000_000L,
                isCurrent = true,
            ),
            com.pomni.app.data.db.CompletionVersion(
                id = 42L,
                reminderId = 9L,
                completedAtUtc = 1_699_000_000_000L,
                dueAtUtc = 1_699_000_000_000L,
                isCurrent = false,
            ),
        )
        composeRule.setContent {
            PomniTheme {
                CalendarDetailSheet(
                    reminder = completedReminder(),
                    isCompleted = true,
                    photoStore = photoStore,
                    voiceNoteStore = voiceStore,
                    zone = zone,
                    timeFormatter = timeFormatter,
                    topics = emptyList(),
                    iconStore = iconStore,
                    onSaveComment = {},
                    onDescriptionChange = {},
                    onEdit = {},
                    onDelete = {},
                    onComplete = {},
                    onSavePhoto = { true },
                    onDismiss = {},
                    versions = versions,
                    onClearHistory = { cleared = true },
                )
            }
        }
        composeRule.waitForIdle()
        scrollSheetBy(3000f)
        composeRule.onNodeWithTag("version_clear_history").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("version_clear_confirm").performClick()
        composeRule.waitForIdle()

        assertTrue(cleared)
    }

    @Test
    fun `empty history shows hint and recurring versions are grouped by day`() {
        var recurrent by androidx.compose.runtime.mutableStateOf(true)
        val versions = listOf(
            com.pomni.app.data.db.CompletionVersion(
                id = 51L,
                reminderId = 9L,
                completedAtUtc = 1_700_000_100_000L,
                dueAtUtc = 1_700_000_000_000L,
                isCurrent = true,
            ),
            com.pomni.app.data.db.CompletionVersion(
                id = 52L,
                reminderId = 9L,
                completedAtUtc = 1_699_000_000_000L,
                dueAtUtc = 1_699_000_000_000L,
                isCurrent = false,
            ),
        )
        composeRule.setContent {
            PomniTheme {
                val versionsToShow = if (recurrent) versions else emptyList()
                CalendarDetailSheet(
                    reminder = completedReminder(recurrence = Recurrence.DAILY),
                    isCompleted = true,
                    photoStore = photoStore,
                    voiceNoteStore = voiceStore,
                    zone = zone,
                    timeFormatter = timeFormatter,
                    topics = emptyList(),
                    iconStore = iconStore,
                    onSaveComment = {},
                    onDescriptionChange = {},
                    onEdit = {},
                    onDelete = {},
                    onComplete = {},
                    onSavePhoto = { true },
                    onDismiss = {},
                    versions = versionsToShow,
                    nowMillis = 1_700_000_200_000L,
                )
            }
        }
        composeRule.waitForIdle()
        scrollSheetBy(3000f)
        composeRule.onNodeWithText("По дням повторов").assertExists()
        val day1 = java.time.format.DateTimeFormatter.BASIC_ISO_DATE.format(
            Instant.ofEpochMilli(1_700_000_000_000L).atZone(zone).toLocalDate(),
        )
        val day2 = java.time.format.DateTimeFormatter.BASIC_ISO_DATE.format(
            Instant.ofEpochMilli(1_699_000_000_000L).atZone(zone).toLocalDate(),
        )
        composeRule.onNodeWithTag("version_group_$day1").assertExists()
        composeRule.onNodeWithTag("version_group_$day2").assertExists()

        recurrent = false
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("version_history_empty").assertExists()
    }
}
