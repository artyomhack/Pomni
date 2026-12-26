package com.pomni.app.ui.edit

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Время по умолчанию для нового напоминания:
 * - выбран будущий день — 09:00 этого дня;
 * - выбран сегодняшний (или прошедший) день — ближайший следующий полный час.
 */
fun defaultDueAtForNewReminder(
    selectedDay: LocalDate,
    today: LocalDate,
    nowMillis: Long,
    zone: ZoneId,
): Long {
    if (selectedDay.isAfter(today)) {
        return selectedDay.atTime(9, 0).atZone(zone).toInstant().toEpochMilli()
    }
    val nowZoned = Instant.ofEpochMilli(nowMillis).atZone(zone)
    var next = nowZoned.toLocalDate()
        .atTime(nowZoned.hour, 0)
        .plusHours(1)
    if (!next.isAfter(nowZoned.toLocalDateTime())) next = next.plusHours(1)
    return next.atZone(zone).toInstant().toEpochMilli()
}
