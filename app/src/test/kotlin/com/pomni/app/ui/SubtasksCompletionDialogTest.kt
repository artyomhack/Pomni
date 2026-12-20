package com.pomni.app.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.pomni.app.ui.theme.PomniTheme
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
class SubtasksCompletionDialogTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `dialog offers mark all as is and back actions`() {
        var markAll = false
        var asIs = false
        var dismissed = false
        composeRule.setContent {
            PomniTheme {
                SubtasksCompletionDialog(
                    done = 1,
                    total = 3,
                    onMarkAllAndComplete = { markAll = true },
                    onCompleteAsIs = { asIs = true },
                    onDismiss = { dismissed = true },
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("subtasks_complete_dialog").assertIsDisplayed()
        composeRule.onNodeWithText("Выполнено 1 из 3. Что сделать с оставшимися подзадачами?").assertIsDisplayed()

        composeRule.onNodeWithTag("subtasks_complete_back").performClick()
        composeRule.waitForIdle()
        assertTrue(dismissed)

        composeRule.onNodeWithTag("subtasks_complete_as_is").performClick()
        composeRule.waitForIdle()
        assertTrue(asIs)

        composeRule.onNodeWithTag("subtasks_complete_mark_all").performClick()
        composeRule.waitForIdle()
        assertTrue(markAll)
    }
}
