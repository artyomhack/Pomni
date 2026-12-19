package com.pomni.app.ui

import com.pomni.app.data.db.Reminder
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

const val DATE_STRIP_DEFAULT_DAYS = 14
const val DATE_STRIP_EXTEND_DAYS = 14

fun dateStripDays(startDate: LocalDate, count: Int): List<LocalDate> {
    if (count <= 0) return emptyList()
    return (0L until count.toLong()).map { startDate.plusDays(it) }
}

fun extendDateStrip(days: List<LocalDate>, stepDays: Int = DATE_STRIP_EXTEND_DAYS): List<LocalDate> {
    if (days.isEmpty() || stepDays <= 0) return days
    val nextStart = days.last().plusDays(1)
    return days + dateStripDays(nextStart, stepDays)
}

fun activeCountByDay(reminders: List<Reminder>, zone: ZoneId): Map<LocalDate, Int> =
    reminders.asSequence()
        .filter { !it.isCompleted }
        .groupingBy { Instant.ofEpochMilli(it.dueAtUtc).atZone(zone).toLocalDate() }
        .eachCount()
