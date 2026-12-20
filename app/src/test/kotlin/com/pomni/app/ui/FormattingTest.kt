package com.pomni.app.ui

import com.pomni.app.data.TimeFormat
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class FormattingTest {

    private val moscow: ZoneId = ZoneId.of("Europe/Moscow")

    private fun epoch(iso: String): Long = Instant.parse(iso).toEpochMilli()

    @Test
    fun `formatListTime shows only time for today`() {
        val result = formatListTime(
            utcMillis = epoch("2026-12-20T12:30:00Z"),
            nowMillis = epoch("2026-12-20T10:00:00Z"),
            zone = moscow,
        )

        assertEquals("15:30", result)
    }

    @Test
    fun `formatListTime adds date for another day`() {
        val result = formatListTime(
            utcMillis = epoch("2026-12-21T07:05:00Z"),
            nowMillis = epoch("2026-12-20T10:00:00Z"),
            zone = moscow,
        )

        assertEquals("21.12 10:05", result)
    }

    @Test
    fun `formatShortDate returns russian short date without dots`() {
        assertEquals("20 дек 2026", formatShortDate(LocalDate.of(2026, 12, 20)))
    }

    @Test
    fun `formatClockTime supports 24 and 12 hour formats`() {
        assertEquals("09:05", formatClockTime(9, 5, TimeFormat.HOURS_24))
        assertEquals("21:05", formatClockTime(21, 5, TimeFormat.HOURS_24))
        assertEquals("9:05 AM", formatClockTime(9, 5, TimeFormat.HOURS_12))
        assertEquals("9:05 PM", formatClockTime(21, 5, TimeFormat.HOURS_12))
        assertEquals("12:00 AM", formatClockTime(0, 0, TimeFormat.HOURS_12))
        assertEquals("12:30 PM", formatClockTime(12, 30, TimeFormat.HOURS_12))
        assertEquals("9:05", formatClockMain(21, 5, TimeFormat.HOURS_12))
        assertEquals("PM", formatClockPeriod(21, TimeFormat.HOURS_12))
        assertEquals(null, formatClockPeriod(21, TimeFormat.HOURS_24))
    }

    @Test
    fun `formatHourLabel and formatListTime respect 12 hour format`() {
        assertEquals("10:00", formatHourLabel(10, TimeFormat.HOURS_24))
        assertEquals("10 AM", formatHourLabel(10, TimeFormat.HOURS_12))
        assertEquals("10 PM", formatHourLabel(22, TimeFormat.HOURS_12))
        assertEquals(
            "9:30 PM",
            formatListTime(
                utcMillis = epoch("2026-12-20T18:30:00Z"),
                nowMillis = epoch("2026-12-20T10:00:00Z"),
                zone = moscow,
                timeFormat = TimeFormat.HOURS_12,
            ),
        )
    }
}
