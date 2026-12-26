package com.pomni.app.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.pomni.app.data.TopicColorKeys
import com.pomni.app.data.TopicIconKeys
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
    val iconKey: String = TopicIconKeys.OTHER,
    val colorKey: String = TopicColorKeys.BLUE,
    val customIconPath: String? = null,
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
    val topicIds: List<Long> = emptyList(),
    val isCompleted: Boolean = false,
    val recurrence: Recurrence = Recurrence.NONE,
    val repeatDays: Set<DayOfWeek> = emptySet(),
    val requirePhotoConfirmation: Boolean = false,
    val alarmEnabled: Boolean = false,
    val description: String? = null,
    val descriptionVoicePath: String? = null,
    val descriptionVoiceDurationMs: Long? = null,
    val completionPhotoPath: String? = null,
    val completionPhotoPaths: List<String> = emptyList(),
    val createdAtUtc: Long,
    val completedAtUtc: Long? = null,
    val completionComment: String? = null,
    /** Время мягкого удаления: пока не null, напоминание лежит в корзине архива. */
    val deletedAtUtc: Long? = null,
    /** Интервалы предупреждений в минутах; null — использовать значение из настроек. */
    val advanceReminderMinutes: List<Int>? = null,
)

/** Идентификаторы тематик напоминания: новые множественные + fallback на старое одиночное поле. */
val Reminder.resolvedTopicIds: List<Long>
    get() = topicIds.ifEmpty { listOfNotNull(topicId) }

/** Фото выполнения: новый список + fallback на старое одиночное поле. */
val Reminder.resolvedCompletionPhotoPaths: List<String>
    get() = completionPhotoPaths.ifEmpty {
        listOfNotNull(completionPhotoPath?.takeIf { it.isNotBlank() })
    }
