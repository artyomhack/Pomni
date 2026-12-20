package com.pomni.app.notifications

import com.pomni.app.data.ReminderRepository
import com.pomni.app.data.TopicSaveResult
import com.pomni.app.data.db.CompletionVersion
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

    override fun observeAllVersions(): Flow<List<CompletionVersion>> = delegate.observeAllVersions()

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

    override suspend fun getVersions(reminderId: Long): List<CompletionVersion> =
        delegate.getVersions(reminderId)

    override suspend fun getVersion(versionId: Long): CompletionVersion? = delegate.getVersion(versionId)

    override suspend fun restoreVersion(versionId: Long): Boolean {
        val version = delegate.getVersion(versionId)
        val restored = delegate.restoreVersion(versionId)
        if (restored && version != null) {
            delegate.getReminder(version.reminderId)?.let(scheduler::schedule)
        }
        return restored
    }

    override suspend fun restoreLatestVersion(reminderId: Long): Boolean {
        val restored = delegate.restoreLatestVersion(reminderId)
        if (restored) {
            delegate.getReminder(reminderId)?.let(scheduler::schedule)
        }
        return restored
    }

    override suspend fun deleteVersion(versionId: Long): Boolean {
        val version = delegate.getVersion(versionId)
        val deleted = delegate.deleteVersion(versionId)
        if (deleted && version != null) {
            delegate.getReminder(version.reminderId)?.let(scheduler::schedule)
        }
        return deleted
    }

    override suspend fun clearVersionHistory(reminderId: Long): Int =
        delegate.clearVersionHistory(reminderId)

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
