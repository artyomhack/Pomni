package com.pomni.app.ui.edit

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class NewReminderDefaultsTest {

    private val zone: ZoneId = ZoneId.of("Europe/Moscow")
    private val today = LocalDate.of(2026, 12, 21)

    private fun millis(dateTime: LocalDateTime): Long =
        dateTime.atZone(zone).toInstant().toEpochMilli()

    @Test
    fun `future selected day defaults to 09 00 of that day`() {
        val now = millis(LocalDateTime.of(2026, 12, 21, 17, 24))
        val result = defaultDueAtForNewReminder(
            selectedDay = LocalDate.of(2026, 12, 23),
            today = today,
            nowMillis = now,
            zone = zone,
        )
        assertEquals(millis(LocalDateTime.of(2026, 12, 23, 9, 0)), result)
    }

    @Test
    fun `today defaults to next full hour`() {
        val now = millis(LocalDateTime.of(2026, 12, 21, 17, 24))
        val result = defaultDueAtForNewReminder(today, today, now, zone)
        assertEquals(millis(LocalDateTime.of(2026, 12, 21, 18, 0)), result)
    }

    @Test
    fun `today at exact hour defaults to the following hour`() {
        val now = millis(LocalDateTime.of(2026, 12, 21, 17, 0))
        val result = defaultDueAtForNewReminder(today, today, now, zone)
        assertEquals(millis(LocalDateTime.of(2026, 12, 21, 18, 0)), result)
    }

    @Test
    fun `late evening today rolls to next day midnight`() {
        val now = millis(LocalDateTime.of(2026, 12, 21, 23, 30))
        val result = defaultDueAtForNewReminder(today, today, now, zone)
        assertEquals(millis(LocalDateTime.of(2026, 12, 22, 0, 0)), result)
    }

    @Test
    fun `past selected day falls back to next full hour today`() {
        val now = millis(LocalDateTime.of(2026, 12, 21, 10, 15))
        val result = defaultDueAtForNewReminder(LocalDate.of(2026, 12, 20), today, now, zone)
        assertEquals(millis(LocalDateTime.of(2026, 12, 21, 11, 0)), result)
    }
}
