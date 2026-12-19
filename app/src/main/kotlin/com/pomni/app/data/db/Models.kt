package com.pomni.app.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.DayOfWeek

enum class Urgency { NORMAL, IMPORTANT, URGENT }

enum class Recurrence { NONE, DAILY, WEEKLY, MONTHLY, CUSTOM_DAYS }

@Entity(
    tableName = "topics",
    indices = [Index(value = ["name"], unique = true)],
)
data class Topic(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAtUtc: Long,
)

@Entity(
    tableName = "reminders",
    foreignKeys = [
        ForeignKey(
            entity = Topic::class,
            parentColumns = ["id"],
            childColumns = ["topicId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [Index(value = ["dueAtUtc"]), Index(value = ["topicId"])],
)
data class Reminder(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val text: String,
    val dueAtUtc: Long,
    val urgency: Urgency = Urgency.NORMAL,
    val topicId: Long? = null,
    val isCompleted: Boolean = false,
    val recurrence: Recurrence = Recurrence.NONE,
    val repeatDays: Set<DayOfWeek> = emptySet(),
    val requirePhotoConfirmation: Boolean = false,
    val completionPhotoPath: String? = null,
    val createdAtUtc: Long,
    val completedAtUtc: Long? = null,
    val completionComment: String? = null,
)
