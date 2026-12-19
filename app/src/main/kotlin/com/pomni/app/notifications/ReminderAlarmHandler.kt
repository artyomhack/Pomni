package com.pomni.app.notifications

import com.pomni.app.data.ReminderRepository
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
        TODO()
    }
}
