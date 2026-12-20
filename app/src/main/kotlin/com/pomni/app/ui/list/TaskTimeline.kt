package com.pomni.app.ui.list

import com.pomni.app.data.db.Reminder
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

enum class TaskSegment { ACTIVE, COMPLETED, ALL }

data class DayTaskInfo(
    val activeCount: Int = 0,
    val completedCount: Int = 0,
) {
    val totalCount: Int get() = activeCount + completedCount
    val allCompleted: Boolean get() = activeCount == 0 && completedCount > 0
}

/** Время события для таймлайна: запланированное у активных, фактическое у выполненных. */
fun taskTimelineTime(reminder: Reminder): Long =
    if (reminder.isCompleted) {
        reminder.completedAtUtc ?: reminder.dueAtUtc
    } else {
        reminder.dueAtUtc
    }

/** Количество активных и выполненных задач по каждому дню для индикаторов полосы дней. */
fun dayTaskInfo(
    active: List<Reminder>,
    completed: List<Reminder>,
    zone: ZoneId,
): Map<LocalDate, DayTaskInfo> {
    val result = mutableMapOf<LocalDate, DayTaskInfo>()
    active.filter { !it.isCompleted }.forEach { reminder ->
        val day = Instant.ofEpochMilli(reminder.dueAtUtc).atZone(zone).toLocalDate()
        val current = result[day] ?: DayTaskInfo()
        result[day] = current.copy(activeCount = current.activeCount + 1)
    }
    completed.filter { it.isCompleted }.forEach { reminder ->
        val day = Instant.ofEpochMilli(taskTimelineTime(reminder)).atZone(zone).toLocalDate()
        val current = result[day] ?: DayTaskInfo()
        result[day] = current.copy(completedCount = current.completedCount + 1)
    }
    return result
}

sealed interface TaskTimelineItem {
    val key: String

    data class Group(
        val hour: Int,
        val minute: Int,
        val tasks: List<Reminder>,
    ) : TaskTimelineItem {
        override val key: String get() = "timeline-group-$hour-$minute"
    }

    data class Gap(
        val hours: Int,
        val afterMinute: Int,
    ) : TaskTimelineItem {
        override val key: String get() = "timeline-gap-$afterMinute"
    }

    data class Now(val nowMillis: Long) : TaskTimelineItem {
        override val key: String get() = "timeline-now"
    }
}

/**
 * Строки таймлайна одного дня: группы задач по точному времени, метка «Сейчас»
 * для сегодняшнего дня и подпись разрыва от 2 часов между группами.
 */
fun buildTaskTimeline(
    reminders: List<Reminder>,
    selectedDay: LocalDate,
    today: LocalDate,
    nowMillis: Long,
    zone: ZoneId,
): List<TaskTimelineItem> {
    if (reminders.isEmpty()) return emptyList()
    val sorted = reminders.sortedWith(compareBy({ taskTimelineTime(it) }, { it.id }))
    val groups = sorted
        .groupBy { reminder ->
            val time = Instant.ofEpochMilli(taskTimelineTime(reminder)).atZone(zone)
            time.hour * 60 + time.minute
        }
        .toSortedMap()
        .map { (minuteOfDay, tasks) ->
            TaskTimelineItem.Group(hour = minuteOfDay / 60, minute = minuteOfDay % 60, tasks = tasks)
        }
    val nowTime = Instant.ofEpochMilli(nowMillis).atZone(zone)
    val nowMinute = nowTime.hour * 60 + nowTime.minute
    val includeNow = selectedDay == today
    var nowInserted = !includeNow
    val items = ArrayList<TaskTimelineItem>()
    var previousMinute: Int? = null
    for (group in groups) {
        val groupMinute = group.hour * 60 + group.minute
        if (previousMinute != null) {
            val diff = groupMinute - previousMinute
            if (diff >= 120) {
                items += TaskTimelineItem.Gap(hours = diff / 60, afterMinute = previousMinute)
            }
        }
        if (!nowInserted && nowMinute <= groupMinute) {
            items += TaskTimelineItem.Now(nowMillis)
            nowInserted = true
        }
        items += group
        previousMinute = groupMinute
    }
    if (!nowInserted) {
        items += TaskTimelineItem.Now(nowMillis)
    }
    return items
}
