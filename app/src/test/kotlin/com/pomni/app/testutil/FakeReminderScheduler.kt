package com.pomni.app.testutil

import com.pomni.app.data.db.Reminder
import com.pomni.app.notifications.ReminderScheduler

class FakeReminderScheduler(var exact: Boolean = true) : ReminderScheduler {
    val scheduled = mutableListOf<Reminder>()
    val cancelled = mutableListOf<Long>()

    override fun schedule(reminder: Reminder) {
        scheduled += reminder
    }

    override fun cancel(reminderId: Long) {
        cancelled += reminderId
    }

    override fun canScheduleExact(): Boolean = exact
}
