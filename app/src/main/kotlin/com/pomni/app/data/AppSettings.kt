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

    fun setTheme(theme: AppTheme) {
        prefs.edit().putString(KEY_THEME, theme.storageValue).apply()
        _theme.value = theme
    }

    fun setTimeFormat(format: TimeFormat) {
        prefs.edit().putString(KEY_TIME_FORMAT, format.storageValue).apply()
        _timeFormat.value = format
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

    companion object {
        const val PREFS_NAME = "pomni_prefs"
        const val KEY_THEME = "theme_mode"
        const val KEY_TIME_FORMAT = "time_format"
    }
}
