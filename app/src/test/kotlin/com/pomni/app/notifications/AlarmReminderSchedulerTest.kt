package com.pomni.app.notifications

import android.app.AlarmManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.pomni.app.data.db.Reminder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowAlarmManager

@RunWith(RobolectricTestRunner::class)
class AlarmReminderSchedulerTest {

    private lateinit var alarmManager: AlarmManager
    private lateinit var shadowAlarmManager: ShadowAlarmManager
    private lateinit var scheduler: AlarmReminderScheduler

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        shadowAlarmManager = shadowOf(alarmManager)
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        scheduler = AlarmReminderScheduler(context, nowProvider = { 0L })
    }

    private fun reminder(
        id: Long = 1L,
        dueAtUtc: Long = 1_700_000_000_000L,
        isCompleted: Boolean = false,
        advanceMinutes: List<Int>? = null,
    ): Reminder = Reminder(
        id = id,
        text = "X",
        dueAtUtc = dueAtUtc,
        isCompleted = isCompleted,
        createdAtUtc = 1L,
        advanceReminderMinutes = advanceMinutes,
    )

    @Test
    fun `schedule with exact permission sets exact allow-while-idle alarm`() {
        ShadowAlarmManager.setCanScheduleExactAlarms(true)

        scheduler.schedule(reminder(id = 1L, dueAtUtc = 1_700_000_000_000L))

        val alarm = shadowAlarmManager.scheduledAlarms.single()
        assertEquals(AlarmManager.RTC_WAKEUP, alarm.type)
        assertEquals(1_700_000_000_000L, alarm.triggerAtTime)
        assertTrue(alarm.isAllowWhileIdle())
        assertEquals(0L, alarm.windowLengthMs)
        val intent = shadowOf(alarm.operation).savedIntent
        assertEquals(ACTION_ALARM, intent.action)
        assertEquals(ReminderAlarmReceiver::class.java.name, intent.component?.className)
        assertEquals(1L, intent.getLongExtra(EXTRA_REMINDER_ID, -1L))
    }

    @Test
    fun `schedule without exact permission falls back to inexact allow-while-idle alarm`() {
        ShadowAlarmManager.setCanScheduleExactAlarms(false)

        scheduler.schedule(reminder(id = 2L, dueAtUtc = 1_700_000_000_000L))

        val alarm = shadowAlarmManager.scheduledAlarms.single()
        assertEquals(AlarmManager.RTC_WAKEUP, alarm.type)
        assertEquals(1_700_000_000_000L, alarm.triggerAtTime)
        assertTrue(alarm.isAllowWhileIdle())
        assertNotEquals(0L, alarm.windowLengthMs)
    }

    @Test
    fun `schedule completed reminder cancels existing alarm and does not schedule`() {
        scheduler.schedule(reminder(id = 7L))
        assertEquals(1, shadowAlarmManager.scheduledAlarms.size)

        scheduler.schedule(reminder(id = 7L, isCompleted = true))

        assertTrue(shadowAlarmManager.scheduledAlarms.isEmpty())
    }

    @Test
    fun `cancel removes scheduled alarm and repeated cancel does not fail`() {
        scheduler.schedule(reminder(id = 3L))
        assertEquals(1, shadowAlarmManager.scheduledAlarms.size)

        scheduler.cancel(3L)
        assertTrue(shadowAlarmManager.scheduledAlarms.isEmpty())

        scheduler.cancel(3L)
        assertTrue(shadowAlarmManager.scheduledAlarms.isEmpty())
    }

    @Test
    fun `two reminders get independent alarms`() {
        scheduler.schedule(reminder(id = 4L, dueAtUtc = 1_000L))
        scheduler.schedule(reminder(id = 5L, dueAtUtc = 2_000L))

        val alarms = shadowAlarmManager.scheduledAlarms
        assertEquals(2, alarms.size)
        assertEquals(setOf(1_000L, 2_000L), alarms.map { it.triggerAtTime }.toSet())

        scheduler.cancel(4L)
        val remaining = shadowAlarmManager.scheduledAlarms.single()
        assertEquals(2_000L, remaining.triggerAtTime)
        assertEquals(
            5L,
            shadowOf(remaining.operation).savedIntent.getLongExtra(EXTRA_REMINDER_ID, -1L),
        )
    }

    @Test
    fun `advance warnings are scheduled separately before due time`() {
        val warningScheduler = AlarmReminderScheduler(
            context = ApplicationProvider.getApplicationContext(),
            advanceMinutesProvider = { it.advanceReminderMinutes ?: emptyList() },
            nowProvider = { 1_000L },
        )
        ShadowAlarmManager.setCanScheduleExactAlarms(true)

        warningScheduler.schedule(
            reminder(id = 8L, dueAtUtc = 2_000_000L, advanceMinutes = listOf(15, 30)),
        )

        val alarms = shadowAlarmManager.scheduledAlarms
        assertEquals(3, alarms.size)
        val intents = alarms.map { shadowOf(it.operation).savedIntent }
        val main = intents.single { it.action == ACTION_ALARM }
        assertEquals(2_000_000L, alarms[intents.indexOf(main)].triggerAtTime)
        val warning15 = intents.single {
            it.action == ACTION_ADVANCE_WARNING && it.getIntExtra(EXTRA_ADVANCE_MINUTES, -1) == 15
        }
        val warning30 = intents.single {
            it.action == ACTION_ADVANCE_WARNING && it.getIntExtra(EXTRA_ADVANCE_MINUTES, -1) == 30
        }
        assertEquals(200_000L, alarms[intents.indexOf(warning30)].triggerAtTime)
        assertEquals(1_100_000L, alarms[intents.indexOf(warning15)].triggerAtTime)
    }

    @Test
    fun `advance warning inside selected interval is not created`() {
        val warningScheduler = AlarmReminderScheduler(
            context = ApplicationProvider.getApplicationContext(),
            advanceMinutesProvider = { it.advanceReminderMinutes ?: emptyList() },
            nowProvider = { 1_000L },
        )

        warningScheduler.schedule(
            reminder(id = 9L, dueAtUtc = 61_000L, advanceMinutes = listOf(30)),
        )

        val alarm = shadowAlarmManager.scheduledAlarms.single()
        assertEquals(ACTION_ALARM, shadowOf(alarm.operation).savedIntent.action)
        assertEquals(61_000L, alarm.triggerAtTime)
    }

    @Test
    fun `cancel removes both main and advance warning alarms`() {
        val warningScheduler = AlarmReminderScheduler(
            context = ApplicationProvider.getApplicationContext(),
            advanceMinutesProvider = { it.advanceReminderMinutes ?: emptyList() },
            nowProvider = { 1_000L },
        )
        warningScheduler.schedule(
            reminder(id = 10L, dueAtUtc = 2_000_000L, advanceMinutes = listOf(30)),
        )
        assertEquals(2, shadowAlarmManager.scheduledAlarms.size)

        warningScheduler.cancel(10L)

        assertTrue(shadowAlarmManager.scheduledAlarms.isEmpty())
    }

    @Test
    fun `past due reminder does not schedule an immediate alarm`() {
        val pastScheduler = AlarmReminderScheduler(
            context = ApplicationProvider.getApplicationContext(),
            nowProvider = { 10_000L },
        )

        pastScheduler.schedule(reminder(id = 11L, dueAtUtc = 5_000L))

        assertTrue(shadowAlarmManager.scheduledAlarms.isEmpty())
    }
}
