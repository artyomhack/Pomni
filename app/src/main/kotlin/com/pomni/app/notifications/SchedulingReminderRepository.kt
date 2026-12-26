package com.pomni.app.notifications

import com.pomni.app.data.ReminderRepository
import com.pomni.app.data.TopicSaveResult
import com.pomni.app.data.db.CompletionVersion
import com.pomni.app.data.db.Recurrence
import com.pomni.app.data.db.Reminder
import com.pomni.app.data.db.Topic
import com.pomni.app.data.db.Urgency
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import java.time.DayOfWeek

class SchedulingReminderRepository(
    private val delegate: ReminderRepository,
    private val scheduler: ReminderScheduler,
    private val notifier: ReminderNotifier? = null,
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
        advanceReminderMinutes: List<Int>?,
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
            advanceReminderMinutes = advanceReminderMinutes,
        )
        delegate.getReminder(id)?.let(scheduler::schedule)
        return id
    }

    override suspend fun updateReminder(reminder: Reminder) {
        delegate.updateReminder(reminder)
        if (reminder.deletedAtUtc == null) scheduler.schedule(reminder) else scheduler.cancel(reminder.id)
    }

    override suspend fun completeReminder(id: Long, photoPaths: List<String>): Boolean {
        val completed = delegate.completeReminder(id, photoPaths)
        if (completed) {
            scheduler.cancel(id)
            notifier?.cancel(id)
        }
        return completed
    }

    override suspend fun setCompleted(id: Long, completed: Boolean) {
        delegate.setCompleted(id, completed)
        if (completed) {
            scheduler.cancel(id)
            notifier?.cancel(id)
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
        notifier?.cancel(id)
    }

    override suspend fun softDeleteReminder(id: Long) {
        delegate.softDeleteReminder(id)
        scheduler.cancel(id)
        notifier?.cancel(id)
    }

    override fun observeDeleted(): Flow<List<Reminder>> = delegate.observeDeleted()

    override suspend fun restoreDeletedReminder(id: Long) {
        delegate.restoreDeletedReminder(id)
        delegate.getReminder(id)?.takeIf { !it.isCompleted && it.deletedAtUtc == null }?.let(scheduler::schedule)
    }

    override suspend fun deleteReminderPermanently(id: Long) {
        delegate.deleteReminderPermanently(id)
        scheduler.cancel(id)
        notifier?.cancel(id)
    }

    override suspend fun clearDeletedReminders(): Int {
        val ids = delegate.observeDeleted().first().map { it.id }
        val removed = delegate.clearDeletedReminders()
        ids.forEach(scheduler::cancel)
        return removed
    }

    override suspend fun purgeExpiredDeleted(retentionDays: Int, nowMillis: Long): Int {
        val cutoff = nowMillis - retentionDays.coerceAtLeast(1) * 24L * 60L * 60L * 1000L
        val ids = delegate.observeDeleted().first().filter { (it.deletedAtUtc ?: Long.MAX_VALUE) < cutoff }.map { it.id }
        val removed = delegate.purgeExpiredDeleted(retentionDays, nowMillis)
        ids.forEach(scheduler::cancel)
        return removed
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
