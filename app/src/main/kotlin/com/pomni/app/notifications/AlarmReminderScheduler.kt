package com.pomni.app.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.pomni.app.data.AppSettings
import com.pomni.app.data.db.Reminder

class AlarmReminderScheduler(
    context: Context,
    private val advanceMinutesProvider: (Reminder) -> List<Int> = { reminder ->
        reminder.advanceReminderMinutes ?: emptyList()
    },
    private val nowProvider: () -> Long = { System.currentTimeMillis() },
) : ReminderScheduler {

    private val appContext = context.applicationContext
    private val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    override fun schedule(reminder: Reminder) {
        val now = nowProvider()
        // Прошедшие напоминания не ставим в будильник: иначе AlarmManager срабатывает
        // сразу и редактирование старой задачи без переноса даты даёт уведомление сегодня.
        if (reminder.isCompleted || reminder.deletedAtUtc != null || reminder.dueAtUtc <= now) {
            cancel(reminder.id)
            return
        }
        scheduleAlarm(reminder.dueAtUtc, pendingIntentFor(reminder.id))
        cancelAdvanceAlarms(reminder.id)
        advanceMinutesProvider(reminder)
            .filter { it in AppSettings.ADVANCE_REMINDER_OPTIONS }
            .distinct()
            .forEach { minutes ->
                val triggerAt = reminder.dueAtUtc - minutes * 60_000L
                // Если до напоминания меньше выбранного интервала, предупреждение не создаём задним числом.
                if (triggerAt > now) {
                    scheduleAlarm(
                        triggerAt,
                        advancePendingIntentFor(reminder.id, minutes),
                    )
                }
            }
    }

    override fun cancel(reminderId: Long) {
        alarmManager.cancel(pendingIntentFor(reminderId))
        cancelAdvanceAlarms(reminderId)
    }

    override fun canScheduleExact(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }

    private fun scheduleAlarm(triggerAt: Long, pendingIntent: PendingIntent) {
        if (canScheduleExact()) {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
        } else {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
        }
    }

    private fun cancelAdvanceAlarms(reminderId: Long) {
        AppSettings.ADVANCE_REMINDER_OPTIONS.forEach { minutes ->
            alarmManager.cancel(advancePendingIntentFor(reminderId, minutes))
        }
    }

    private fun pendingIntentFor(reminderId: Long): PendingIntent {
        val intent = Intent(appContext, ReminderAlarmReceiver::class.java).apply {
            action = ACTION_ALARM
            putExtra(EXTRA_REMINDER_ID, reminderId)
        }
        return PendingIntent.getBroadcast(
            appContext,
            reminderId.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun advancePendingIntentFor(reminderId: Long, minutes: Int): PendingIntent {
        val intent = Intent(appContext, ReminderAlarmReceiver::class.java).apply {
            action = ACTION_ADVANCE_WARNING
            putExtra(EXTRA_REMINDER_ID, reminderId)
            putExtra(EXTRA_ADVANCE_MINUTES, minutes)
        }
        return PendingIntent.getBroadcast(
            appContext,
            advanceWarningRequestCode(reminderId, minutes),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun advanceWarningRequestCode(reminderId: Long, minutes: Int): Int {
        val index = AppSettings.ADVANCE_REMINDER_OPTIONS.indexOf(minutes).coerceAtLeast(0)
        return 0x20000000 + (reminderId % 1000000L).toInt() * 10 + index
    }
}
