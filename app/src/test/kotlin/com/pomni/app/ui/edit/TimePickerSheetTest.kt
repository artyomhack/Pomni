package com.pomni.app.ui.edit

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.pomni.app.ui.theme.PomniTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TimePickerSheetTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `preset updates selected time and confirm returns it`() {
        var confirmed: Pair<Int, Int>? = null
        composeRule.setContent {
            PomniTheme {
                PomniTimePickerSheet(
                    date = LocalDate.of(2026, 12, 20),
                    initialHour = 10,
                    initialMinute = 0,
                    onConfirm = { hour, minute -> confirmed = hour to minute },
                    onDismiss = {},
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("time_picker_sheet").assertIsDisplayed()
        composeRule.onNodeWithText("20 декабря 2026").assertExists()
        composeRule.onNodeWithText("Готово · 10:00").assertExists()

        composeRule.onNodeWithTag("time_preset_evening").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Готово · 18:00").assertExists()

        composeRule.onNodeWithTag("time_picker_confirm").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(18 to 0, confirmed)
    }
}
