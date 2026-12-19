package com.pomni.app.domain

import com.pomni.app.data.db.Recurrence
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.ZoneId

class RecurrenceCalculatorTest {

    private val moscow: ZoneId = ZoneId.of("Europe/Moscow")
    private val berlin: ZoneId = ZoneId.of("Europe/Berlin")

    private fun at(
        year: Int,
        month: Int,
        day: Int,
        hour: Int = 10,
        minute: Int = 0,
        zone: ZoneId = moscow,
    ): Long = LocalDateTime.of(year, month, day, hour, minute).atZone(zone).toInstant().toEpochMilli()

    @Test
    fun `none returns the same instant`() {
        val previous = at(2026, 12, 19)
        assertEquals(
            previous,
            RecurrenceCalculator.next(previous, Recurrence.NONE, emptySet(), moscow),
        )
    }

    @Test
    fun `daily adds one calendar day`() {
        val previous = at(2026, 12, 19, 10, 30)
        assertEquals(
            at(2026, 12, 20, 10, 30),
            RecurrenceCalculator.next(previous, Recurrence.DAILY, emptySet(), moscow),
        )
    }

    @Test
    fun `daily keeps local time across daylight saving transition`() {
        // 2026-03-29 — переход на летнее время в Europe/Berlin: сутки короче на час.
        val previous = at(2026, 3, 28, 10, 0, zone = berlin)
        val result = RecurrenceCalculator.next(previous, Recurrence.DAILY, emptySet(), berlin)
        assertEquals(at(2026, 3, 29, 10, 0, zone = berlin), result)
        assertEquals(23 * 3_600_000L, result - previous)
    }

    @Test
    fun `weekly adds seven calendar days`() {
        val previous = at(2026, 12, 19, 10, 0)
        assertEquals(
            at(2026, 12, 26, 10, 0),
            RecurrenceCalculator.next(previous, Recurrence.WEEKLY, emptySet(), moscow),
        )
    }

    @Test
    fun `monthly adds one month on the same day`() {
        val previous = at(2026, 1, 15, 9, 15)
        assertEquals(
            at(2026, 2, 15, 9, 15),
            RecurrenceCalculator.next(previous, Recurrence.MONTHLY, emptySet(), moscow),
        )
    }

    @Test
    fun `monthly clamps january 31 to february 28 in a non leap year`() {
        val previous = at(2026, 1, 31, 10, 0)
        assertEquals(
            at(2026, 2, 28, 10, 0),
            RecurrenceCalculator.next(previous, Recurrence.MONTHLY, emptySet(), moscow),
        )
    }

    @Test
    fun `monthly clamps january 31 to february 29 in a leap year`() {
        val previous = at(2028, 1, 31, 10, 0)
        assertEquals(
            at(2028, 2, 29, 10, 0),
            RecurrenceCalculator.next(previous, Recurrence.MONTHLY, emptySet(), moscow),
        )
    }

    @Test
    fun `monthly clamps march 31 to april 30`() {
        val previous = at(2026, 3, 31, 10, 0)
        assertEquals(
            at(2026, 4, 30, 10, 0),
            RecurrenceCalculator.next(previous, Recurrence.MONTHLY, emptySet(), moscow),
        )
    }

    @Test
    fun `monthly from april 30 goes to may 30 not may 31`() {
        val previous = at(2026, 4, 30, 10, 0)
        assertEquals(
            at(2026, 5, 30, 10, 0),
            RecurrenceCalculator.next(previous, Recurrence.MONTHLY, emptySet(), moscow),
        )
    }

    @Test
    fun `monthly crosses the year boundary`() {
        val previous = at(2026, 12, 31, 10, 0)
        assertEquals(
            at(2027, 1, 31, 10, 0),
            RecurrenceCalculator.next(previous, Recurrence.MONTHLY, emptySet(), moscow),
        )
    }

    @Test
    fun `custom days returns the next selected weekday`() {
        // 2026-12-15 — вторник; выбранные дни: Пн, Ср, Пт → среда 16.12.
        val previous = at(2026, 12, 15, 10, 0)
        val days = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY)
        assertEquals(
            at(2026, 12, 16, 10, 0),
            RecurrenceCalculator.next(previous, Recurrence.CUSTOM_DAYS, days, moscow),
        )
    }

    @Test
    fun `custom days skips the weekend`() {
        // 2026-12-18 — пятница; следующие выбранные дни: Пн, Ср, Пт → понедельник 21.12.
        val previous = at(2026, 12, 18, 10, 0)
        val days = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY)
        assertEquals(
            at(2026, 12, 21, 10, 0),
            RecurrenceCalculator.next(previous, Recurrence.CUSTOM_DAYS, days, moscow),
        )
    }

    @Test
    fun `custom days is strictly after the previous day even if it is selected`() {
        // 2026-12-14 — понедельник; выбран только Пн → следующий понедельник 21.12.
        val previous = at(2026, 12, 14, 10, 0)
        assertEquals(
            at(2026, 12, 21, 10, 0),
            RecurrenceCalculator.next(previous, Recurrence.CUSTOM_DAYS, setOf(DayOfWeek.MONDAY), moscow),
        )
    }

    @Test
    fun `custom days works with a single selected day`() {
        // 2026-12-14 — понедельник; выбран только Вс → воскресенье 20.12.
        val previous = at(2026, 12, 14, 10, 0)
        assertEquals(
            at(2026, 12, 20, 10, 0),
            RecurrenceCalculator.next(previous, Recurrence.CUSTOM_DAYS, setOf(DayOfWeek.SUNDAY), moscow),
        )
    }

    @Test
    fun `custom days with all seven days moves to the next day`() {
        val previous = at(2026, 12, 15, 10, 0)
        assertEquals(
            at(2026, 12, 16, 10, 0),
            RecurrenceCalculator.next(previous, Recurrence.CUSTOM_DAYS, DayOfWeek.values().toSet(), moscow),
        )
    }

    @Test
    fun `custom days preserves local time of day`() {
        // 2026-12-15 — вторник; выбранные дни: Ср → среда 16.12 в 09:37.
        val previous = at(2026, 12, 15, 9, 37)
        assertEquals(
            at(2026, 12, 16, 9, 37),
            RecurrenceCalculator.next(previous, Recurrence.CUSTOM_DAYS, setOf(DayOfWeek.WEDNESDAY), moscow),
        )
    }

    @Test
    fun `custom days with empty selection throws`() {
        val previous = at(2026, 12, 15, 10, 0)
        assertThrows(IllegalArgumentException::class.java) {
            RecurrenceCalculator.next(previous, Recurrence.CUSTOM_DAYS, emptySet(), moscow)
        }
    }

    @Test
    fun `next is computed from the previous scheduled time not from the current time`() {
        val previous = at(2020, 1, 1, 10, 0)
        assertEquals(
            at(2020, 1, 2, 10, 0),
            RecurrenceCalculator.next(previous, Recurrence.DAILY, emptySet(), moscow),
        )
    }
}
