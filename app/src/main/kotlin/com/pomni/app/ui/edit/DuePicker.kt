package com.pomni.app.ui.edit

import com.pomni.app.ui.DATE_STRIP_DEFAULT_DAYS
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

const val TIME_SLOT_STEP_MINUTES = 15

fun timeSlots(stepMinutes: Int = TIME_SLOT_STEP_MINUTES): List<LocalTime> {
    TODO("not implemented")
}

fun dueAtMillis(date: LocalDate, time: LocalTime, zone: ZoneId): Long {
    TODO("not implemented")
}

fun firstAllowedSlot(nowUtc: Long, zone: ZoneId, stepMinutes: Int = TIME_SLOT_STEP_MINUTES): Long {
    TODO("not implemented")
}

fun initialDateStrip(today: LocalDate, selected: LocalDate?, minCount: Int = DATE_STRIP_DEFAULT_DAYS): List<LocalDate> {
    TODO("not implemented")
}
