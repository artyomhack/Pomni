package com.pomni.app.notifications

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.pomni.app.data.AppSettings
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MissedSummarySchedulerTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val zone: ZoneId = ZoneId.of("Europe/Moscow")
    private val nowMillis: Long =
        LocalDateTime.of(2026, 12, 21, 10, 0).atZone(zone).toInstant().toEpochMilli()
    private val clock: Clock = Clock.fixed(Instant.ofEpochMilli(nowMillis), zone)

    private fun settings(): AppSettings = AppSettings(context)

    private fun millis(dateTime: LocalDateTime): Long =
        dateTime.atZone(zone).toInstant().toEpochMilli()

    @Test
    fun `next trigger is today at chosen hour if it is still ahead`() {
        val settings = settings().apply {
            setMissedSummaryEnabled(true)
            setMissedSummaryHour(18)
            setMissedSummaryIntervalDays(1)
        }
        val scheduler = MissedSummaryScheduler(context, settings, clock, zone)

        assertEquals(
            millis(LocalDateTime.of(2026, 12, 21, 18, 0)),
            scheduler.nextTriggerMillis(nowMillis),
        )
    }

    @Test
    fun `next trigger moves to the next interval day when chosen hour already passed`() {
        val settings = settings().apply {
            setMissedSummaryEnabled(true)
            setMissedSummaryHour(9)
            setMissedSummaryIntervalDays(3)
        }
        val scheduler = MissedSummaryScheduler(context, settings, clock, zone)

        assertEquals(
            millis(LocalDateTime.of(2026, 12, 24, 9, 0)),
            scheduler.nextTriggerMillis(nowMillis),
        )
    }

    @Test
    fun `next trigger rolls to tomorrow for daily summary after firing`() {
        val settings = settings().apply {
            setMissedSummaryEnabled(true)
            setMissedSummaryHour(10)
            setMissedSummaryIntervalDays(1)
        }
        val scheduler = MissedSummaryScheduler(context, settings, clock, zone)

        assertEquals(
            millis(LocalDateTime.of(2026, 12, 22, 10, 0)),
            scheduler.nextTriggerMillis(nowMillis),
        )
    }
}
