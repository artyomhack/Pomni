package com.pomni.app.data

import com.pomni.app.data.db.Recurrence
import com.pomni.app.data.db.Reminder
import com.pomni.app.data.db.Topic
import com.pomni.app.data.db.Urgency
import kotlinx.coroutines.flow.Flow
import java.time.DayOfWeek

interface ReminderRepository {
    fun observeActive(): Flow<List<Reminder>>

    fun observeCompleted(): Flow<List<Reminder>>

    fun observeTopics(): Flow<List<Topic>>

    suspend fun getReminder(id: Long): Reminder?

    suspend fun getActiveReminders(): List<Reminder>

    suspend fun createReminder(
        text: String,
        dueAtUtc: Long,
        urgency: Urgency,
        topicId: Long?,
        topicIds: List<Long> = emptyList(),
        recurrence: Recurrence,
        repeatDays: Set<DayOfWeek>,
        requirePhotoConfirmation: Boolean,
        alarmEnabled: Boolean = false,
        description: String? = null,
        descriptionVoicePath: String? = null,
        descriptionVoiceDurationMs: Long? = null,
    ): Long

    suspend fun updateReminder(reminder: Reminder)

    suspend fun completeReminder(id: Long, photoPaths: List<String>): Boolean

    suspend fun completeReminder(id: Long, photoPath: String?): Boolean =
        completeReminder(id, listOfNotNull(photoPath?.takeIf { it.isNotBlank() }))

    suspend fun setCompleted(id: Long, completed: Boolean)

    suspend fun updateCompletionComment(id: Long, comment: String?)

    suspend fun deleteReminder(id: Long)

    suspend fun getOrCreateTopic(name: String): Long

    suspend fun createTopic(
        name: String,
        iconKey: String,
        colorKey: String,
        customIconPath: String?,
    ): TopicSaveResult

    suspend fun updateTopic(
        id: Long,
        name: String,
        iconKey: String,
        colorKey: String,
        customIconPath: String?,
    ): TopicSaveResult

    suspend fun deleteTopic(id: Long)

    suspend fun ensureDefaultTopics()
}
