package com.pomni.app.domain

import com.pomni.app.data.db.Recurrence
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

object RecurrenceCalculator {
    fun next(
        previousDueAtUtc: Long,
        recurrence: Recurrence,
        selectedDays: Set<DayOfWeek>,
        zone: ZoneId,
    ): Long {
        if (recurrence == Recurrence.NONE) return previousDueAtUtc
        val zoned = Instant.ofEpochMilli(previousDueAtUtc).atZone(zone)
        val nextZoned: ZonedDateTime = when (recurrence) {
            Recurrence.NONE -> zoned
            Recurrence.DAILY -> zoned.plusDays(1)
            Recurrence.WEEKLY -> zoned.plusWeeks(1)
            Recurrence.MONTHLY -> zoned.plusMonths(1)
            Recurrence.CUSTOM_DAYS -> {
                require(selectedDays.isNotEmpty()) { "selectedDays must not be empty for CUSTOM_DAYS" }
                (1..7).asSequence()
                    .map { zoned.plusDays(it.toLong()) }
                    .first { it.dayOfWeek in selectedDays }
            }
        }
        return nextZoned.toInstant().toEpochMilli()
    }
}
