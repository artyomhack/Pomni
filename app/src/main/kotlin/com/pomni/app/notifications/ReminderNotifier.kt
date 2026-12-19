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
import com.pomni.app.data.db.Reminder
import com.pomni.app.data.db.Urgency
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

class ReminderNotifier(context: Context) {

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
            .setContentText(formatDueAt(reminder.dueAtUtc))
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

    fun cancel(reminderId: Long) {
        NotificationManagerCompat.from(appContext).cancel(reminderId.toInt())
    }

    private fun formatDueAt(dueAtUtc: Long): String =
        Instant.ofEpochMilli(dueAtUtc)
            .atZone(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm", Locale.getDefault()))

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
