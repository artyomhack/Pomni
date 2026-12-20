package com.pomni.app.ui

import com.pomni.app.R
import com.pomni.app.data.TimeFormat
import com.pomni.app.data.db.Recurrence
import com.pomni.app.data.db.Urgency
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

fun formatClockTime(hour: Int, minute: Int, timeFormat: TimeFormat = TimeFormat.HOURS_24): String =
    when (timeFormat) {
        TimeFormat.HOURS_24 -> String.format(Locale.ROOT, "%02d:%02d", hour, minute)
        TimeFormat.HOURS_12 -> String.format(Locale.US, "%d:%02d %s", hour12(hour), minute, period(hour))
    }

/** Время без AM/PM для крупного заголовка (период показывается отдельно). */
fun formatClockMain(hour: Int, minute: Int, timeFormat: TimeFormat): String =
    when (timeFormat) {
        TimeFormat.HOURS_24 -> String.format(Locale.ROOT, "%02d:%02d", hour, minute)
        TimeFormat.HOURS_12 -> String.format(Locale.US, "%d:%02d", hour12(hour), minute)
    }

fun formatClockPeriod(hour: Int, timeFormat: TimeFormat): String? =
    if (timeFormat == TimeFormat.HOURS_12) period(hour) else null

fun formatClockTime(
    utcMillis: Long,
    zone: ZoneId = ZoneId.systemDefault(),
    timeFormat: TimeFormat = TimeFormat.HOURS_24,
): String {
    val zoned = Instant.ofEpochMilli(utcMillis).atZone(zone)
    return formatClockTime(zoned.hour, zoned.minute, timeFormat)
}

/** Подпись часа на шкале таймлайна: «10:00» или «10 AM» / «10 PM». */
fun formatHourLabel(hour: Int, timeFormat: TimeFormat = TimeFormat.HOURS_24): String =
    when (timeFormat) {
        TimeFormat.HOURS_24 -> String.format(Locale.ROOT, "%02d:00", hour)
        TimeFormat.HOURS_12 -> String.format(Locale.US, "%d %s", hour12(hour), period(hour))
    }

private fun hour12(hour: Int): Int = when (val h = hour % 12) {
    0 -> 12
    else -> h
}

private fun period(hour: Int): String = if (hour < 12) "AM" else "PM"

fun formatDueAt(utcMillis: Long, timeFormat: TimeFormat = TimeFormat.HOURS_24): String {
    val zoned = Instant.ofEpochMilli(utcMillis).atZone(ZoneId.systemDefault())
    val date = zoned.format(DateTimeFormatter.ofPattern("dd.MM.yyyy", Locale.getDefault()))
    return "$date ${formatClockTime(zoned.hour, zoned.minute, timeFormat)}"
}

/** Время для карточки списка: сегодня — время, в другой день — «dd.MM время». */
fun formatListTime(
    utcMillis: Long,
    nowMillis: Long = System.currentTimeMillis(),
    zone: ZoneId = ZoneId.systemDefault(),
    timeFormat: TimeFormat = TimeFormat.HOURS_24,
): String {
    val zoned = Instant.ofEpochMilli(utcMillis).atZone(zone)
    val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
    val time = formatClockTime(zoned.hour, zoned.minute, timeFormat)
    return if (zoned.toLocalDate() == today) {
        time
    } else {
        "${zoned.format(DateTimeFormatter.ofPattern("dd.MM", Locale.ROOT))} $time"
    }
}

/** Короткая дата для формы: «20 дек 2026». */
fun formatShortDate(date: LocalDate): String =
    date.format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.forLanguageTag("ru")))
        .replace(".", "")

fun urgencyLabelRes(urgency: Urgency): Int = when (urgency) {
    Urgency.NORMAL -> R.string.urgency_normal
    Urgency.IMPORTANT -> R.string.urgency_important
    Urgency.URGENT -> R.string.urgency_urgent
}

fun recurrenceLabelRes(recurrence: Recurrence): Int = when (recurrence) {
    Recurrence.NONE -> R.string.recurrence_none
    Recurrence.DAILY -> R.string.recurrence_daily
    Recurrence.WEEKLY -> R.string.recurrence_weekly
    Recurrence.MONTHLY -> R.string.recurrence_monthly
    Recurrence.CUSTOM_DAYS -> R.string.recurrence_custom_days
}

fun dayLabelRes(day: DayOfWeek): Int = when (day) {
    DayOfWeek.MONDAY -> R.string.day_mon
    DayOfWeek.TUESDAY -> R.string.day_tue
    DayOfWeek.WEDNESDAY -> R.string.day_wed
    DayOfWeek.THURSDAY -> R.string.day_thu
    DayOfWeek.FRIDAY -> R.string.day_fri
    DayOfWeek.SATURDAY -> R.string.day_sat
    DayOfWeek.SUNDAY -> R.string.day_sun
}
