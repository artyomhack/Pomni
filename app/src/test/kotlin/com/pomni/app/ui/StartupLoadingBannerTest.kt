package com.pomni.app.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import com.pomni.app.ui.theme.PomniTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class StartupLoadingBannerTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `startup banner shows wordmark tagline and progress`() {
        composeRule.setContent {
            PomniTheme {
                StartupLoadingBanner(progress = 0.5f)
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("startup_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("startup_title").assertIsDisplayed()
        composeRule.onNodeWithText("Комфортное пространство для твоих дел").assertIsDisplayed()
        composeRule.onNodeWithTag("startup_progress").assertIsDisplayed()
    }
}
