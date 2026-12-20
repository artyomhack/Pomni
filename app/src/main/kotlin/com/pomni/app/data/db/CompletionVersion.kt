package com.pomni.app.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** Сохранённый результат выполнения напоминания (версия истории). */
@Entity(
    tableName = "completion_versions",
    foreignKeys = [
        ForeignKey(
            entity = Reminder::class,
            parentColumns = ["id"],
            childColumns = ["reminderId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["reminderId"])],
)
data class CompletionVersion(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val reminderId: Long,
    val completedAtUtc: Long,
    val dueAtUtc: Long,
    val completionComment: String? = null,
    val completionPhotoPaths: List<String> = emptyList(),
    val isCurrent: Boolean = false,
)

/** Сколько версий хранится на одно напоминание; более старые удаляются автоматически. */
const val MAX_COMPLETION_VERSIONS = 10
