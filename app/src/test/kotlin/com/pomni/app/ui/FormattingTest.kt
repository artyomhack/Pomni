package com.pomni.app.ui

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
}
