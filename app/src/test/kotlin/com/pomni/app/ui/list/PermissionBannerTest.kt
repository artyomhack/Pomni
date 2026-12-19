package com.pomni.app.ui.list

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.pomni.app.R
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
class PermissionBannerTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `shows title description and calls action on button click`() {
        var clicked = false
        composeRule.setContent {
            PomniTheme {
                PermissionBanner(
                    iconRes = R.drawable.ic_mic,
                    title = "Нет доступа к микрофону",
                    description = "Разрешите его в настройках",
                    actionLabel = "Настройки",
                    onAction = { clicked = true },
                    descriptionTag = "test_permission_hint",
                    actionTag = "test_permission_action",
                )
            }
        }
        composeRule.onNodeWithTag("test_permission_hint")
            .assertIsDisplayed()
            .assertTextEquals("Разрешите его в настройках")
        composeRule.onNodeWithTag("test_permission_action")
            .assertIsDisplayed()
            .assertTextEquals("Настройки")
            .performClick()
        composeRule.waitForIdle()
        assertTrue(clicked)
    }
}
