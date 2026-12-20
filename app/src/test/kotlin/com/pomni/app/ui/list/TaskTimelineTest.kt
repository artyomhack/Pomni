package com.pomni.app.ui.list

import com.pomni.app.data.db.Reminder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class TaskTimelineTest {

    private val zone: ZoneId = ZoneId.of("Europe/Moscow")

    private fun millis(date: LocalDateTime): Long = date.atZone(zone).toInstant().toEpochMilli()

    private fun reminder(
        id: Long,
        due: LocalDateTime,
        completed: Boolean = false,
        completedAt: LocalDateTime? = null,
    ) = Reminder(
        id = id,
        text = "R$id",
        dueAtUtc = millis(due),
        isCompleted = completed,
        createdAtUtc = 1,
        completedAtUtc = completedAt?.let(::millis),
    )

    @Test
    fun `dayTaskInfo counts active by due date and completed by completion date`() {
        val active = listOf(
            reminder(1, LocalDateTime.of(2026, 12, 21, 9, 0)),
            reminder(2, LocalDateTime.of(2026, 12, 22, 9, 0)),
        )
        val completed = listOf(
            reminder(
                id = 3,
                due = LocalDateTime.of(2026, 12, 22, 10, 0),
                completed = true,
                completedAt = LocalDateTime.of(2026, 12, 21, 12, 0),
            ),
        )
        val info = dayTaskInfo(active, completed, zone)
        val today = info[LocalDate.of(2026, 12, 21)]!!
        assertEquals(1, today.activeCount)
        assertEquals(1, today.completedCount)
        assertEquals(2, today.totalCount)
        assertEquals(false, today.allCompleted)
        val tomorrow = info[LocalDate.of(2026, 12, 22)]!!
        assertEquals(1, tomorrow.activeCount)
        assertEquals(0, tomorrow.completedCount)
        assertTrue(tomorrow.allCompleted.not())
    }

    @Test
    fun `dayTaskInfo marks day with only completed tasks as allCompleted`() {
        val completed = listOf(
            reminder(
                id = 1,
                due = LocalDateTime.of(2026, 12, 21, 10, 0),
                completed = true,
                completedAt = LocalDateTime.of(2026, 12, 21, 11, 0),
            ),
        )
        val info = dayTaskInfo(emptyList(), completed, zone)[LocalDate.of(2026, 12, 21)]!!
        assertTrue(info.allCompleted)
        assertEquals(1, info.totalCount)
    }

    @Test
    fun `buildTaskTimeline groups same time tasks and inserts gap and now marker`() {
        val day = LocalDate.of(2026, 12, 21)
        val tasks = listOf(
            reminder(1, LocalDateTime.of(2026, 12, 21, 10, 15)),
            reminder(2, LocalDateTime.of(2026, 12, 21, 10, 15)),
            reminder(3, LocalDateTime.of(2026, 12, 21, 14, 30)),
        )
        val now = millis(LocalDateTime.of(2026, 12, 21, 12, 0))
        val items = buildTaskTimeline(tasks, day, day, now, zone)

        val groups = items.filterIsInstance<TaskTimelineItem.Group>()
        assertEquals(2, groups.size)
        assertEquals(10, groups[0].hour)
        assertEquals(15, groups[0].minute)
        assertEquals(listOf(1L, 2L), groups[0].tasks.map { it.id })
        assertEquals(14, groups[1].hour)
        assertEquals(30, groups[1].minute)

        val gap = items.filterIsInstance<TaskTimelineItem.Gap>().single()
        assertEquals(4, gap.hours)

        val nowIndex = items.indexOfFirst { it is TaskTimelineItem.Now }
        val firstGroupIndex = items.indexOfFirst { it is TaskTimelineItem.Group }
        val secondGroupIndex = items.indexOfLast { it is TaskTimelineItem.Group }
        assertTrue(nowIndex in (firstGroupIndex + 1)..<secondGroupIndex)
    }

    @Test
    fun `buildTaskTimeline shows now marker before first task when now is earlier`() {
        val day = LocalDate.of(2026, 12, 21)
        val tasks = listOf(reminder(1, LocalDateTime.of(2026, 12, 21, 18, 0)))
        val now = millis(LocalDateTime.of(2026, 12, 21, 9, 0))
        val items = buildTaskTimeline(tasks, day, day, now, zone)
        assertTrue(items.first() is TaskTimelineItem.Now)
    }

    @Test
    fun `buildTaskTimeline omits now marker for another day`() {
        val today = LocalDate.of(2026, 12, 21)
        val day = LocalDate.of(2026, 12, 22)
        val tasks = listOf(reminder(1, LocalDateTime.of(2026, 12, 22, 10, 0)))
        val items = buildTaskTimeline(tasks, day, today, millis(LocalDateTime.of(2026, 12, 21, 12, 0)), zone)
        assertTrue(items.none { it is TaskTimelineItem.Now })
    }

    @Test
    fun `buildTaskTimeline returns empty list for empty day`() {
        val day = LocalDate.of(2026, 12, 21)
        assertTrue(buildTaskTimeline(emptyList(), day, day, 1L, zone).isEmpty())
    }
}
