package com.pomni.app.notifications

import com.pomni.app.data.ReminderRepository
import com.pomni.app.data.db.Recurrence
import com.pomni.app.domain.RecurrenceCalculator
import java.time.Clock
import java.time.ZoneId

class ReminderRescheduler(
    private val repository: ReminderRepository,
    private val scheduler: ReminderScheduler,
    private val clock: Clock,
    private val zone: ZoneId,
) {
    suspend fun rescheduleAll() {
        val now = clock.millis()
        for (reminder in repository.getActiveReminders()) {
            // Перечитываем: пока шёл reschedule, напоминание могли выполнить или удалить
            // (например, старт приложения совпал с действием «Выполнено» из уведомления).
            val current = repository.getReminder(reminder.id) ?: continue
            if (current.isCompleted) {
                scheduler.cancel(current.id)
                continue
            }
            when {
                current.dueAtUtc > now -> scheduler.schedule(current)
                current.recurrence != Recurrence.NONE -> {
                    var next = RecurrenceCalculator.next(
                        current.dueAtUtc,
                        current.recurrence,
                        current.repeatDays,
                        zone,
                    )
                    while (next <= now) {
                        next = RecurrenceCalculator.next(next, current.recurrence, current.repeatDays, zone)
                    }
                    val updated = current.copy(dueAtUtc = next)
                    repository.updateReminder(updated)
                    scheduler.schedule(updated)
                }
                else -> scheduler.cancel(current.id)
            }
        }
    }
}
