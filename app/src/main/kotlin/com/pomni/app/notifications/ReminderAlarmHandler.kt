package com.pomni.app.notifications

import com.pomni.app.data.ReminderRepository
import com.pomni.app.data.db.Recurrence
import com.pomni.app.data.db.Reminder
import com.pomni.app.domain.RecurrenceCalculator
import java.time.Clock
import java.time.ZoneId

class ReminderAlarmHandler(
    private val repository: ReminderRepository,
    private val scheduler: ReminderScheduler,
    private val notifier: ReminderNotifier,
    private val clock: Clock,
    private val zone: ZoneId,
) {
    suspend fun onAlarm(reminderId: Long) {
        val reminder = repository.getReminder(reminderId)
        if (reminder == null) {
            scheduler.cancel(reminderId)
            return
        }
        if (reminder.isCompleted) {
            scheduler.cancel(reminderId)
            notifier.cancel(reminderId)
            return
        }
        notifier.show(reminder)
        if (reminder.recurrence != Recurrence.NONE) {
            val next = nextAfterNow(reminder)
            val updated = reminder.copy(dueAtUtc = next)
            repository.updateReminder(updated)
            scheduler.schedule(updated)
        }
    }

    /** Предупреждение заранее: только показывает отдельное уведомление, не меняя повтор. */
    suspend fun onAdvanceWarning(reminderId: Long, minutes: Int) {
        val reminder = repository.getReminder(reminderId)
        if (reminder == null) {
            notifier.cancel(reminderId)
            return
        }
        if (reminder.isCompleted || reminder.deletedAtUtc != null) {
            notifier.cancel(reminderId)
            return
        }
        val now = clock.millis()
        val triggerAt = reminder.dueAtUtc - minutes * 60_000L
        if (triggerAt > now || reminder.dueAtUtc <= now) return
        notifier.showAdvanceWarning(reminder, minutes)
    }

    private fun nextAfterNow(reminder: Reminder): Long {
        val now = clock.millis()
        var next = RecurrenceCalculator.next(reminder.dueAtUtc, reminder.recurrence, reminder.repeatDays, zone)
        while (next <= now) {
            next = RecurrenceCalculator.next(next, reminder.recurrence, reminder.repeatDays, zone)
        }
        return next
    }
}
