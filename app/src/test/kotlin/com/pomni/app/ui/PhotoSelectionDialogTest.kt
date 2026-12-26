package com.pomni.app.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.pomni.app.data.PhotoStore
import com.pomni.app.ui.theme.PomniTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PhotoSelectionDialogTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val photoStore = PhotoStore(ApplicationProvider.getApplicationContext())

    @Test
    fun `empty selection disables confirm and shows hint`() {
        composeRule.setContent {
            PomniTheme {
                PhotoSelectionDialog(
                    reminderId = 1L,
                    initialPhotos = emptyList(),
                    photoStore = photoStore,
                    onDismiss = {},
                    onConfirm = { _, _ -> },
                )
            }
        }
        composeRule.onNodeWithTag("photo_picker_empty").assertIsDisplayed()
        composeRule.onNodeWithTag("photo_picker_counter").assertTextEquals("0 из 5")
        composeRule.onNodeWithTag("photo_picker_confirm").assertIsNotEnabled()
    }

    @Test
    fun `remove photo updates counter and confirm returns remaining photos`() {
        var confirmed: List<String>? = null
        composeRule.setContent {
            PomniTheme {
                PhotoSelectionDialog(
                    reminderId = 1L,
                    initialPhotos = listOf("photos/a.jpg", "photos/b.jpg"),
                    photoStore = photoStore,
                    onDismiss = {},
                    onConfirm = { photos, _ -> confirmed = photos },
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("photo_picker_counter").assertTextEquals("2 из 5")
        composeRule.onNodeWithTag("photo_picker_thumb_0").assertIsDisplayed()
        composeRule.onNodeWithTag("photo_picker_remove_0").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("photo_picker_counter").assertTextEquals("1 из 5")

        composeRule.onNodeWithTag("photo_picker_confirm").performClick()
        composeRule.waitForIdle()
        assertNotNull(confirmed)
        assertEquals(listOf("photos/b.jpg"), confirmed)
    }

    @Test
    fun `comment block is shown only when requested and confirm returns trimmed comment`() {
        var confirmedPhotos: List<String>? = null
        var confirmedComment: String? = null
        composeRule.setContent {
            PomniTheme {
                PhotoSelectionDialog(
                    reminderId = 1L,
                    initialPhotos = listOf("photos/a.jpg"),
                    photoStore = photoStore,
                    onDismiss = {},
                    onConfirm = { photos, comment ->
                        confirmedPhotos = photos
                        confirmedComment = comment
                    },
                    showComment = true,
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("photo_picker_comment").performScrollTo().performTextInput("  Готово  ")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("photo_picker_comment_counter").assertTextEquals("10/500")
        composeRule.onNodeWithTag("photo_picker_confirm").performClick()
        composeRule.waitForIdle()
        assertEquals(listOf("photos/a.jpg"), confirmedPhotos)
        assertEquals("Готово", confirmedComment)
    }

    @Test
    fun `add tile opens source chooser with camera and gallery`() {
        composeRule.setContent {
            PomniTheme {
                PhotoSelectionDialog(
                    reminderId = 1L,
                    initialPhotos = emptyList(),
                    photoStore = photoStore,
                    onDismiss = {},
                    onConfirm = { _, _ -> },
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("photo_picker_add").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("photo_picker_camera").assertIsDisplayed()
        composeRule.onNodeWithTag("photo_picker_gallery").assertIsDisplayed()
        composeRule.onNodeWithTag("photo_picker_source_cancel").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("photo_picker_camera").assertDoesNotExist()
    }

    @Test
    fun `comment block is hidden by default`() {
        composeRule.setContent {
            PomniTheme {
                PhotoSelectionDialog(
                    reminderId = 1L,
                    initialPhotos = listOf("photos/a.jpg"),
                    photoStore = photoStore,
                    onDismiss = {},
                    onConfirm = { _, _ -> },
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("photo_picker_comment").assertDoesNotExist()
    }

    @Test
    fun `limit five hides add tile`() {
        val photos = (1..5).map { "photos/$it.jpg" }
        composeRule.setContent {
            PomniTheme {
                PhotoSelectionDialog(
                    reminderId = 1L,
                    initialPhotos = photos,
                    photoStore = photoStore,
                    onDismiss = {},
                    onConfirm = { _, _ -> },
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("photo_picker_counter").assertTextEquals("5 из 5")
        composeRule.onNodeWithTag("photo_picker_add").assertDoesNotExist()
        composeRule.onNodeWithTag("photo_picker_remove_4").assertExists()
    }

    @Test
    fun `removing existing photo from selection does not delete file before confirm`() {
        val file = photoStore.newPhotoFile(reminderId = 4L, nowUtc = 123L)
        val path = photoStore.toRelativePath(file)
        composeRule.setContent {
            PomniTheme {
                PhotoSelectionDialog(
                    reminderId = 4L,
                    initialPhotos = listOf(path),
                    photoStore = photoStore,
                    onDismiss = {},
                    onConfirm = { _, _ -> },
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("photo_picker_remove_0").performClick()
        composeRule.waitForIdle()
        assertTrue(file.exists())
    }

    @Test
    fun `urgent task can be completed without photo after checking skip checkbox`() {
        var confirmed: List<String>? = null
        composeRule.setContent {
            PomniTheme {
                PhotoSelectionDialog(
                    reminderId = 1L,
                    initialPhotos = emptyList(),
                    photoStore = photoStore,
                    allowSkipPhoto = true,
                    onDismiss = {},
                    onConfirm = { photos, _ -> confirmed = photos },
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("photo_picker_skip_checkbox").assertExists()
        composeRule.onNodeWithTag("photo_picker_confirm").assertIsNotEnabled()

        composeRule.onNodeWithTag("photo_picker_skip_row").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("photo_picker_confirm").assertIsEnabled()
        composeRule.onNodeWithTag("photo_picker_confirm").performClick()
        composeRule.waitForIdle()

        assertEquals(emptyList<String>(), confirmed)
    }
}
