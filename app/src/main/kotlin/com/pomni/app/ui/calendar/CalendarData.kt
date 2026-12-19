package com.pomni.app.ui.calendar

import com.pomni.app.data.db.Reminder
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

private const val MONTH_GRID_CELLS = 42

fun completionTime(reminder: Reminder): Long = reminder.completedAtUtc ?: reminder.dueAtUtc

fun groupByDay(completed: List<Reminder>, zone: ZoneId): Map<LocalDate, List<Reminder>> =
    completed.asSequence()
        .filter { it.isCompleted }
        .sortedWith(compareBy<Reminder> { completionTime(it) }.thenBy { it.id })
        .groupBy { Instant.ofEpochMilli(completionTime(it)).atZone(zone).toLocalDate() }

fun groupActiveByDay(active: List<Reminder>, zone: ZoneId): Map<LocalDate, List<Reminder>> {
    TODO("not implemented")
}

fun monthGrid(month: YearMonth): List<LocalDate?> {
    val firstDay = month.atDay(1)
    val gridStart = firstDay.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    return (0L until MONTH_GRID_CELLS.toLong()).map { offset ->
        val date = gridStart.plusDays(offset)
        if (YearMonth.from(date) == month) date else null
    }
}
