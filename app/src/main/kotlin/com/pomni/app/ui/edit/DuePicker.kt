package com.pomni.app.ui.edit

import com.pomni.app.ui.DATE_STRIP_DEFAULT_DAYS
import com.pomni.app.ui.dateStripDays
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

const val TIME_SLOT_STEP_MINUTES = 15

private const val MINUTES_PER_DAY = 1440

fun timeSlots(stepMinutes: Int = TIME_SLOT_STEP_MINUTES): List<LocalTime> {
    require(stepMinutes in 1..MINUTES_PER_DAY && MINUTES_PER_DAY % stepMinutes == 0) {
        "stepMinutes must divide 1440: $stepMinutes"
    }
    return (0 until MINUTES_PER_DAY step stepMinutes).map { LocalTime.of(it / 60, it % 60) }
}

fun dueAtMillis(date: LocalDate, time: LocalTime, zone: ZoneId): Long =
    LocalDateTime.of(date, time).atZone(zone).toInstant().toEpochMilli()

fun firstAllowedSlot(nowUtc: Long, zone: ZoneId, stepMinutes: Int = TIME_SLOT_STEP_MINUTES): Long {
    val slots = timeSlots(stepMinutes)
    val today = Instant.ofEpochMilli(nowUtc).atZone(zone).toLocalDate()
    val nextSlot = slots.firstOrNull { slot -> dueAtMillis(today, slot, zone) > nowUtc }
    return if (nextSlot != null) {
        dueAtMillis(today, nextSlot, zone)
    } else {
        dueAtMillis(today.plusDays(1), slots.first(), zone)
    }
}

fun initialDateStrip(
    today: LocalDate,
    selected: LocalDate?,
    minCount: Int = DATE_STRIP_DEFAULT_DAYS,
): List<LocalDate> {
    require(minCount > 0) { "minCount must be positive: $minCount" }
    val start = if (selected != null && selected < today) selected else today
    val count = if (selected != null && selected > start) {
        maxOf(minCount, ChronoUnit.DAYS.between(start, selected).toInt() + 1)
    } else {
        minCount
    }
    return dateStripDays(start, count)
}
