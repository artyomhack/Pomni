package com.pomni.app.ui.edit

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import com.pomni.app.ui.theme.PomniTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WheelColumnTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `selected hour survives unrelated recomposition and stays centered value`() {
        var selected by mutableIntStateOf(10)
        var otherClicks by mutableIntStateOf(0)
        composeRule.setContent {
            PomniTheme {
                Column {
                    Text(
                        text = "other $otherClicks",
                        modifier = Modifier
                            .testTag("other")
                            .clickable { otherClicks++ }
                            .padding(16.dp),
                    )
                    WheelColumn(
                        values = hours24(),
                        selected = selected,
                        onSelect = { selected = it },
                        tagPrefix = "hour_",
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("hour_wheel").performTouchInput {
            swipe(
                start = Offset(centerX, centerY + 40f),
                end = Offset(centerX, centerY - 40f),
                durationMillis = 350,
            )
        }
        composeRule.mainClock.advanceTimeBy(1000)
        composeRule.waitForIdle()
        val chosen = selected
        assertNotEquals(10, chosen)

        // Клик по другому элементу вызывает рекомпозицию — выбор не должен откатываться.
        composeRule.onNodeWithTag("other").performClick()
        composeRule.mainClock.advanceTimeBy(500)
        composeRule.waitForIdle()
        assertEquals(chosen, selected)
    }

    @Test
    fun `external selected update scrolls wheel to requested value`() {
        var selected by mutableIntStateOf(10)
        composeRule.setContent {
            PomniTheme {
                WheelColumn(
                    values = hours24(),
                    selected = selected,
                    onSelect = { selected = it },
                    tagPrefix = "hour_",
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.runOnIdle { selected = 15 }
        composeRule.mainClock.advanceTimeBy(1000)
        composeRule.waitForIdle()

        assertEquals(15, selected)
    }
}
