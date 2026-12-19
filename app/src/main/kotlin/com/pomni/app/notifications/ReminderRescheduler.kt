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
            when {
                reminder.dueAtUtc > now -> scheduler.schedule(reminder)
                reminder.recurrence != Recurrence.NONE -> {
                    var next = RecurrenceCalculator.next(
                        reminder.dueAtUtc,
                        reminder.recurrence,
                        reminder.repeatDays,
                        zone,
                    )
                    while (next <= now) {
                        next = RecurrenceCalculator.next(next, reminder.recurrence, reminder.repeatDays, zone)
                    }
                    val updated = reminder.copy(dueAtUtc = next)
                    repository.updateReminder(updated)
                    scheduler.schedule(updated)
                }
                else -> scheduler.cancel(reminder.id)
            }
        }
    }
}
