package com.pomni.app.notifications

const val ACTION_ALARM = "com.pomni.app.action.ALARM"
const val ACTION_COMPLETE = "com.pomni.app.action.COMPLETE"
const val EXTRA_REMINDER_ID = "reminder_id"
const val NOTIFICATION_CHANNEL_ID = "reminders"

const val ALARM_CHANNEL_ID = "reminders_alarm"
const val MISSED_SUMMARY_CHANNEL_ID = "missed_summary"
const val ACTION_MISSED_SUMMARY = "com.pomni.app.action.MISSED_SUMMARY"
const val MISSED_SUMMARY_REQUEST_CODE = 9001
const val MISSED_SUMMARY_NOTIFICATION_ID = 900001

const val ACTION_ADVANCE_WARNING = "com.pomni.app.action.ADVANCE_WARNING"
const val EXTRA_ADVANCE_MINUTES = "advance_minutes"
const val ADVANCE_WARNING_NOTIFICATION_BASE = 500000

fun advanceWarningNotificationId(reminderId: Long, minutes: Int): Int {
    val options = com.pomni.app.data.AppSettings.ADVANCE_REMINDER_OPTIONS
    val index = options.indexOf(minutes).coerceAtLeast(0)
    return ADVANCE_WARNING_NOTIFICATION_BASE + (reminderId % 100000L).toInt() * 10 + index
}
