package com.pomni.app.notifications

import android.content.Context
import com.pomni.app.data.db.Reminder

class AlarmReminderScheduler(context: Context) : ReminderScheduler {
    override fun schedule(reminder: Reminder) {
        TODO()
    }

    override fun cancel(reminderId: Long) {
        TODO()
    }

    override fun canScheduleExact(): Boolean = TODO()
}
