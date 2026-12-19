package com.pomni.app.ui

import com.pomni.app.data.db.Reminder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

class DateStripTest {

    private val utc: ZoneId = ZoneOffset.UTC
    private val moscow: ZoneId = ZoneId.of("Europe/Moscow")

    private fun reminder(id: Long, dueAtUtc: Long, isCompleted: Boolean = false) = Reminder(
        id = id,
        text = "Напоминание $id",
        dueAtUtc = dueAtUtc,
        isCompleted = isCompleted,
        createdAtUtc = 1L,
    )

    private fun instantUtc(iso: String): Long = Instant.parse(iso).toEpochMilli()

    @Test
    fun `dateStripDays returns consecutive days from start including year boundary`() {
        val start = LocalDate.of(2026, 12, 25)
        val days = dateStripDays(start, 14)

        assertEquals(14, days.size)
        assertEquals(start, days.first())
        assertEquals(LocalDate.of(2027, 1, 7), days.last())
        assertEquals((0L until 14L).map { start.plusDays(it) }, days)
        assertTrue(days.zipWithNext().all { (a, b) -> b == a.plusDays(1) })
    }

    @Test
    fun `dateStripDays returns empty list for non positive count`() {
        val start = LocalDate.of(2026, 12, 25)
        assertEquals(emptyList<LocalDate>(), dateStripDays(start, 0))
        assertEquals(emptyList<LocalDate>(), dateStripDays(start, -1))
        assertEquals(emptyList<LocalDate>(), dateStripDays(start, -14))
    }

    @Test
    fun `dateStripDays with count one returns start date`() {
        val start = LocalDate.of(2026, 12, 25)
        assertEquals(listOf(start), dateStripDays(start, 1))
    }

    private fun days(start: LocalDate, count: Int): List<LocalDate> =
        (0L until count.toLong()).map { start.plusDays(it) }

    @Test
    fun `extendDateStrip appends default fourteen days without gap`() {
        val initial = days(LocalDate.of(2026, 12, 20), 14)
        val extended = extendDateStrip(initial)

        assertEquals(28, extended.size)
        assertEquals(initial, extended.take(14))
        assertEquals(LocalDate.of(2027, 1, 3), extended[14])
        assertEquals(LocalDate.of(2027, 1, 16), extended.last())
        assertTrue(extended.zipWithNext().all { (a, b) -> b == a.plusDays(1) })
    }

    @Test
    fun `extendDateStrip appends requested step days`() {
        val initial = days(LocalDate.of(2026, 12, 20), 3)
        val extended = extendDateStrip(initial, stepDays = 4)

        assertEquals(days(LocalDate.of(2026, 12, 20), 7), extended)
        assertEquals(LocalDate.of(2026, 12, 26), extended.last())
    }

    @Test
    fun `extendDateStrip returns empty list for empty input`() {
        assertEquals(emptyList<LocalDate>(), extendDateStrip(emptyList()))
        assertEquals(emptyList<LocalDate>(), extendDateStrip(emptyList(), stepDays = 4))
    }

    @Test
    fun `extendDateStrip keeps list unchanged for non positive step`() {
        val initial = days(LocalDate.of(2026, 12, 20), 3)
        assertEquals(initial, extendDateStrip(initial, stepDays = 0))
        assertEquals(initial, extendDateStrip(initial, stepDays = -5))
    }

    @Test
    fun `activeCountByDay sums active reminders per local day`() {
        val reminders = listOf(
            reminder(1, instantUtc("2026-12-20T10:00:00Z")),
            reminder(2, instantUtc("2026-12-20T18:30:00Z")),
            reminder(3, instantUtc("2026-12-21T09:00:00Z")),
        )

        assertEquals(
            mapOf(LocalDate.of(2026, 12, 20) to 2, LocalDate.of(2026, 12, 21) to 1),
            activeCountByDay(reminders, utc),
        )
    }

    @Test
    fun `activeCountByDay ignores completed reminders`() {
        val reminders = listOf(
            reminder(1, instantUtc("2026-12-20T10:00:00Z"), isCompleted = false),
            reminder(2, instantUtc("2026-12-20T11:00:00Z"), isCompleted = true),
            reminder(3, instantUtc("2026-12-22T11:00:00Z"), isCompleted = true),
        )

        assertEquals(mapOf(LocalDate.of(2026, 12, 20) to 1), activeCountByDay(reminders, utc))
        assertEquals(
            emptyMap<LocalDate, Int>(),
            activeCountByDay(listOf(reminder(4, instantUtc("2026-12-20T10:00:00Z"), isCompleted = true)), utc),
        )
    }

    @Test
    fun `activeCountByDay groups by local date in the given zone`() {
        val lateUtc = instantUtc("2026-12-19T23:30:00Z") // 02:30 20.12 в Москве
        val stillSameMoscowDay = instantUtc("2026-12-20T20:59:00Z") // 23:59 20.12 в Москве
        val reminders = listOf(
            reminder(1, lateUtc),
            reminder(2, stillSameMoscowDay),
        )

        assertEquals(
            mapOf(LocalDate.of(2026, 12, 19) to 1, LocalDate.of(2026, 12, 20) to 1),
            activeCountByDay(reminders, utc),
        )
        assertEquals(
            mapOf(LocalDate.of(2026, 12, 20) to 2),
            activeCountByDay(reminders, moscow),
        )
    }

    @Test
    fun `activeCountByDay omits days without active reminders`() {
        val reminders = listOf(
            reminder(1, instantUtc("2026-12-20T10:00:00Z")),
            reminder(2, instantUtc("2026-12-25T10:00:00Z"), isCompleted = true),
        )

        val counts = activeCountByDay(reminders, utc)
        assertEquals(mapOf(LocalDate.of(2026, 12, 20) to 1), counts)
        assertTrue(LocalDate.of(2026, 12, 25) !in counts)
    }

    @Test
    fun `activeCountByDay returns empty map for empty list`() {
        assertEquals(emptyMap<LocalDate, Int>(), activeCountByDay(emptyList(), moscow))
    }
}
