package com.pomni.app.ui

import com.pomni.app.R
import com.pomni.app.data.db.Recurrence
import com.pomni.app.data.db.Urgency
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

fun formatDueAt(utcMillis: Long): String =
    Instant.ofEpochMilli(utcMillis)
        .atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm", Locale.getDefault()))

/** Время для карточки списка: сегодня — «HH:mm», в другой день — «dd.MM HH:mm». */
fun formatListTime(
    utcMillis: Long,
    nowMillis: Long = System.currentTimeMillis(),
    zone: ZoneId = ZoneId.systemDefault(),
): String {
    val zoned = Instant.ofEpochMilli(utcMillis).atZone(zone)
    val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
    val pattern = if (zoned.toLocalDate() == today) "HH:mm" else "dd.MM HH:mm"
    return zoned.format(DateTimeFormatter.ofPattern(pattern, Locale.ROOT))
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
