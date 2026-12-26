package com.pomni.app.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.pomni.app.MainActivity
import com.pomni.app.PomniApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class ReminderAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action != ACTION_ALARM && action != ACTION_ADVANCE_WARNING) return
        val reminderId = intent.getLongExtra(EXTRA_REMINDER_ID, -1L)
        if (reminderId <= 0L) return
        val container = (context.applicationContext as? PomniApplication)?.container ?: return
        val advanceMinutes = intent.getIntExtra(EXTRA_ADVANCE_MINUTES, -1)
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                if (action == ACTION_ADVANCE_WARNING) {
                    if (advanceMinutes > 0) {
                        container.reminderAlarmHandler.onAdvanceWarning(reminderId, advanceMinutes)
                    }
                } else {
                    container.reminderAlarmHandler.onAlarm(reminderId)
                }
            } finally {
                pendingResult?.finish()
            }
        }
    }
}

class ReminderActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_COMPLETE) return
        val reminderId = intent.getLongExtra(EXTRA_REMINDER_ID, -1L)
        if (reminderId <= 0L) return
        val appContext = context.applicationContext
        val container = (appContext as? PomniApplication)?.container ?: return
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val reminder = container.repository.getReminder(reminderId)
                when {
                    reminder == null -> container.notifier.cancel(reminderId)
                    reminder.requirePhotoConfirmation -> {
                        val launchIntent = Intent(appContext, MainActivity::class.java).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        appContext.startActivity(launchIntent)
                    }
                    else -> {
                        container.repository.setCompleted(reminderId, true)
                        container.notifier.cancel(reminderId)
                    }
                }
            } finally {
                pendingResult?.finish()
            }
        }
    }
}

class MissedSummaryReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_MISSED_SUMMARY) return
        val container = (context.applicationContext as? PomniApplication)?.container ?: return
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val now = container.clock.millis()
                val missedCount = container.repository.getActiveReminders()
                    .count { it.dueAtUtc < now }
                if (missedCount > 0) {
                    container.notifier.showMissedSummary(missedCount)
                }
                container.missedSummaryScheduler.reschedule(now)
            } finally {
                pendingResult?.finish()
            }
        }
    }
}

class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val container = (context.applicationContext as? PomniApplication)?.container ?: return
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                container.reminderRescheduler.rescheduleAll()
                container.missedSummaryScheduler.reschedule()
            } finally {
                pendingResult?.finish()
            }
        }
    }
}
