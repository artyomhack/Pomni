package com.pomni.app.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.pomni.app.data.AppSettings
import java.time.Clock
import java.time.Instant
import java.time.ZoneId

/**
 * Планирует периодическую сводку о пропущенных напоминаниях:
 * «Пропущено задач: N» не чаще раза в день (частота и время — в настройках).
 */
class MissedSummaryScheduler(
    context: Context,
    private val settings: AppSettings,
    private val clock: Clock = Clock.systemDefaultZone(),
    private val zone: ZoneId = ZoneId.systemDefault(),
) {
    private val appContext = context.applicationContext
    private val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    fun reschedule(nowMillis: Long = clock.millis()) {
        cancel()
        if (!settings.missedSummaryEnabled.value) return
        val triggerAt = nextTriggerMillis(nowMillis)
        val pendingIntent = pendingIntent()
        if (canScheduleExact()) {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
        } else {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
        }
    }

    fun cancel() {
        alarmManager.cancel(pendingIntent())
    }

    /** Следующий запуск в выбранный час; после срабатывания — через выбранный интервал дней. */
    fun nextTriggerMillis(nowMillis: Long): Long {
        val now = Instant.ofEpochMilli(nowMillis).atZone(zone)
        val hour = settings.missedSummaryHour.value.coerceIn(0, 23)
        val interval = settings.missedSummaryIntervalDays.value.coerceAtLeast(1)
        var date = now.toLocalDate()
        var candidate = date.atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()
        if (candidate <= nowMillis) {
            date = date.plusDays(interval.toLong())
            candidate = date.atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()
        }
        return candidate
    }

    private fun canScheduleExact(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }

    private fun pendingIntent(): PendingIntent {
        val intent = Intent(appContext, MissedSummaryReceiver::class.java).apply {
            action = ACTION_MISSED_SUMMARY
        }
        return PendingIntent.getBroadcast(
            appContext,
            MISSED_SUMMARY_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
