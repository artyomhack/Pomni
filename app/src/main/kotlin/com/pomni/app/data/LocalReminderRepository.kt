package com.pomni.app.data

import com.pomni.app.data.db.Recurrence
import com.pomni.app.data.db.Reminder
import com.pomni.app.data.db.ReminderDao
import com.pomni.app.data.db.Topic
import com.pomni.app.data.db.TopicDao
import com.pomni.app.data.db.Urgency
import kotlinx.coroutines.flow.Flow
import java.time.Clock
import java.time.DayOfWeek

class LocalReminderRepository(
    private val reminderDao: ReminderDao,
    private val topicDao: TopicDao,
    private val clock: Clock,
) : ReminderRepository {
    override fun observeActive(): Flow<List<Reminder>> = reminderDao.observeActive()

    override fun observeCompleted(): Flow<List<Reminder>> = reminderDao.observeCompleted()

    override fun observeTopics(): Flow<List<Topic>> = topicDao.observeAll()

    override suspend fun getReminder(id: Long): Reminder? = reminderDao.getById(id)

    override suspend fun getActiveReminders(): List<Reminder> = reminderDao.getActive()

    override suspend fun createReminder(
        text: String,
        dueAtUtc: Long,
        urgency: Urgency,
        topicId: Long?,
        recurrence: Recurrence,
        repeatDays: Set<DayOfWeek>,
        requirePhotoConfirmation: Boolean,
    ): Long = reminderDao.insert(
        Reminder(
            text = text,
            dueAtUtc = dueAtUtc,
            urgency = urgency,
            topicId = topicId,
            recurrence = recurrence,
            repeatDays = if (recurrence == Recurrence.CUSTOM_DAYS) repeatDays else emptySet(),
            requirePhotoConfirmation = requirePhotoConfirmation,
            createdAtUtc = clock.millis(),
        ),
    )

    override suspend fun updateReminder(reminder: Reminder) {
        reminderDao.update(reminder)
    }

    override suspend fun completeReminder(id: Long, photoPath: String?): Boolean {
        val current = reminderDao.getById(id) ?: return false
        if (current.requirePhotoConfirmation && photoPath.isNullOrBlank()) {
            throw PhotoRequiredException("Photo confirmation is required to complete reminder $id")
        }
        reminderDao.update(
            current.copy(
                isCompleted = true,
                completionPhotoPath = photoPath,
                completedAtUtc = clock.millis(),
                completionComment = null,
            ),
        )
        return true
    }

    override suspend fun setCompleted(id: Long, completed: Boolean) {
        if (completed) {
            completeReminder(id, null)
            return
        }
        val current = reminderDao.getById(id) ?: return
        reminderDao.update(
            current.copy(
                isCompleted = false,
                completionPhotoPath = null,
                completedAtUtc = null,
                completionComment = null,
            ),
        )
    }

    override suspend fun updateCompletionComment(id: Long, comment: String?) {
        val current = reminderDao.getById(id) ?: return
        reminderDao.update(
            current.copy(
                completionComment = comment?.trim()?.takeIf { it.isNotEmpty() },
            ),
        )
    }

    override suspend fun deleteReminder(id: Long) {
        reminderDao.deleteById(id)
    }

    override suspend fun getOrCreateTopic(name: String): Long {
        val trimmed = name.trim()
        require(trimmed.isNotEmpty()) { "Topic name must not be blank" }
        topicDao.findByName(trimmed)?.let { return it.id }
        val insertedId = topicDao.insert(Topic(name = trimmed, createdAtUtc = clock.millis()))
        if (insertedId > 0) return insertedId
        return topicDao.findByName(trimmed)?.id
            ?: error("Не удалось создать тему \"$trimmed\"")
    }

    override suspend fun ensureDefaultTopics() {
        for (name in DefaultTopics.NAMES) {
            if (topicDao.findByName(name) == null) {
                topicDao.insert(Topic(name = name, createdAtUtc = clock.millis()))
            }
        }
    }
}
