package com.pomni.app.ui

import com.pomni.app.data.db.Reminder
import java.time.LocalDate
import java.time.ZoneId

const val DATE_STRIP_DEFAULT_DAYS = 14
const val DATE_STRIP_EXTEND_DAYS = 14

fun dateStripDays(startDate: LocalDate, count: Int): List<LocalDate> {
    TODO("not implemented")
}

fun extendDateStrip(days: List<LocalDate>, stepDays: Int = DATE_STRIP_EXTEND_DAYS): List<LocalDate> {
    TODO("not implemented")
}

fun activeCountByDay(reminders: List<Reminder>, zone: ZoneId): Map<LocalDate, Int> {
    TODO("not implemented")
}
