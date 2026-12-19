package com.pomni.app.notifications

import com.pomni.app.data.ReminderRepository
import com.pomni.app.data.TopicSaveResult
import com.pomni.app.data.db.Recurrence
import com.pomni.app.data.db.Reminder
import com.pomni.app.data.db.Topic
import com.pomni.app.data.db.Urgency
import kotlinx.coroutines.flow.Flow
import java.time.DayOfWeek

class SchedulingReminderRepository(
    private val delegate: ReminderRepository,
    private val scheduler: ReminderScheduler,
) : ReminderRepository {
    override fun observeActive(): Flow<List<Reminder>> = delegate.observeActive()

    override fun observeCompleted(): Flow<List<Reminder>> = delegate.observeCompleted()

    override fun observeTopics(): Flow<List<Topic>> = delegate.observeTopics()

    override suspend fun getReminder(id: Long): Reminder? = delegate.getReminder(id)

    override suspend fun getActiveReminders(): List<Reminder> = delegate.getActiveReminders()

    override suspend fun createReminder(
        text: String,
        dueAtUtc: Long,
        urgency: Urgency,
        topicId: Long?,
        topicIds: List<Long>,
        recurrence: Recurrence,
        repeatDays: Set<DayOfWeek>,
        requirePhotoConfirmation: Boolean,
        alarmEnabled: Boolean,
        description: String?,
        descriptionVoicePath: String?,
        descriptionVoiceDurationMs: Long?,
    ): Long {
        val id = delegate.createReminder(
            text = text,
            dueAtUtc = dueAtUtc,
            urgency = urgency,
            topicId = topicId,
            topicIds = topicIds,
            recurrence = recurrence,
            repeatDays = repeatDays,
            requirePhotoConfirmation = requirePhotoConfirmation,
            alarmEnabled = alarmEnabled,
            description = description,
            descriptionVoicePath = descriptionVoicePath,
            descriptionVoiceDurationMs = descriptionVoiceDurationMs,
        )
        delegate.getReminder(id)?.let(scheduler::schedule)
        return id
    }

    override suspend fun updateReminder(reminder: Reminder) {
        delegate.updateReminder(reminder)
        scheduler.schedule(reminder)
    }

    override suspend fun completeReminder(id: Long, photoPaths: List<String>): Boolean {
        val completed = delegate.completeReminder(id, photoPaths)
        if (completed) {
            scheduler.cancel(id)
        }
        return completed
    }

    override suspend fun setCompleted(id: Long, completed: Boolean) {
        delegate.setCompleted(id, completed)
        if (completed) {
            scheduler.cancel(id)
        } else {
            delegate.getReminder(id)?.let(scheduler::schedule)
        }
    }

    override suspend fun updateCompletionComment(id: Long, comment: String?) {
        delegate.updateCompletionComment(id, comment)
    }

    override suspend fun deleteReminder(id: Long) {
        delegate.deleteReminder(id)
        scheduler.cancel(id)
    }

    override suspend fun getOrCreateTopic(name: String): Long = delegate.getOrCreateTopic(name)

    override suspend fun createTopic(
        name: String,
        iconKey: String,
        colorKey: String,
        customIconPath: String?,
    ): TopicSaveResult = delegate.createTopic(name, iconKey, colorKey, customIconPath)

    override suspend fun updateTopic(
        id: Long,
        name: String,
        iconKey: String,
        colorKey: String,
        customIconPath: String?,
    ): TopicSaveResult = delegate.updateTopic(id, name, iconKey, colorKey, customIconPath)

    override suspend fun deleteTopic(id: Long) = delegate.deleteTopic(id)

    override suspend fun ensureDefaultTopics() = delegate.ensureDefaultTopics()
}
