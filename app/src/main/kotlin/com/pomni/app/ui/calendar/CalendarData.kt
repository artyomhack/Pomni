package com.pomni.app.ui.calendar

import com.pomni.app.data.db.Reminder
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

fun completionTime(reminder: Reminder): Long {
    TODO("not implemented")
}

fun groupByDay(completed: List<Reminder>, zone: ZoneId): Map<LocalDate, List<Reminder>> {
    TODO("not implemented")
}

fun monthGrid(month: YearMonth): List<LocalDate?> {
    TODO("not implemented")
}
