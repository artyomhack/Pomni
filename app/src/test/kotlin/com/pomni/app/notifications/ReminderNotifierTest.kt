package com.pomni.app.notifications

import android.app.Notification
import android.media.AudioAttributes
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.pomni.app.MainActivity
import com.pomni.app.data.db.Reminder
import com.pomni.app.data.db.Urgency
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowNotificationManager
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@RunWith(RobolectricTestRunner::class)
class ReminderNotifierTest {

    private lateinit var context: Context
    private lateinit var notificationManager: NotificationManager
    private lateinit var shadowNotificationManager: ShadowNotificationManager
    private lateinit var notifier: ReminderNotifier

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        notificationManager = context.getSystemService(NotificationManager::class.java)
        shadowNotificationManager = shadowOf(notificationManager)
        shadowNotificationManager.setNotificationsEnabled(true)
        notifier = ReminderNotifier(context)
    }

    private fun reminder(
        id: Long = 5L,
        text: String = "Купить хлеб",
        urgency: Urgency = Urgency.NORMAL,
        dueAtUtc: Long = 1_700_000_000_000L,
        alarmEnabled: Boolean = false,
    ): Reminder = Reminder(
        id = id,
        text = text,
        dueAtUtc = dueAtUtc,
        urgency = urgency,
        alarmEnabled = alarmEnabled,
        createdAtUtc = 1L,
    )

    @Test
    fun `show does nothing when notifications are disabled`() {
        shadowNotificationManager.setNotificationsEnabled(false)

        notifier.show(reminder())

        assertTrue(shadowNotificationManager.activeNotifications.isEmpty())
    }

    @Test
    fun `show posts notification with id channel title text and complete action`() {
        val r = reminder(id = 5L, text = "Купить хлеб", urgency = Urgency.NORMAL, dueAtUtc = 1_700_000_000_000L)

        notifier.show(r)

        val sbn = shadowNotificationManager.activeNotifications.single()
        assertEquals(5, sbn.id)
        val notification = sbn.notification
        assertEquals(NOTIFICATION_CHANNEL_ID, notification.channelId)
        assertEquals(
            "Купить хлеб",
            notification.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString(),
        )
        val expectedDueText = Instant.ofEpochMilli(r.dueAtUtc)
            .atZone(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm"))
        val text = notification.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
        assertTrue("contentText должен содержать дату/время: $text", text?.contains(expectedDueText) == true)
        val action = notification.actions?.single()
        assertNotNull(action)
        val actionIntent = shadowOf(action!!.actionIntent).savedIntent
        assertEquals(ACTION_COMPLETE, actionIntent.action)
        assertEquals(5L, actionIntent.getLongExtra(EXTRA_REMINDER_ID, -1L))
        val contentIntent = shadowOf(notification.contentIntent).savedIntent
        assertEquals(MainActivity::class.java.name, contentIntent.component?.className)
        assertTrue(notification.flags and Notification.FLAG_AUTO_CANCEL != 0)
        assertEquals(Notification.PRIORITY_DEFAULT, notification.priority)
    }

    @Test
    fun `urgent and important reminders get high notification priority`() {
        notifier.show(reminder(id = 1L, urgency = Urgency.URGENT))
        notifier.show(reminder(id = 2L, urgency = Urgency.IMPORTANT))

        val notifications = shadowNotificationManager.activeNotifications.associateBy { it.id }
        assertEquals(Notification.PRIORITY_HIGH, notifications.getValue(1).notification.priority)
        assertEquals(Notification.PRIORITY_HIGH, notifications.getValue(2).notification.priority)
    }

    @Test
    fun `cancel removes posted notification`() {
        notifier.show(reminder(id = 6L))
        assertEquals(1, shadowNotificationManager.activeNotifications.size)

        notifier.cancel(6L)

        assertTrue(shadowNotificationManager.activeNotifications.isEmpty())
    }

    @Test
    fun `ensureChannel creates reminders channel with high importance`() {
        notifier.ensureChannel()

        val channel = notificationManager.getNotificationChannel(NOTIFICATION_CHANNEL_ID)
        assertNotNull(channel)
        assertEquals(NotificationManager.IMPORTANCE_HIGH, channel.importance)
    }

    @Test
    fun `ensureChannel creates alarm channel with alarm sound and usage`() {
        notifier.ensureChannel()

        val channel = notificationManager.getNotificationChannel(ALARM_CHANNEL_ID)
        assertNotNull(channel)
        assertEquals(NotificationManager.IMPORTANCE_HIGH, channel.importance)
        assertEquals(AudioAttributes.USAGE_ALARM, channel.audioAttributes?.usage)
    }

    @Test
    fun `alarm reminder uses alarm channel and alarm category`() {
        notifier.show(reminder(id = 9L, alarmEnabled = true))

        val notification = shadowNotificationManager.activeNotifications.single().notification
        assertEquals(ALARM_CHANNEL_ID, notification.channelId)
        assertEquals(Notification.CATEGORY_ALARM, notification.category)
    }

    @Test
    fun `regular reminder keeps reminders channel and reminder category`() {
        notifier.show(reminder(id = 10L, alarmEnabled = false))

        val notification = shadowNotificationManager.activeNotifications.single().notification
        assertEquals(NOTIFICATION_CHANNEL_ID, notification.channelId)
        assertEquals(Notification.CATEGORY_REMINDER, notification.category)
    }
}
