package com.pomni.app.notifications

import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.pomni.app.data.db.Recurrence
import com.pomni.app.data.db.Reminder
import com.pomni.app.testutil.FakeReminderRepository
import com.pomni.app.testutil.FakeReminderScheduler
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowNotificationManager
import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
class ReminderAlarmHandlerTest {

    private val zone: ZoneId = ZoneId.of("Europe/Moscow")
    private val nowMillis: Long =
        LocalDateTime.of(2026, 12, 19, 10, 0).atZone(zone).toInstant().toEpochMilli()
    private val clock: Clock = Clock.fixed(Instant.ofEpochMilli(nowMillis), zone)

    private lateinit var context: Context
    private lateinit var shadowNotificationManager: ShadowNotificationManager
    private lateinit var repository: FakeReminderRepository
    private lateinit var scheduler: FakeReminderScheduler
    private lateinit var notifier: ReminderNotifier
    private lateinit var handler: ReminderAlarmHandler

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        val notificationManager = context.getSystemService(NotificationManager::class.java)
        shadowNotificationManager = shadowOf(notificationManager)
        shadowNotificationManager.setNotificationsEnabled(true)
        repository = FakeReminderRepository(clock)
        scheduler = FakeReminderScheduler()
        notifier = ReminderNotifier(context)
        handler = ReminderAlarmHandler(repository, scheduler, notifier, clock, zone)
    }

    private fun at(year: Int, month: Int, day: Int, hour: Int = 10): Long =
        LocalDateTime.of(year, month, day, hour, 0).atZone(zone).toInstant().toEpochMilli()

    @Test
    fun `onAlarm shows notification and does not reschedule non-recurring reminder`() = runBlocking {
        repository.seed(
            Reminder(id = 1L, text = "Купить хлеб", dueAtUtc = nowMillis, recurrence = Recurrence.NONE, createdAtUtc = 1L),
        )

        handler.onAlarm(1L)

        assertTrue(shadowNotificationManager.activeNotifications.any { it.id == 1 })
        assertTrue(scheduler.scheduled.isEmpty())
        assertEquals(nowMillis, repository.currentReminders().single().dueAtUtc)
    }

    @Test
    fun `onAlarm for missing reminder cancels alarm and shows nothing`() = runBlocking {
        handler.onAlarm(999L)

        assertEquals(listOf(999L), scheduler.cancelled)
        assertTrue(shadowNotificationManager.activeNotifications.isEmpty())
    }

    @Test
    fun `onAlarm for completed reminder cancels alarm and notification`() = runBlocking {
        repository.seed(
            Reminder(id = 2L, text = "X", dueAtUtc = nowMillis, isCompleted = true, createdAtUtc = 1L),
        )

        handler.onAlarm(2L)

        assertTrue(scheduler.cancelled.contains(2L))
        assertTrue(shadowNotificationManager.activeNotifications.isEmpty())
        assertTrue(scheduler.scheduled.isEmpty())
    }

    @Test
    fun `onAlarm for recurring reminder advances due date and reschedules`() = runBlocking {
        repository.seed(
            Reminder(id = 3L, text = "Каждый день", dueAtUtc = nowMillis, recurrence = Recurrence.DAILY, createdAtUtc = 1L),
        )
        val expectedNext = at(2026, 12, 20)

        handler.onAlarm(3L)

        assertTrue(shadowNotificationManager.activeNotifications.any { it.id == 3 })
        val updated = repository.currentReminders().single()
        assertEquals(expectedNext, updated.dueAtUtc)
        assertEquals(expectedNext, scheduler.scheduled.single().dueAtUtc)
    }

    @Test
    fun `onAlarm for overdue recurring reminder advances until next due is in the future`() = runBlocking {
        // Предыдущее плановое время: now - 3 суток - 1 час; DAILY: -2д-1ч, -1д-1ч, -1ч, +23ч (первое > now).
        val previous = nowMillis - 3 * 86_400_000L - 3_600_000L
        repository.seed(
            Reminder(id = 4L, text = "Просроченное", dueAtUtc = previous, recurrence = Recurrence.DAILY, createdAtUtc = 1L),
        )
        val expectedNext = nowMillis + 23 * 3_600_000L

        handler.onAlarm(4L)

        val updated = repository.currentReminders().single()
        assertEquals(expectedNext, updated.dueAtUtc)
        assertEquals(expectedNext, scheduler.scheduled.single().dueAtUtc)
    }
}
