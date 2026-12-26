package com.pomni.app.ui.list

import com.pomni.app.data.db.Reminder
import com.pomni.app.data.db.Urgency
import com.pomni.app.data.db.resolvedTopicIds
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class ReminderFilterState(
    val selectedDay: LocalDate? = null,
    val selectedTopicIds: Set<Long> = emptySet(),
    val selectedUrgencies: Set<Urgency> = emptySet(),
    val onlyWithAlarm: Boolean = false,
    val onlyWithPhotoConfirmation: Boolean = false,
) {
    val isActive: Boolean
        get() = selectedDay != null || selectedTopicIds.isNotEmpty() || selectedUrgencies.isNotEmpty() ||
            onlyWithAlarm || onlyWithPhotoConfirmation
}

data class CompletedDayGroup(
    val day: LocalDate,
    val reminders: List<Reminder>,
)

fun filterReminders(
    reminders: List<Reminder>,
    filter: ReminderFilterState,
    zone: ZoneId,
): List<Reminder> = reminders.filter { reminder ->
    // Выполненные относятся к дню фактического выполнения, а не к изначально запланированному.
    val dayTime = if (reminder.isCompleted) {
        reminder.completedAtUtc ?: reminder.dueAtUtc
    } else {
        reminder.dueAtUtc
    }
    val matchesDay = filter.selectedDay == null ||
        localDate(dayTime, zone) == filter.selectedDay
    val matchesTopic = filter.selectedTopicIds.isEmpty() ||
        reminder.resolvedTopicIds.any { it in filter.selectedTopicIds }
    val matchesUrgency = filter.selectedUrgencies.isEmpty() ||
        reminder.urgency in filter.selectedUrgencies
    val matchesAlarm = !filter.onlyWithAlarm || reminder.alarmEnabled
    val matchesPhoto = !filter.onlyWithPhotoConfirmation || reminder.requirePhotoConfirmation
    matchesDay && matchesTopic && matchesUrgency && matchesAlarm && matchesPhoto
}

fun completedOnDayCount(completed: List<Reminder>, day: LocalDate, zone: ZoneId): Int =
    completed.count { it.isCompleted && localDate(it.completedAtUtc ?: it.dueAtUtc, zone) == day }

fun groupCompletedByDay(completed: List<Reminder>, zone: ZoneId): List<CompletedDayGroup> =
    completed
        .groupBy { localDate(it.completedAtUtc ?: it.dueAtUtc, zone) }
        .map { (day, items) ->
            CompletedDayGroup(
                day = day,
                reminders = items.sortedWith(
                    compareBy({ it.completedAtUtc ?: it.dueAtUtc }, { it.id }),
                ),
            )
        }
        .sortedByDescending { it.day }

private fun localDate(utcMillis: Long, zone: ZoneId): LocalDate =
    Instant.ofEpochMilli(utcMillis).atZone(zone).toLocalDate()
