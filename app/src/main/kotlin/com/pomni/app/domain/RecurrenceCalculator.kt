package com.pomni.app.domain

import com.pomni.app.data.db.Recurrence
import java.time.DayOfWeek
import java.time.ZoneId

object RecurrenceCalculator {
    fun next(
        previousDueAtUtc: Long,
        recurrence: Recurrence,
        selectedDays: Set<DayOfWeek>,
        zone: ZoneId,
    ): Long = TODO()
}
