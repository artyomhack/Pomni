package com.pomni.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class AppTheme(val storageValue: String) {
    STANDARD("standard"),
    LIGHT("cool_light"),
    DARK("dark"),
    SYSTEM("system"),
}

enum class TimeFormat(val storageValue: String) {
    HOURS_24("24"),
    HOURS_12("12"),
}

/** Пользовательские настройки оформления и формата времени (SharedPreferences + StateFlow). */
class AppSettings(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _theme = MutableStateFlow(readTheme())
    val theme: StateFlow<AppTheme> = _theme.asStateFlow()

    private val _timeFormat = MutableStateFlow(readTimeFormat())
    val timeFormat: StateFlow<TimeFormat> = _timeFormat.asStateFlow()

    private val _permissionsHiddenUntil = MutableStateFlow(readPermissionsHiddenUntil())
    val permissionsHiddenUntil: StateFlow<Long> = _permissionsHiddenUntil.asStateFlow()

    private val _trashRetentionDays = MutableStateFlow(readTrashRetentionDays())
    val trashRetentionDays: StateFlow<Int> = _trashRetentionDays.asStateFlow()

    private val _showAddLongPressHint = MutableStateFlow(!prefs.getBoolean(KEY_ADD_HINT_SHOWN, false))
    val showAddLongPressHint: StateFlow<Boolean> = _showAddLongPressHint.asStateFlow()

    private val _showCardLongPressHint = MutableStateFlow(!prefs.getBoolean(KEY_CARD_HINT_SHOWN, false))
    val showCardLongPressHint: StateFlow<Boolean> = _showCardLongPressHint.asStateFlow()

    private val _missedSummaryEnabled = MutableStateFlow(prefs.getBoolean(KEY_MISSED_SUMMARY_ENABLED, true))
    val missedSummaryEnabled: StateFlow<Boolean> = _missedSummaryEnabled.asStateFlow()

    private val _missedSummaryIntervalDays = MutableStateFlow(readMissedSummaryInterval())
    val missedSummaryIntervalDays: StateFlow<Int> = _missedSummaryIntervalDays.asStateFlow()

    private val _missedSummaryHour = MutableStateFlow(readMissedSummaryHour())
    val missedSummaryHour: StateFlow<Int> = _missedSummaryHour.asStateFlow()

    private val _defaultAdvanceReminderMinutes = MutableStateFlow(readDefaultAdvanceMinutes())
    val defaultAdvanceReminderMinutes: StateFlow<List<Int>> = _defaultAdvanceReminderMinutes.asStateFlow()

    fun setTheme(theme: AppTheme) {
        prefs.edit().putString(KEY_THEME, theme.storageValue).apply()
        _theme.value = theme
    }

    fun setTimeFormat(format: TimeFormat) {
        prefs.edit().putString(KEY_TIME_FORMAT, format.storageValue).apply()
        _timeFormat.value = format
    }

    /** Скрывает карточку «Нужно настроить» на сутки. */
    fun hidePermissionsCardForDay(nowMillis: Long = System.currentTimeMillis()) {
        val until = nowMillis + PERMISSIONS_HIDE_MS
        prefs.edit().putLong(KEY_PERMISSIONS_HIDDEN_UNTIL, until).apply()
        _permissionsHiddenUntil.value = until
    }

    private fun readPermissionsHiddenUntil(): Long =
        prefs.getLong(KEY_PERMISSIONS_HIDDEN_UNTIL, 0L)

    /** Срок хранения удалённых напоминаний в корзине: 1–90 дней, по умолчанию 30. */
    fun setTrashRetentionDays(days: Int) {
        val clamped = days.coerceIn(MIN_TRASH_RETENTION_DAYS, MAX_TRASH_RETENTION_DAYS)
        prefs.edit().putInt(KEY_TRASH_RETENTION_DAYS, clamped).apply()
        _trashRetentionDays.value = clamped
    }

    private fun readTrashRetentionDays(): Int =
        prefs.getInt(KEY_TRASH_RETENTION_DAYS, DEFAULT_TRASH_RETENTION_DAYS)
            .coerceIn(MIN_TRASH_RETENTION_DAYS, MAX_TRASH_RETENTION_DAYS)

    fun dismissAddLongPressHint() {
        prefs.edit().putBoolean(KEY_ADD_HINT_SHOWN, true).apply()
        _showAddLongPressHint.value = false
    }

    fun dismissCardLongPressHint() {
        prefs.edit().putBoolean(KEY_CARD_HINT_SHOWN, true).apply()
        _showCardLongPressHint.value = false
    }

    fun setMissedSummaryEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_MISSED_SUMMARY_ENABLED, enabled).apply()
        _missedSummaryEnabled.value = enabled
    }

    fun setMissedSummaryIntervalDays(days: Int) {
        val value = MISSED_SUMMARY_INTERVALS.firstOrNull { it == days } ?: DEFAULT_MISSED_SUMMARY_INTERVAL
        prefs.edit().putInt(KEY_MISSED_SUMMARY_INTERVAL, value).apply()
        _missedSummaryIntervalDays.value = value
    }

    fun setMissedSummaryHour(hour: Int) {
        val value = hour.coerceIn(0, 23)
        prefs.edit().putInt(KEY_MISSED_SUMMARY_HOUR, value).apply()
        _missedSummaryHour.value = value
    }

    private fun readMissedSummaryInterval(): Int =
        prefs.getInt(KEY_MISSED_SUMMARY_INTERVAL, DEFAULT_MISSED_SUMMARY_INTERVAL)
            .takeIf { it in MISSED_SUMMARY_INTERVALS } ?: DEFAULT_MISSED_SUMMARY_INTERVAL

    private fun readMissedSummaryHour(): Int =
        prefs.getInt(KEY_MISSED_SUMMARY_HOUR, DEFAULT_MISSED_SUMMARY_HOUR).coerceIn(0, 23)

    /** Интервалы предупреждений заранее по умолчанию: только допустимые значения. */
    fun setDefaultAdvanceReminderMinutes(minutes: List<Int>) {
        val normalized = normalizeAdvanceMinutes(minutes)
        prefs.edit()
            .putString(KEY_DEFAULT_ADVANCE_MINUTES, normalized.joinToString(","))
            .apply()
        _defaultAdvanceReminderMinutes.value = normalized
    }

    private fun readDefaultAdvanceMinutes(): List<Int> {
        val raw = prefs.getString(KEY_DEFAULT_ADVANCE_MINUTES, null)
            ?: return DEFAULT_ADVANCE_MINUTES
        return normalizeAdvanceMinutes(
            raw.split(",").mapNotNull { it.trim().toIntOrNull() },
        )
    }

    private fun readTheme(): AppTheme {
        val stored = prefs.getString(KEY_THEME, null)
        // Старое значение "light" до появления трёх тем означало стандартную бежевую.
        if (stored == "light") return AppTheme.STANDARD
        return AppTheme.entries.firstOrNull { it.storageValue == stored } ?: AppTheme.STANDARD
    }

    private fun readTimeFormat(): TimeFormat =
        TimeFormat.entries.firstOrNull { it.storageValue == prefs.getString(KEY_TIME_FORMAT, null) }
            ?: TimeFormat.HOURS_24

    private fun normalizeAdvanceMinutes(minutes: List<Int>): List<Int> =
        minutes.filter { it in ADVANCE_REMINDER_OPTIONS }.distinct().sorted()

    companion object {
        const val PREFS_NAME = "pomni_prefs"
        const val KEY_THEME = "theme_mode"
        const val KEY_TIME_FORMAT = "time_format"
        const val KEY_PERMISSIONS_HIDDEN_UNTIL = "permissions_hidden_until"
        const val PERMISSIONS_HIDE_MS = 24L * 60L * 60L * 1000L
        const val KEY_TRASH_RETENTION_DAYS = "trash_retention_days"
        const val DEFAULT_TRASH_RETENTION_DAYS = 30
        const val MIN_TRASH_RETENTION_DAYS = 1
        const val MAX_TRASH_RETENTION_DAYS = 90
        const val KEY_ADD_HINT_SHOWN = "add_long_press_hint_shown"
        const val KEY_CARD_HINT_SHOWN = "card_long_press_hint_shown"
        const val KEY_DEFAULT_ADVANCE_MINUTES = "default_advance_reminder_minutes"
        val ADVANCE_REMINDER_OPTIONS = listOf(15, 30, 45, 60, 180)
        val DEFAULT_ADVANCE_MINUTES = listOf(15)
        const val KEY_MISSED_SUMMARY_ENABLED = "missed_summary_enabled"
        const val KEY_MISSED_SUMMARY_INTERVAL = "missed_summary_interval_days"
        const val KEY_MISSED_SUMMARY_HOUR = "missed_summary_hour"
        const val DEFAULT_MISSED_SUMMARY_INTERVAL = 1
        const val DEFAULT_MISSED_SUMMARY_HOUR = 9
        val MISSED_SUMMARY_INTERVALS = listOf(1, 3, 7)
    }
}
