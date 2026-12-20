package com.pomni.app.ui.calendar

import com.pomni.app.data.db.Reminder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset

class CalendarDataTest {

    private val utc: ZoneId = ZoneOffset.UTC
    private val moscow: ZoneId = ZoneId.of("Europe/Moscow")

    private fun epoch(iso: String): Long = Instant.parse(iso).toEpochMilli()

    private fun reminder(
        id: Long,
        dueAtUtc: Long = 1,
        isCompleted: Boolean = true,
        completedAtUtc: Long? = null,
        completionComment: String? = null,
    ) = Reminder(
        id = id,
        text = "Напоминание $id",
        dueAtUtc = dueAtUtc,
        isCompleted = isCompleted,
        createdAtUtc = 1,
        completedAtUtc = completedAtUtc,
        completionComment = completionComment,
    )

    // --- completionTime ---

    @Test
    fun `completionTime prefers completedAtUtc over dueAtUtc`() {
        assertEquals(500L, completionTime(reminder(1, dueAtUtc = 100, completedAtUtc = 500)))
    }

    @Test
    fun `completionTime falls back to dueAtUtc for legacy completed`() {
        assertEquals(100L, completionTime(reminder(1, dueAtUtc = 100, completedAtUtc = null)))
    }

    // --- groupByDay ---

    @Test
    fun `groupByDay groups completed reminders by local completion date`() {
        val done1 = reminder(1, completedAtUtc = epoch("2026-12-20T09:00:00Z"))
        val done2 = reminder(2, completedAtUtc = epoch("2026-12-20T18:00:00Z"))
        val done3 = reminder(3, completedAtUtc = epoch("2026-12-21T10:00:00Z"))

        val result = groupByDay(listOf(done2, done1, done3), utc)

        assertEquals(setOf(LocalDate.of(2026, 12, 20), LocalDate.of(2026, 12, 21)), result.keys)
        assertEquals(listOf(1L, 2L), result[LocalDate.of(2026, 12, 20)]!!.map { it.id })
        assertEquals(listOf(3L), result[LocalDate.of(2026, 12, 21)]!!.map { it.id })
    }

    @Test
    fun `groupByDay ignores active reminders`() {
        val active = reminder(1, isCompleted = false, dueAtUtc = epoch("2026-12-20T09:00:00Z"))
        val done = reminder(2, completedAtUtc = epoch("2026-12-20T09:00:00Z"))

        val result = groupByDay(listOf(active, done), utc)

        assertEquals(
            mapOf(LocalDate.of(2026, 12, 20) to listOf(2L)),
            result.mapValues { entry -> entry.value.map { it.id } },
        )
    }

    @Test
    fun `groupByDay uses dueAtUtc for legacy completed without completedAtUtc`() {
        val legacy = reminder(1, dueAtUtc = epoch("2026-12-18T12:00:00Z"), completedAtUtc = null)

        val result = groupByDay(listOf(legacy), utc)

        assertEquals(
            mapOf(LocalDate.of(2026, 12, 18) to listOf(1L)),
            result.mapValues { entry -> entry.value.map { it.id } },
        )
    }

    @Test
    fun `groupByDay sorts by effective time and breaks ties by id`() {
        val later = epoch("2026-12-20T10:00:00Z")
        val earlier = epoch("2026-12-20T09:00:00Z")
        val reminders = listOf(
            reminder(5, completedAtUtc = later),
            reminder(2, completedAtUtc = later),
            reminder(9, completedAtUtc = earlier),
            reminder(1, dueAtUtc = later, completedAtUtc = null),
        )

        val result = groupByDay(reminders, utc)

        assertEquals(
            listOf(9L, 1L, 2L, 5L),
            result[LocalDate.of(2026, 12, 20)]!!.map { it.id },
        )
    }

    @Test
    fun `groupByDay uses zone for day boundary`() {
        val lateCompleted = reminder(1, completedAtUtc = epoch("2026-12-19T23:30:00Z"))
        val legacyLate = reminder(2, dueAtUtc = epoch("2026-12-19T23:30:00Z"), completedAtUtc = null)

        assertEquals(
            setOf(LocalDate.of(2026, 12, 19)),
            groupByDay(listOf(lateCompleted), utc).keys,
        )
        assertEquals(
            setOf(LocalDate.of(2026, 12, 20)),
            groupByDay(listOf(lateCompleted), moscow).keys,
        )
        assertEquals(
            setOf(LocalDate.of(2026, 12, 20)),
            groupByDay(listOf(legacyLate), moscow).keys,
        )
    }

    @Test
    fun `groupByDay omits days without completed reminders`() {
        val done = reminder(1, completedAtUtc = epoch("2026-12-20T09:00:00Z"))

        val result = groupByDay(listOf(done), utc)

        assertEquals(setOf(LocalDate.of(2026, 12, 20)), result.keys)
    }

    @Test
    fun `groupByDay returns empty map for empty list`() {
        assertTrue(groupByDay(emptyList(), utc).isEmpty())
    }

    // --- monthGrid ---

    @Test
    fun `monthGrid returns 42 cells monday first for december 2026`() {
        val grid = monthGrid(YearMonth.of(2026, 12))

        assertEquals(42, grid.size)
        assertNull(grid[0])
        assertEquals(LocalDate.of(2026, 12, 1), grid[1])
        (1..31).forEach { day ->
            assertEquals(LocalDate.of(2026, 12, day), grid[day])
        }
        (32..41).forEach { index -> assertNull(grid[index]) }
    }

    @Test
    fun `monthGrid starts on monday when month starts on monday`() {
        val grid = monthGrid(YearMonth.of(2026, 6))

        assertEquals(42, grid.size)
        assertEquals(LocalDate.of(2026, 6, 1), grid[0])
        assertEquals(LocalDate.of(2026, 6, 30), grid[29])
        assertEquals(30, grid.count { it != null })
        (30..41).forEach { index -> assertNull(grid[index]) }
    }

    @Test
    fun `monthGrid pads leading days when month starts on sunday`() {
        val grid = monthGrid(YearMonth.of(2026, 2))

        assertEquals(42, grid.size)
        (0..5).forEach { index -> assertNull(grid[index]) }
        assertEquals(LocalDate.of(2026, 2, 1), grid[6])
        assertEquals(LocalDate.of(2026, 2, 28), grid[33])
        (34..41).forEach { index -> assertNull(grid[index]) }
        assertEquals(28, grid.count { it != null })
    }

    @Test
    fun `monthGrid handles leap february`() {
        val grid = monthGrid(YearMonth.of(2028, 2))

        assertEquals(29, grid.count { it != null })
        assertEquals(LocalDate.of(2028, 2, 1), grid[1])
        assertEquals(LocalDate.of(2028, 2, 29), grid[29])
        (30..41).forEach { index -> assertNull(grid[index]) }
    }

    @Test
    fun `monthGrid always has 42 cells`() {
        (1..12).forEach { month ->
            assertEquals(42, monthGrid(YearMonth.of(2026, month)).size)
            assertEquals(42, monthGrid(YearMonth.of(2027, month)).size)
        }
    }

    // --- groupActiveByDay ---

    @Test
    fun `groupActiveByDay groups active reminders by local due date in zone`() {
        val late = reminder(1, dueAtUtc = epoch("2030-07-15T23:30:00Z"), isCompleted = false)
        val nextDay = reminder(2, dueAtUtc = epoch("2030-07-16T18:00:00Z"), isCompleted = false)
        val earlier = reminder(3, dueAtUtc = epoch("2030-07-14T09:00:00Z"), isCompleted = false)

        assertEquals(
            mapOf(
                LocalDate.of(2030, 7, 14) to listOf(3L),
                LocalDate.of(2030, 7, 16) to listOf(1L, 2L),
            ),
            groupActiveByDay(listOf(nextDay, late, earlier), moscow)
                .mapValues { entry -> entry.value.map { it.id } },
        )
        assertEquals(
            mapOf(
                LocalDate.of(2030, 7, 14) to listOf(3L),
                LocalDate.of(2030, 7, 15) to listOf(1L),
                LocalDate.of(2030, 7, 16) to listOf(2L),
            ),
            groupActiveByDay(listOf(nextDay, late, earlier), utc)
                .mapValues { entry -> entry.value.map { it.id } },
        )
    }

    @Test
    fun `groupActiveByDay ignores completed reminders`() {
        val active = reminder(1, dueAtUtc = epoch("2030-07-16T09:00:00Z"), isCompleted = false)
        val done = reminder(
            2,
            dueAtUtc = epoch("2030-07-16T10:00:00Z"),
            isCompleted = true,
            completedAtUtc = epoch("2030-07-16T11:00:00Z"),
        )

        val result = groupActiveByDay(listOf(active, done), utc)

        assertEquals(
            mapOf(LocalDate.of(2030, 7, 16) to listOf(1L)),
            result.mapValues { entry -> entry.value.map { it.id } },
        )
    }

    @Test
    fun `groupActiveByDay sorts by dueAtUtc and breaks ties by id`() {
        val later = epoch("2030-07-16T10:00:00Z")
        val earlier = epoch("2030-07-16T09:00:00Z")

        val result = groupActiveByDay(
            listOf(
                reminder(5, dueAtUtc = later, isCompleted = false),
                reminder(2, dueAtUtc = later, isCompleted = false),
                reminder(9, dueAtUtc = earlier, isCompleted = false),
            ),
            utc,
        )

        assertEquals(listOf(9L, 2L, 5L), result[LocalDate.of(2030, 7, 16)]!!.map { it.id })
    }

    @Test
    fun `groupActiveByDay groups by dueAtUtc even when completedAtUtc is set`() {
        val active = reminder(
            1,
            dueAtUtc = epoch("2030-07-16T09:00:00Z"),
            isCompleted = false,
            completedAtUtc = epoch("2030-07-18T09:00:00Z"),
        )

        val result = groupActiveByDay(listOf(active), utc)

        assertEquals(setOf(LocalDate.of(2030, 7, 16)), result.keys)
    }

    @Test
    fun `groupActiveByDay omits days without active reminders and handles empty list`() {
        val active = reminder(1, dueAtUtc = epoch("2030-07-16T09:00:00Z"), isCompleted = false)
        val done = reminder(
            2,
            dueAtUtc = epoch("2030-07-20T09:00:00Z"),
            isCompleted = true,
            completedAtUtc = epoch("2030-07-20T10:00:00Z"),
        )

        assertEquals(setOf(LocalDate.of(2030, 7, 16)), groupActiveByDay(listOf(active, done), utc).keys)
        assertTrue(groupActiveByDay(emptyList(), utc).isEmpty())
    }

    // --- formatRelativeDuration ---

    private fun minutes(value: Long): Long = value * 60_000L

    @Test
    fun `formatRelativeDuration formats hours and minutes`() {
        assertEquals("3 ч 20 мин", formatRelativeDuration(minutes(200)))
        assertEquals("1 ч", formatRelativeDuration(minutes(60)))
        assertEquals("45 мин", formatRelativeDuration(minutes(45)))
        assertEquals("1 ч 1 мин", formatRelativeDuration(minutes(61)))
    }

    @Test
    fun `formatRelativeDuration formats days`() {
        assertEquals("1 дн.", formatRelativeDuration(minutes(24 * 60)))
        assertEquals("2 дн. 4 ч", formatRelativeDuration(minutes((2 * 24 + 4) * 60)))
        assertEquals("2 дн. 4 ч", formatRelativeDuration(minutes((2 * 24 + 4) * 60 + 59)))
    }

    @Test
    fun `formatRelativeDuration returns null for less than a minute or negative`() {
        assertNull(formatRelativeDuration(59_000L))
        assertNull(formatRelativeDuration(0L))
        assertNull(formatRelativeDuration(-1L))
    }
}
