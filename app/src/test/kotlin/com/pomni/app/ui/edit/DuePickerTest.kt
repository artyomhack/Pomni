package com.pomni.app.ui.edit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

class DuePickerTest {

    private val utc: ZoneId = ZoneOffset.UTC
    private val moscow: ZoneId = ZoneId.of("Europe/Moscow")
    private val newYork: ZoneId = ZoneId.of("America/New_York")

    private fun epoch(iso: String): Long = Instant.parse(iso).toEpochMilli()

    private fun days(start: LocalDate, count: Int): List<LocalDate> =
        (0L until count.toLong()).map { start.plusDays(it) }

    // --- timeSlots ---

    @Test
    fun `timeSlots with default step returns ninety six quarter hour slots`() {
        val slots = timeSlots()

        assertEquals(96, slots.size)
        assertEquals(LocalTime.of(0, 0), slots.first())
        assertEquals(LocalTime.of(23, 45), slots.last())
        assertEquals(
            (0 until 1440 step 15).map { LocalTime.of(it / 60, it % 60) },
            slots,
        )
    }

    @Test
    fun `timeSlots uses requested step`() {
        val halfHourSlots = timeSlots(30)

        assertEquals(48, halfHourSlots.size)
        assertEquals(LocalTime.of(0, 0), halfHourSlots.first())
        assertEquals(LocalTime.of(23, 30), halfHourSlots.last())
        assertEquals(LocalTime.of(12, 30), halfHourSlots[25])
        assertEquals(listOf(LocalTime.MIDNIGHT), timeSlots(1440))
        assertEquals(24, timeSlots(60).size)
    }

    @Test
    fun `timeSlots rejects step that does not divide day`() {
        listOf(0, -15, 7, 25, 1441).forEach { invalid ->
            assertThrows("step=$invalid", IllegalArgumentException::class.java) {
                timeSlots(invalid)
            }
        }
    }

    // --- dueAtMillis ---

    @Test
    fun `dueAtMillis converts local date and time in the given zone`() {
        assertEquals(
            epoch("2026-12-20T06:30:00Z"),
            dueAtMillis(LocalDate.of(2026, 12, 20), LocalTime.of(9, 30), moscow),
        )
        assertEquals(
            epoch("2026-12-20T14:30:00Z"),
            dueAtMillis(LocalDate.of(2026, 12, 20), LocalTime.of(9, 30), newYork),
        )
        assertEquals(
            epoch("2026-12-20T09:30:00Z"),
            dueAtMillis(LocalDate.of(2026, 12, 20), LocalTime.of(9, 30), utc),
        )
    }

    @Test
    fun `dueAtMillis handles midnight and year boundary`() {
        val lastSlot = dueAtMillis(LocalDate.of(2026, 12, 31), LocalTime.of(23, 45), utc)
        val nextMidnight = dueAtMillis(LocalDate.of(2027, 1, 1), LocalTime.MIDNIGHT, utc)

        assertEquals(epoch("2026-12-31T23:45:00Z"), lastSlot)
        assertEquals(epoch("2027-01-01T00:00:00Z"), nextMidnight)
        assertEquals(15 * 60_000L, nextMidnight - lastSlot)
    }

    // --- firstAllowedSlot ---

    @Test
    fun `firstAllowedSlot returns next quarter hour strictly after now`() {
        assertEquals(
            epoch("2026-12-20T10:15:00Z"),
            firstAllowedSlot(epoch("2026-12-20T10:07:00Z"), utc),
        )
        assertEquals(
            epoch("2026-12-20T10:30:00Z"),
            firstAllowedSlot(epoch("2026-12-20T10:15:00Z"), utc),
        )
        assertEquals(
            epoch("2026-12-20T00:15:00Z"),
            firstAllowedSlot(epoch("2026-12-20T00:00:00Z"), utc),
        )
    }

    @Test
    fun `firstAllowedSlot rolls over to next day first slot`() {
        assertEquals(
            epoch("2026-12-21T00:00:00Z"),
            firstAllowedSlot(epoch("2026-12-20T23:50:00Z"), utc),
        )
        assertEquals(
            epoch("2026-12-21T00:00:00Z"),
            firstAllowedSlot(epoch("2026-12-20T23:45:00.001Z"), utc),
        )
    }

    @Test
    fun `firstAllowedSlot uses local time of the given zone`() {
        // 2026-12-20T21:05Z = 00:05 21.12 в Москве → ближайший слот 00:15 (21:15Z).
        assertEquals(
            epoch("2026-12-20T21:15:00Z"),
            firstAllowedSlot(epoch("2026-12-20T21:05:00Z"), moscow),
        )
        // 2026-12-20T20:50Z = 23:50 20.12 в Москве → следующий слот 00:00 21.12 (21:00Z).
        assertEquals(
            epoch("2026-12-20T21:00:00Z"),
            firstAllowedSlot(epoch("2026-12-20T20:50:00Z"), moscow),
        )
    }

    @Test
    fun `firstAllowedSlot supports custom step and rejects invalid step`() {
        assertEquals(
            epoch("2026-12-20T10:30:00Z"),
            firstAllowedSlot(epoch("2026-12-20T10:07:00Z"), utc, stepMinutes = 30),
        )
        assertThrows(IllegalArgumentException::class.java) {
            firstAllowedSlot(epoch("2026-12-20T10:07:00Z"), utc, stepMinutes = 7)
        }
        assertThrows(IllegalArgumentException::class.java) {
            firstAllowedSlot(epoch("2026-12-20T10:07:00Z"), utc, stepMinutes = 0)
        }
    }

    // --- initialDateStrip ---

    @Test
    fun `initialDateStrip starts from today when nothing is selected`() {
        val today = LocalDate.of(2026, 12, 20)
        val strip = initialDateStrip(today, null)

        assertEquals(days(today, 14), strip)
        assertEquals(LocalDate.of(2027, 1, 2), strip.last())
    }

    @Test
    fun `initialDateStrip keeps default window when selected date is inside it`() {
        val today = LocalDate.of(2026, 12, 20)
        val strip = initialDateStrip(today, LocalDate.of(2026, 12, 25))

        assertEquals(days(today, 14), strip)
    }

    @Test
    fun `initialDateStrip with selected today returns default window`() {
        val today = LocalDate.of(2026, 12, 20)
        assertEquals(days(today, 14), initialDateStrip(today, today))
    }

    @Test
    fun `initialDateStrip extends to far future selected date`() {
        val today = LocalDate.of(2026, 12, 20)
        val selected = LocalDate.of(2027, 1, 19)
        val strip = initialDateStrip(today, selected)

        assertEquals(31, strip.size)
        assertEquals(today, strip.first())
        assertEquals(selected, strip.last())
        assertEquals(days(today, 31), strip)
    }

    @Test
    fun `initialDateStrip starts from past selected date`() {
        val today = LocalDate.of(2026, 12, 20)
        val selected = LocalDate.of(2026, 12, 17)
        val strip = initialDateStrip(today, selected)

        assertEquals(14, strip.size)
        assertEquals(selected, strip.first())
        assertEquals(days(selected, 14), strip)
        assertEquals(LocalDate.of(2026, 12, 30), strip.last())
    }

    @Test
    fun `initialDateStrip rejects non positive minCount`() {
        val today = LocalDate.of(2026, 12, 20)
        assertThrows(IllegalArgumentException::class.java) {
            initialDateStrip(today, null, minCount = 0)
        }
        assertThrows(IllegalArgumentException::class.java) {
            initialDateStrip(today, null, minCount = -1)
        }
    }
}
