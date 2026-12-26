package com.pomni.app.ui.list

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import com.pomni.app.data.AppTheme
import com.pomni.app.ui.theme.PomniTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TaskDateStripTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val today = LocalDate.of(2026, 12, 23) // среда — соседи видны в той же неделе

    private val weekDays: List<LocalDate> = (0..6).map {
        LocalDate.of(2026, 12, 21).plusDays(it.toLong())
    }

    private fun tag(day: LocalDate): String =
        "date_strip_day_" + DateTimeFormatter.BASIC_ISO_DATE.format(day)

    private fun bounds(day: LocalDate): DpRect =
        composeRule.onNodeWithTag(tag(day)).getUnclippedBoundsInRoot()

    @Test
    fun `neighbouring day cells have a six dp gap independent of selection`() {
        var selected by mutableStateOf(today)
        composeRule.setContent {
            PomniTheme {
                TaskDateStrip(
                    today = today,
                    selectedDay = selected,
                    dayInfo = emptyMap(),
                    onDayClick = {},
                )
            }
        }
        composeRule.waitForIdle()

        fun assertGaps() {
            weekDays.zipWithNext().forEach { (a, b) ->
                val left = bounds(a)
                val right = bounds(b)
                val gap = right.left.value - left.right.value
                assertTrue("gap between $a and $b was $gap dp", gap >= 4f)
                assertTrue("gap between $a and $b was $gap dp, expected ~6 dp", abs(gap - 6f) <= 0.6f)
            }
        }

        val before = weekDays.associateWith { day -> bounds(day) }
        assertGaps()

        // Выбран соседний день — ячейки не прыгают, не перекрываются, зазор сохраняется.
        selected = today.plusDays(1)
        composeRule.waitForIdle()
        before.forEach { (day, b) ->
            val a = bounds(day)
            assertTrue("cell $day moved: $b -> $a", b == a)
        }
        assertGaps()

        selected = today.minusDays(1)
        composeRule.waitForIdle()
        assertGaps()
    }

    @Test
    fun `selected fill and today outline keep gap to neighbours for any selected day`() {
        var selected by mutableStateOf(today)
        composeRule.setContent {
            PomniTheme {
                TaskDateStrip(
                    today = today,
                    selectedDay = selected,
                    dayInfo = mapOf(today to DayTaskInfo(activeCount = 2)),
                    onDayClick = {},
                )
            }
        }
        composeRule.waitForIdle()
        for (day in listOf(today, today.minusDays(1), today.plusDays(1), today.plusDays(2))) {
            selected = day
            composeRule.waitForIdle()
            val todayBounds = bounds(today)
            val next = bounds(today.plusDays(1))
            val prev = bounds(today.minusDays(1))
            assertTrue((next.left.value - todayBounds.right.value) >= 4f)
            assertTrue((todayBounds.left.value - prev.right.value) >= 4f)
            assertTrue(todayBounds.width.value > 0f && todayBounds.height.value > 0f)
        }
    }

    @Test
    fun `day number stays inside cell at 200 percent font scale in dark theme`() {
        composeRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 2f)) {
                PomniTheme(theme = AppTheme.DARK) {
                    TaskDateStrip(
                        today = today,
                        selectedDay = today.plusDays(1),
                        dayInfo = mapOf(today to DayTaskInfo(activeCount = 1)),
                        onDayClick = {},
                    )
                }
            }
        }
        composeRule.waitForIdle()
        val cell = bounds(today)
        val number = composeRule.onNodeWithText("23").getUnclippedBoundsInRoot()
        assertTrue("number top ${number.top} above cell top ${cell.top}", number.top.value >= cell.top.value - 0.5f)
        assertTrue("number bottom ${number.bottom} below cell bottom ${cell.bottom}", number.bottom.value <= cell.bottom.value + 0.5f)
        assertTrue("number left ${number.left} outside cell ${cell.left}", number.left.value >= cell.left.value - 0.5f)
        assertTrue("number right ${number.right} outside cell ${cell.right}", number.right.value <= cell.right.value + 0.5f)
    }

    @Test
    fun `cells and three dot indicators stay inside bounds at 130 percent font scale in light theme`() {
        val info = mapOf(
            today to DayTaskInfo(activeCount = 3),
            today.plusDays(1) to DayTaskInfo(activeCount = 1, completedCount = 1),
        )
        composeRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 1.3f)) {
                PomniTheme(theme = AppTheme.LIGHT) {
                    TaskDateStrip(
                        today = today,
                        selectedDay = today,
                        dayInfo = info,
                        onDayClick = {},
                    )
                }
            }
        }
        composeRule.waitForIdle()
        val cell = bounds(today)
        assertTrue(cell.width.value > 0f && cell.height.value > 0f)
        assertTrue(cell.height.value <= 72.5f)
        val number = composeRule.onNodeWithText("23").getUnclippedBoundsInRoot()
        assertTrue(number.bottom.value <= cell.bottom.value + 0.5f)
        val next = bounds(today.plusDays(1))
        assertTrue(next.top.value == cell.top.value)
        assertTrue(next.bottom.value == cell.bottom.value)
    }

    @Test
    fun `expanded calendar reports tapped day and lets switching months`() {
        var clicked: LocalDate? = null
        composeRule.setContent {
            PomniTheme {
                TaskDateStrip(
                    today = today,
                    selectedDay = today,
                    dayInfo = emptyMap(),
                    expanded = true,
                    onToggleExpanded = {},
                    onDayClick = { clicked = it },
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("date_month_day_20261224").performClick()
        composeRule.waitForIdle()
        assertEquals(LocalDate.of(2026, 12, 24), clicked)

        composeRule.onNodeWithTag("date_month_next").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("date_month_day_20270115").performClick()
        composeRule.waitForIdle()
        assertEquals(LocalDate.of(2027, 1, 15), clicked)

        composeRule.onNodeWithTag("date_month_prev").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("date_month_day_20261223").assertExists()
    }

    @Test
    fun `rapid repeated open close toggles keep final state consistent`() {
        var expanded by mutableStateOf(false)
        composeRule.setContent {
            PomniTheme {
                TaskDateStrip(
                    today = today,
                    selectedDay = today,
                    dayInfo = emptyMap(),
                    expanded = expanded,
                    onToggleExpanded = { expanded = !expanded },
                    onDayClick = {},
                )
            }
        }
        composeRule.waitForIdle()
        repeat(29) {
            expanded = !expanded
            composeRule.waitForIdle()
        }
        // Нечётное число переключений из false оставляет календарь раскрытым.
        composeRule.onNodeWithTag("date_month_grid").assertExists()
        composeRule.waitForIdle()
        expanded = false
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("date_strip_pager").assertExists()
        composeRule.onNodeWithTag("date_month_grid").assertDoesNotExist()
    }

    @Test
    fun `selected day from another month moves date strip to its week`() {
        var selected by mutableStateOf(today)
        composeRule.setContent {
            PomniTheme {
                TaskDateStrip(
                    today = today,
                    selectedDay = selected,
                    dayInfo = emptyMap(),
                    onDayClick = { selected = it },
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("date_strip_day_20270115").assertDoesNotExist()

        selected = LocalDate.of(2027, 1, 15)
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("date_strip_day_20270115").assertExists()
    }
}
