package com.pomni.app.ui.calendar

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.pomni.app.data.DescriptionBlock
import com.pomni.app.data.DescriptionCodec
import com.pomni.app.data.PhotoStore
import com.pomni.app.data.TopicIconStorage
import com.pomni.app.data.VoiceNoteStore
import com.pomni.app.data.CustomIconError
import com.pomni.app.data.CustomIconResult
import com.pomni.app.data.db.Reminder
import com.pomni.app.ui.theme.PomniTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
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

    @Test
    fun `completed sheet shows photos description comment and actions`() {
        val photo1 = createPhoto(1L, 101L)
        val photo2 = createPhoto(1L, 102L)
        var edited = false
        var deleted = false
        var savedPhoto: String? = null
        val reminder = Reminder(
            id = 1L,
            text = "Прогулка",
            dueAtUtc = 1_700_000_000_000L,
            urgency = com.pomni.app.data.db.Urgency.IMPORTANT,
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
                    onEditComment = {},
                    onEdit = { edited = true },
                    onDelete = { deleted = true },
                    onSavePhoto = { savedPhoto = it },
                    onDismiss = {},
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("calendar_detail_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("calendar_detail_title").assertTextEquals("Прогулка")
        composeRule.onNodeWithTag("calendar_detail_photo_counter").assertTextEquals("1 / 2")
        composeRule.onNodeWithTag("calendar_detail_photo").assertIsDisplayed()
        composeRule.onNodeWithTag("calendar_detail_description").assertExists()
        composeRule.onNodeWithTag("calendar_detail_comment").assertTextEquals("Было здорово")

        composeRule.onNodeWithTag("calendar_detail_save_photo").performClick()
        composeRule.waitForIdle()
        assertEquals(photo1, savedPhoto)

        composeRule.onNodeWithTag("calendar_detail_edit").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(edited)

        composeRule.onNodeWithTag("calendar_detail_delete").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("calendar_detail_delete_confirm").performClick()
        composeRule.waitForIdle()
        assertTrue(deleted)
    }

    @Test
    fun `planned sheet shows edit action and has no delete or photo save`() {
        var edited = false
        val reminder = Reminder(
            id = 2L,
            text = "Запланировано",
            dueAtUtc = 1_700_000_000_000L,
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
                    onEditComment = {},
                    onEdit = { edited = true },
                    onDelete = {},
                    onSavePhoto = {},
                    onDismiss = {},
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("calendar_detail_title").assertTextEquals("Запланировано")
        composeRule.onNodeWithTag("calendar_detail_delete").assertDoesNotExist()
        composeRule.onNodeWithTag("calendar_detail_save_photo").assertDoesNotExist()
        composeRule.onNodeWithTag("calendar_detail_edit").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(edited)
    }
}
