package com.pomni.app.ui.analytics

import com.pomni.app.data.db.CompletionVersion
import com.pomni.app.data.db.Reminder
import com.pomni.app.data.db.Topic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId

class AnalyticsDataTest {

    private val zone: ZoneId = ZoneId.of("Europe/Moscow")

    private fun millis(date: LocalDateTime): Long = date.atZone(zone).toInstant().toEpochMilli()

    private fun reminder(
        id: Long,
        text: String,
        due: LocalDateTime,
        created: LocalDateTime,
        topicId: Long? = null,
        completed: Boolean = false,
    ) = Reminder(
        id = id,
        text = text,
        dueAtUtc = millis(due),
        topicId = topicId,
        isCompleted = completed,
        createdAtUtc = millis(created),
        completedAtUtc = if (completed) millis(due) else null,
    )

    private fun version(
        id: Long,
        reminderId: Long,
        completed: LocalDateTime,
        due: LocalDateTime,
        isCurrent: Boolean = true,
    ) = CompletionVersion(
        id = id,
        reminderId = reminderId,
        completedAtUtc = millis(completed),
        dueAtUtc = millis(due),
        isCurrent = isCurrent,
    )

    @Test
    fun `analyticsCompletions maps version to reminder title and first topic`() {
        val topics = listOf(Topic(id = 7L, name = "Дом", createdAtUtc = 1L, colorKey = "green"))
        val active = listOf(
            reminder(1L, "Купить продукты", LocalDateTime.of(2026, 12, 21, 18, 0), LocalDateTime.of(2026, 12, 20, 10, 0), topicId = 7L),
        )
        val versions = listOf(
            version(10L, 1L, LocalDateTime.of(2026, 12, 21, 14, 0), LocalDateTime.of(2026, 12, 21, 18, 0), isCurrent = false),
            version(11L, 99L, LocalDateTime.of(2026, 12, 20, 9, 0), LocalDateTime.of(2026, 12, 20, 9, 0)),
        )

        val completions = analyticsCompletions(active, emptyList(), versions, topics)

        assertEquals(2, completions.size)
        val first = completions.first { it.reminderId == 1L }
        assertEquals("Купить продукты", first.title)
        assertEquals("Дом", first.topicName)
        assertEquals("green", first.topicColorKey)
        assertEquals(7L, first.topicId)
        val orphan = completions.first { it.reminderId == 99L }
        assertEquals("", orphan.title)
        assertNull(orphan.topicId)
        assertNull(orphan.topicName)
    }

    @Test
    fun `completedCountByDate counts only dates inside range using local zone`() {
        val completions = listOf(
            AnalyticsCompletion(1, "A", millis(LocalDateTime.of(2026, 12, 21, 23, 30)), 0, null, null, null),
            AnalyticsCompletion(2, "B", millis(LocalDateTime.of(2026, 12, 22, 0, 30)), 0, null, null, null),
            AnalyticsCompletion(3, "C", millis(LocalDateTime.of(2026, 12, 21, 10, 0)), 0, null, null, null),
        )

        val counts = completedCountByDate(
            completions,
            LocalDate.of(2026, 12, 21),
            LocalDate.of(2026, 12, 21),
            zone,
        )

        assertEquals(2, counts[LocalDate.of(2026, 12, 21)])
        assertNull(counts[LocalDate.of(2026, 12, 22)])
    }

    @Test
    fun `heatLevel maps counts to five levels`() {
        assertEquals(0, heatLevel(0))
        assertEquals(1, heatLevel(1))
        assertEquals(2, heatLevel(2))
        assertEquals(2, heatLevel(3))
        assertEquals(3, heatLevel(4))
        assertEquals(3, heatLevel(6))
        assertEquals(4, heatLevel(7))
        assertEquals(4, heatLevel(20))
    }

    @Test
    fun `buildYearHeatmap covers whole year with week columns and future cells empty`() {
        val today = LocalDate.of(2026, 12, 21)
        val completions = listOf(
            AnalyticsCompletion(1, "A", millis(LocalDateTime.of(2026, 12, 21, 12, 0)), 0, null, null, null),
            AnalyticsCompletion(2, "B", millis(LocalDateTime.of(2026, 12, 21, 13, 0)), 0, null, null, null),
            AnalyticsCompletion(3, "C", millis(LocalDateTime.of(2026, 1, 1, 9, 0)), 0, null, null, null),
        )

        val heatmap = buildYearHeatmap(2026, today, completions, zone)

        assertTrue(heatmap.weeks.size in 52..53)
        assertTrue(heatmap.weeks.all { it.days.size == 7 })
        val jan1Week = heatmap.weeks.first { week -> week.days.any { it?.date == LocalDate.of(2026, 1, 1) } }
        assertEquals("янв", jan1Week.monthLabel)
        assertEquals(1, jan1Week.days.first { it?.date == LocalDate.of(2026, 1, 1) }?.count)
        val dec1Week = heatmap.weeks.first { week -> week.days.any { it?.date == LocalDate.of(2026, 12, 1) } }
        assertEquals("дек", dec1Week.monthLabel)
        val allDays = heatmap.weeks.flatMap { it.days }.filterNotNull()
        assertTrue(allDays.all { !it.date.isAfter(today) })
        val todayCell = allDays.first { it.date == today }
        assertEquals(2, todayCell.count)
        // Дни до начала года не попадают в ленту.
        assertTrue(heatmap.weeks.flatMap { it.days }.filterNotNull().all { it.date.year == 2026 })
    }

    @Test
    fun `buildMonthDays returns monday-first grid with leading blanks`() {
        val days = buildMonthDays(YearMonth.of(2026, 12))

        assertEquals(1, days.takeWhile { it == null }.size) // 1 декабря 2026 — вторник
        assertEquals(LocalDate.of(2026, 12, 1), days.first { it != null })
        assertEquals(LocalDate.of(2026, 12, 31), days.last())
        assertEquals(32, days.size)
    }

    @Test
    fun `weekRange and periodRange return expected ranges`() {
        val sunday = LocalDate.of(2026, 12, 27)
        assertEquals(LocalDate.of(2026, 12, 21) to LocalDate.of(2026, 12, 27), weekRange(sunday))
        assertEquals(
            LocalDate.of(2026, 12, 1) to LocalDate.of(2026, 12, 30),
            periodRange(LocalDate.of(2026, 12, 30), 30),
        )
        assertEquals(
            LocalDate.of(2026, 12, 30) to LocalDate.of(2026, 12, 30),
            periodRange(LocalDate.of(2026, 12, 30), 1),
        )
    }

    @Test
    fun `analyticsStats counts completed created and progress for occurred instances only`() {
        val now = millis(LocalDateTime.of(2026, 12, 21, 12, 0))
        val active = listOf(
            reminder(1L, "Ожидает", LocalDateTime.of(2026, 12, 15, 10, 0), LocalDateTime.of(2026, 12, 1, 9, 0)),
            reminder(2L, "Будущее", LocalDateTime.of(2026, 12, 25, 10, 0), LocalDateTime.of(2026, 12, 2, 9, 0)),
        )
        val completed = listOf(
            reminder(3L, "Готово", LocalDateTime.of(2026, 12, 10, 10, 0), LocalDateTime.of(2026, 11, 30, 9, 0), completed = true),
        )
        val versions = listOf(
            version(11L, 3L, LocalDateTime.of(2026, 12, 11, 10, 0), LocalDateTime.of(2026, 12, 10, 10, 0)),
            version(12L, 1L, LocalDateTime.of(2026, 12, 15, 11, 0), LocalDateTime.of(2026, 12, 20, 10, 0), isCurrent = false),
        )
        val all = active + completed
        val completions = analyticsCompletions(active, completed, versions, emptyList())

        val stats = analyticsStats(
            from = LocalDate.of(2026, 12, 1),
            to = LocalDate.of(2026, 12, 31),
            nowMillis = now,
            completions = completions,
            active = active,
            allReminders = all,
            versions = versions,
            zone = zone,
        )

        // Выполнено по дате выполнения: версии 11 и 12 (обе в декабре).
        assertEquals(2, stats.completed)
        // Создано: 2 активных в декабре, выполненное создано 30 ноября.
        assertEquals(2, stats.created)
        // Наступившие сроки в декабре <= now: версия 11 (10 дек) + версия 12 (20 дек) + активное 15 дек = 3;
        // выполнено из них 2 → 67%.
        assertEquals(67, stats.progressPercent)
    }

    @Test
    fun `categoryShares groups completions by topic including untagged`() {
        val topics = listOf(
            Topic(id = 1L, name = "Дом", createdAtUtc = 1L, colorKey = "green"),
            Topic(id = 2L, name = "Работа", createdAtUtc = 1L, colorKey = "blue"),
        )
        val completed = listOf(
            reminder(1L, "A", LocalDateTime.of(2026, 12, 21, 10, 0), LocalDateTime.of(2026, 12, 1, 9, 0), topicId = 1L, completed = true),
            reminder(2L, "B", LocalDateTime.of(2026, 12, 21, 11, 0), LocalDateTime.of(2026, 12, 1, 9, 0), topicId = 1L, completed = true),
            reminder(3L, "C", LocalDateTime.of(2026, 12, 21, 12, 0), LocalDateTime.of(2026, 12, 1, 9, 0), topicId = 2L, completed = true),
            reminder(4L, "D", LocalDateTime.of(2026, 12, 21, 13, 0), LocalDateTime.of(2026, 12, 1, 9, 0), completed = true),
        )
        val versions = listOf(
            version(1L, 1L, LocalDateTime.of(2026, 12, 21, 10, 0), LocalDateTime.of(2026, 12, 21, 10, 0)),
            version(2L, 2L, LocalDateTime.of(2026, 12, 21, 11, 0), LocalDateTime.of(2026, 12, 21, 11, 0)),
            version(3L, 3L, LocalDateTime.of(2026, 12, 21, 12, 0), LocalDateTime.of(2026, 12, 21, 12, 0)),
            version(4L, 4L, LocalDateTime.of(2026, 12, 21, 13, 0), LocalDateTime.of(2026, 12, 21, 13, 0)),
        )
        val completions = analyticsCompletions(emptyList(), completed, versions, topics)

        val shares = categoryShares(
            completions,
            LocalDate.of(2026, 12, 1),
            LocalDate.of(2026, 12, 31),
            zone,
        )

        assertEquals(3, shares.size)
        assertEquals("Дом", shares[0].name)
        assertEquals(2, shares[0].count)
        assertEquals(50, shares[0].percent)
        assertEquals("green", shares[0].colorKey)
        val untagged = shares.first { it.name == null }
        assertEquals(1, untagged.count)
        assertEquals(25, untagged.percent)
    }

    @Test
    fun `insights need at least three completions`() {
        val completions = listOf(
            AnalyticsCompletion(1, "A", millis(LocalDateTime.of(2026, 12, 15, 10, 0)), 0, null, null, null),
            AnalyticsCompletion(2, "B", millis(LocalDateTime.of(2026, 12, 16, 10, 0)), 0, null, null, null),
        )
        val insights = computeInsights(LocalDate.of(2026, 12, 15), LocalDate.of(2026, 12, 21), completions, zone)

        assertFalse(insights.hasEnoughData)
        assertNull(insights.peakWeekday)
        assertNull(insights.peakTimeBucket)
        assertEquals(2, insights.totalCompleted)
    }

    @Test
    fun `insights find peak weekday time bucket and compare with previous period`() {
        val current = listOf(
            AnalyticsCompletion(1, "A", millis(LocalDateTime.of(2026, 12, 15, 10, 0)), 0, null, null, null),
            AnalyticsCompletion(2, "B", millis(LocalDateTime.of(2026, 12, 15, 18, 0)), 0, null, null, null),
            AnalyticsCompletion(3, "C", millis(LocalDateTime.of(2026, 12, 16, 19, 0)), 0, null, null, null),
            AnalyticsCompletion(4, "D", millis(LocalDateTime.of(2026, 12, 17, 20, 0)), 0, null, null, null),
        )
        val previous = listOf(
            AnalyticsCompletion(5, "E", millis(LocalDateTime.of(2026, 12, 8, 9, 0)), 0, null, null, null),
            AnalyticsCompletion(6, "F", millis(LocalDateTime.of(2026, 12, 9, 9, 0)), 0, null, null, null),
            AnalyticsCompletion(7, "G", millis(LocalDateTime.of(2026, 12, 10, 9, 0)), 0, null, null, null),
        )

        val insights = computeInsights(
            LocalDate.of(2026, 12, 15),
            LocalDate.of(2026, 12, 21),
            current + previous,
            zone,
        )

        assertTrue(insights.hasEnoughData)
        assertEquals(4, insights.totalCompleted)
        assertEquals(DayOfWeek.TUESDAY, insights.peakWeekday)
        assertEquals(2, insights.peakWeekdayCount)
        assertEquals(PeakTimeBucket.EVENING, insights.peakTimeBucket)
        assertEquals(3, insights.peakTimeCount)
        assertEquals(3, insights.previousPeriodCompleted)
        assertEquals(33, insights.comparisonPercent)
    }

    @Test
    fun `dayDetail returns completed events and created reminders for date`() {
        val date = LocalDate.of(2026, 12, 21)
        val active = listOf(
            reminder(1L, "Создано в день", LocalDateTime.of(2026, 12, 25, 10, 0), LocalDateTime.of(2026, 12, 21, 9, 0)),
            reminder(2L, "Создано раньше", LocalDateTime.of(2026, 12, 25, 10, 0), LocalDateTime.of(2026, 12, 20, 9, 0)),
        )
        val completed = listOf(
            reminder(3L, "Позже", LocalDateTime.of(2026, 12, 21, 15, 0), LocalDateTime.of(2026, 12, 1, 9, 0), completed = true),
        )
        val versions = listOf(
            version(1L, 3L, LocalDateTime.of(2026, 12, 21, 15, 0), LocalDateTime.of(2026, 12, 21, 15, 0)),
            version(2L, 3L, LocalDateTime.of(2026, 12, 21, 9, 30), LocalDateTime.of(2026, 12, 21, 9, 30), isCurrent = false),
        )
        val completions = analyticsCompletions(active, completed, versions, emptyList())

        val detail = dayDetail(date, completions, active + completed, zone)

        assertEquals(2, detail.completed.size)
        assertEquals("Позже", detail.completed.first().title) // отсортировано по времени выполнения
        assertEquals(1, detail.created.size)
        assertEquals("Создано в день", detail.created.single().text)
        assertNotNull(detail.completed.first().completedAtUtc)
    }
}
