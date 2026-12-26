package com.pomni.app.notifications

import android.app.AlarmManager
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.pomni.app.MainActivity
import com.pomni.app.PomniApplication
import com.pomni.app.data.db.Recurrence
import com.pomni.app.data.db.Urgency
import com.pomni.app.testutil.awaitUntil
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowAlarmManager
import org.robolectric.shadows.ShadowApplication
import org.robolectric.shadows.ShadowNotificationManager

@RunWith(RobolectricTestRunner::class)
class NotificationReceiversTest {

    private lateinit var app: PomniApplication
    private lateinit var shadowApp: ShadowApplication
    private lateinit var shadowAlarmManager: ShadowAlarmManager
    private lateinit var shadowNotificationManager: ShadowNotificationManager

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        val alarmManager = app.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        shadowAlarmManager = shadowOf(alarmManager)
        val notificationManager = app.getSystemService(NotificationManager::class.java)
        shadowNotificationManager = shadowOf(notificationManager)
        shadowNotificationManager.setNotificationsEnabled(true)
        shadowApp = shadowOf(app)
    }

    private fun createReminder(
        requirePhoto: Boolean = false,
        dueAtUtc: Long = System.currentTimeMillis() + 3_600_000L,
    ): Long = runBlocking {
        app.container.repository.createReminder(
            text = "Помыть пол",
            dueAtUtc = dueAtUtc,
            urgency = Urgency.NORMAL,
            topicId = null,
            recurrence = Recurrence.NONE,
            repeatDays = emptySet(),
            requirePhotoConfirmation = requirePhoto,
        )
    }

    private fun isCompleted(id: Long): Boolean? =
        runBlocking { app.container.repository.getReminder(id)?.isCompleted }

    @Test
    fun `container repository schedules alarm on create`() {
        createReminder()

        assertTrue(shadowAlarmManager.scheduledAlarms.isNotEmpty())
    }

    @Test
    fun `complete action marks regular reminder completed and cancels alarm`() {
        val id = createReminder(requirePhoto = false)
        assertTrue(shadowAlarmManager.scheduledAlarms.isNotEmpty())

        ReminderActionReceiver().onReceive(
            app,
            Intent(ACTION_COMPLETE).putExtra(EXTRA_REMINDER_ID, id),
        )

        awaitUntil { isCompleted(id) == true && shadowAlarmManager.scheduledAlarms.isEmpty() }
        assertTrue(shadowAlarmManager.scheduledAlarms.isEmpty())
        assertTrue(shadowNotificationManager.activeNotifications.isEmpty())
    }

    @Test
    fun `complete action for photo required reminder opens app and keeps reminder active`() {
        val id = createReminder(requirePhoto = true)
        assertTrue(shadowAlarmManager.scheduledAlarms.isNotEmpty())

        ReminderActionReceiver().onReceive(
            app,
            Intent(ACTION_COMPLETE).putExtra(EXTRA_REMINDER_ID, id),
        )

        awaitUntil { shadowApp.peekNextStartedActivity() != null }
        val started = shadowApp.nextStartedActivity
        assertEquals(MainActivity::class.java.name, started.component?.className)
        assertFalse(isCompleted(id) ?: true)
        assertTrue(shadowAlarmManager.scheduledAlarms.isNotEmpty())
    }

    @Test
    fun `boot completed receiver cancels alarm for overdue non-recurring reminder`() {
        val overdueId = createReminder(
            requirePhoto = false,
            dueAtUtc = System.currentTimeMillis() - 60_000L,
        )
        assertTrue(overdueId > 0)
        // Просроченное напоминание не ставится в будильник сразу при создании.
        assertTrue(
            shadowAlarmManager.scheduledAlarms.none {
                shadowOf(it.operation).savedIntent.action == ACTION_ALARM
            },
        )

        BootCompletedReceiver().onReceive(app, Intent(Intent.ACTION_BOOT_COMPLETED))

        // Будильник просроченного напоминания снят; сводка о пропущенных планируется отдельно.
        fun reminderAlarms() = shadowAlarmManager.scheduledAlarms.filter {
            shadowOf(it.operation).savedIntent.action != ACTION_MISSED_SUMMARY
        }
        awaitUntil { reminderAlarms().isEmpty() }
        assertTrue(reminderAlarms().isEmpty())
    }

    @Test
    fun `alarm receiver triggers handler for scheduled reminder`() {
        val id = createReminder(dueAtUtc = System.currentTimeMillis() + 3_600_000L)

        ReminderAlarmReceiver().onReceive(
            app,
            Intent(ACTION_ALARM).putExtra(EXTRA_REMINDER_ID, id),
        )

        awaitUntil { shadowNotificationManager.activeNotifications.any { it.id == id.toInt() } }
        assertTrue(shadowNotificationManager.activeNotifications.any { it.id == id.toInt() })
    }
}
