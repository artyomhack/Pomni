package com.pomni.app.notifications

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.pomni.app.MainActivity
import com.pomni.app.R
import com.pomni.app.data.TimeFormat
import com.pomni.app.data.db.Reminder
import com.pomni.app.data.db.Urgency
import com.pomni.app.ui.formatDueAt

class ReminderNotifier(
    context: Context,
    private val timeFormatProvider: () -> TimeFormat = { TimeFormat.HOURS_24 },
) {

    private val appContext = context.applicationContext
    private val notificationManager = appContext.getSystemService(NotificationManager::class.java)

    fun ensureChannel() {
        val channel = NotificationChannel(
            NOTIFICATION_CHANNEL_ID,
            appContext.getString(R.string.notification_channel_reminders),
            NotificationManager.IMPORTANCE_HIGH,
        )
        notificationManager.createNotificationChannel(channel)
        val alarmSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: android.provider.Settings.System.DEFAULT_NOTIFICATION_URI
        val alarmAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val alarmChannel = NotificationChannel(
            ALARM_CHANNEL_ID,
            appContext.getString(R.string.notification_channel_alarms),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = appContext.getString(R.string.notification_channel_alarms)
            setSound(alarmSound, alarmAttributes)
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 500, 500, 500)
        }
        notificationManager.createNotificationChannel(alarmChannel)
        val summaryChannel = NotificationChannel(
            MISSED_SUMMARY_CHANNEL_ID,
            appContext.getString(R.string.missed_summary_channel_name),
            NotificationManager.IMPORTANCE_DEFAULT,
        )
        notificationManager.createNotificationChannel(summaryChannel)
    }

    @SuppressLint("MissingPermission")
    fun showMissedSummary(count: Int) {
        if (count <= 0) return
        if (!NotificationManagerCompat.from(appContext).areNotificationsEnabled()) return
        ensureChannel()
        val notification = NotificationCompat.Builder(appContext, MISSED_SUMMARY_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(appContext.getString(R.string.missed_summary_notification_title, count))
            .setContentText(appContext.getString(R.string.missed_summary_notification_text))
            .setContentIntent(contentIntent())
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        runCatching {
            NotificationManagerCompat.from(appContext).notify(MISSED_SUMMARY_NOTIFICATION_ID, notification)
        }
    }

    @SuppressLint("MissingPermission")
    fun show(reminder: Reminder) {
        if (!NotificationManagerCompat.from(appContext).areNotificationsEnabled()) return
        ensureChannel()
        val channelId = if (reminder.alarmEnabled) ALARM_CHANNEL_ID else NOTIFICATION_CHANNEL_ID
        val notification = NotificationCompat.Builder(appContext, channelId)
            .setSmallIcon(R.drawable.ic_notification)
            .setCategory(
                if (reminder.alarmEnabled) {
                    NotificationCompat.CATEGORY_ALARM
                } else {
                    NotificationCompat.CATEGORY_REMINDER
                },
            )
            .setContentTitle(reminder.text)
            .setContentText(formatDueAt(reminder.dueAtUtc, timeFormatProvider()))
            .setContentIntent(contentIntent())
            .setAutoCancel(true)
            .setPriority(priorityFor(reminder.urgency))
            .addAction(
                R.drawable.ic_notification,
                appContext.getString(R.string.notification_action_complete),
                completeActionIntent(reminder.id),
            )
            .build()
        NotificationManagerCompat.from(appContext).notify(reminder.id.toInt(), notification)
    }

    @SuppressLint("MissingPermission")
    fun showAdvanceWarning(reminder: Reminder, minutes: Int) {
        if (!NotificationManagerCompat.from(appContext).areNotificationsEnabled()) return
        ensureChannel()
        val intervalLabel = advanceIntervalLabel(minutes)
        val title = appContext.getString(R.string.advance_warning_title, intervalLabel, reminder.text)
        val channelId = if (reminder.alarmEnabled) ALARM_CHANNEL_ID else NOTIFICATION_CHANNEL_ID
        val notification = NotificationCompat.Builder(appContext, channelId)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(formatDueAt(reminder.dueAtUtc, timeFormatProvider()))
            .setContentIntent(contentIntent())
            .setAutoCancel(true)
            .setPriority(priorityFor(reminder.urgency))
            .build()
        NotificationManagerCompat.from(appContext).notify(
            advanceWarningNotificationId(reminder.id, minutes),
            notification,
        )
    }

    fun cancelAdvanceWarnings(reminderId: Long) {
        com.pomni.app.data.AppSettings.ADVANCE_REMINDER_OPTIONS.forEach { minutes ->
            NotificationManagerCompat.from(appContext).cancel(
                advanceWarningNotificationId(reminderId, minutes),
            )
        }
    }

    fun cancel(reminderId: Long) {
        NotificationManagerCompat.from(appContext).cancel(reminderId.toInt())
        cancelAdvanceWarnings(reminderId)
    }

    private fun advanceIntervalLabel(minutes: Int): String =
        if (minutes >= 60 && minutes % 60 == 0) {
            appContext.getString(R.string.advance_interval_hours, minutes / 60)
        } else {
            appContext.getString(R.string.advance_interval_minutes, minutes)
        }

    private fun priorityFor(urgency: Urgency): Int = when (urgency) {
        Urgency.URGENT, Urgency.IMPORTANT -> NotificationCompat.PRIORITY_HIGH
        Urgency.NORMAL -> NotificationCompat.PRIORITY_DEFAULT
    }

    private fun contentIntent(): PendingIntent {
        val intent = Intent(appContext, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        return PendingIntent.getActivity(
            appContext,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun completeActionIntent(reminderId: Long): PendingIntent {
        val intent = Intent(appContext, ReminderActionReceiver::class.java).apply {
            action = ACTION_COMPLETE
            putExtra(EXTRA_REMINDER_ID, reminderId)
        }
        return PendingIntent.getBroadcast(
            appContext,
            reminderId.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
