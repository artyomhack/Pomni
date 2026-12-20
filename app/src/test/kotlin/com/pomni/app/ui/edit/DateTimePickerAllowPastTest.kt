package com.pomni.app.ui.edit

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.pomni.app.ui.theme.PomniTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
class DateTimePickerAllowPastTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val today = LocalDate.of(2026, 12, 20)

    @Test
    fun `past dates are disabled by default`() {
        var selected: LocalDate? = null
        composeRule.setContent {
            PomniTheme {
                PomniDatePickerDialog(
                    initialDate = today,
                    today = today,
                    onSelect = { selected = it },
                    onDismiss = {},
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("date_dialog_day_20261219").performClick()
        composeRule.waitForIdle()
        assertNull(selected)
    }

    @Test
    fun `past dates are clickable when allowPastDates is true`() {
        var selected: LocalDate? = null
        composeRule.setContent {
            PomniTheme {
                PomniDatePickerDialog(
                    initialDate = today,
                    today = today,
                    allowPastDates = true,
                    onSelect = { selected = it },
                    onDismiss = {},
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("date_dialog_day_20261219").performClick()
        composeRule.waitForIdle()
        assertEquals(LocalDate.of(2026, 12, 19), selected)
    }
}
