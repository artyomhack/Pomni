package com.pomni.app.data.db

import androidx.room.TypeConverter
import java.time.DayOfWeek

class Converters {
    @TypeConverter
    fun urgencyToString(value: Urgency): String = value.name

    @TypeConverter
    fun stringToUrgency(value: String): Urgency = Urgency.valueOf(value)

    @TypeConverter
    fun recurrenceToString(value: Recurrence): String = value.name

    @TypeConverter
    fun stringToRecurrence(value: String): Recurrence = Recurrence.valueOf(value)

    @TypeConverter
    fun daysToString(value: Set<DayOfWeek>): String = value.joinToString(",") { it.name }

    @TypeConverter
    fun stringToDays(value: String): Set<DayOfWeek> =
        if (value.isBlank()) {
            emptySet()
        } else {
            value.split(",").map { DayOfWeek.valueOf(it.trim()) }.toSet()
        }

    @TypeConverter
    fun longListToString(value: List<Long>): String = value.joinToString(",")

    @TypeConverter
    fun stringToLongList(value: String): List<Long> =
        if (value.isBlank()) {
            emptyList()
        } else {
            value.split(",").mapNotNull { it.trim().toLongOrNull() }.distinct()
        }

    @TypeConverter
    fun stringListToString(value: List<String>): String =
        value.filter { it.isNotBlank() }.joinToString("\n")

    @TypeConverter
    fun stringToStringList(value: String): List<String> =
        if (value.isBlank()) emptyList() else value.split('\n').map { it.trim() }.filter { it.isNotEmpty() }

    @TypeConverter
    fun intListToString(value: List<Int>?): String? =
        value?.joinToString(",")

    @TypeConverter
    fun stringToIntList(value: String?): List<Int>? = when {
        value == null -> null
        value.isBlank() -> emptyList()
        else -> value.split(",").mapNotNull { it.trim().toIntOrNull() }.distinct()
    }
}
