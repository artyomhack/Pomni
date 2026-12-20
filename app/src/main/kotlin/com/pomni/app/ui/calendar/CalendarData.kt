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

fun groupActiveByDay(active: List<Reminder>, zone: ZoneId): Map<LocalDate, List<Reminder>> =
    active.asSequence()
        .filter { !it.isCompleted }
        .sortedWith(compareBy<Reminder> { it.dueAtUtc }.thenBy { it.id })
        .groupBy { Instant.ofEpochMilli(it.dueAtUtc).atZone(zone).toLocalDate() }

/**
 * Длительность интервала в человекочитаемом виде («3 ч 20 мин», «2 дн. 4 ч»).
 * Возвращает null для интервала меньше минуты.
 */
fun formatRelativeDuration(diffMillis: Long): String? {
    if (diffMillis < 0) return null
    val totalMinutes = diffMillis / 60_000
    if (totalMinutes < 1) return null
    val days = totalMinutes / (24 * 60)
    val hours = (totalMinutes % (24 * 60)) / 60
    val minutes = totalMinutes % 60
    return when {
        days > 0 && hours > 0 -> "$days дн. $hours ч"
        days > 0 -> "$days дн."
        hours > 0 && minutes > 0 -> "$hours ч $minutes мин"
        hours > 0 -> "$hours ч"
        else -> "$minutes мин"
    }
}

fun monthGrid(month: YearMonth): List<LocalDate?> {
    val firstDay = month.atDay(1)
    val gridStart = firstDay.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    return (0L until MONTH_GRID_CELLS.toLong()).map { offset ->
        val date = gridStart.plusDays(offset)
        if (YearMonth.from(date) == month) date else null
    }
}
