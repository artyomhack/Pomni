package com.pomni.app.notifications

import com.pomni.app.data.db.Reminder

interface ReminderScheduler {
    fun schedule(reminder: Reminder)

    fun cancel(reminderId: Long)

    fun canScheduleExact(): Boolean
}
