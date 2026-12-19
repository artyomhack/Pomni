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
        topicIds: List<Long>,
        recurrence: Recurrence,
        repeatDays: Set<DayOfWeek>,
        requirePhotoConfirmation: Boolean,
        alarmEnabled: Boolean,
        description: String?,
        descriptionVoicePath: String?,
        descriptionVoiceDurationMs: Long?,
    ): Long {
        val resolvedTopics = if (topicIds.isNotEmpty()) topicIds.distinct() else listOfNotNull(topicId)
        return reminderDao.insert(
        Reminder(
            text = text,
            dueAtUtc = dueAtUtc,
            urgency = urgency,
            topicId = resolvedTopics.firstOrNull(),
            topicIds = resolvedTopics,
            recurrence = recurrence,
            repeatDays = if (recurrence == Recurrence.CUSTOM_DAYS) repeatDays else emptySet(),
            requirePhotoConfirmation = requirePhotoConfirmation,
            alarmEnabled = alarmEnabled,
            description = description,
            descriptionVoicePath = descriptionVoicePath,
            descriptionVoiceDurationMs = descriptionVoiceDurationMs,
            createdAtUtc = clock.millis(),
        ),
        )
    }

    override suspend fun updateReminder(reminder: Reminder) {
        reminderDao.update(reminder)
    }

    override suspend fun completeReminder(id: Long, photoPaths: List<String>): Boolean {
        val current = reminderDao.getById(id) ?: return false
        val normalized = normalizeCompletionPhotoPaths(photoPaths)
        require(normalized.size <= MAX_COMPLETION_PHOTOS) {
            "Too many completion photos: ${normalized.size}"
        }
        if (current.requirePhotoConfirmation && normalized.isEmpty()) {
            throw PhotoRequiredException("Photo confirmation is required to complete reminder $id")
        }
        reminderDao.update(
            current.copy(
                isCompleted = true,
                completionPhotoPath = normalized.firstOrNull(),
                completionPhotoPaths = normalized,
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
                completionPhotoPaths = emptyList(),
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

    override suspend fun createTopic(
        name: String,
        iconKey: String,
        colorKey: String,
        customIconPath: String?,
    ): TopicSaveResult {
        val trimmed = name.trim()
        validateTopic(trimmed, iconKey, colorKey, customIconPath, excludeId = null)?.let { return it }
        val normalizedCustomPath = if (iconKey == TopicIconKeys.CUSTOM) customIconPath else null
        val insertedId = topicDao.insert(
            Topic(
                name = trimmed,
                createdAtUtc = clock.millis(),
                iconKey = iconKey,
                colorKey = colorKey,
                customIconPath = normalizedCustomPath,
            ),
        )
        if (insertedId <= 0) return TopicSaveResult.DuplicateName
        return TopicSaveResult.Saved(insertedId)
    }

    override suspend fun updateTopic(
        id: Long,
        name: String,
        iconKey: String,
        colorKey: String,
        customIconPath: String?,
    ): TopicSaveResult {
        val current = topicDao.getById(id) ?: return TopicSaveResult.NotFound
        val trimmed = name.trim()
        validateTopic(trimmed, iconKey, colorKey, customIconPath, excludeId = id)?.let { return it }
        val normalizedCustomPath = if (iconKey == TopicIconKeys.CUSTOM) customIconPath else null
        topicDao.update(
            current.copy(
                name = trimmed,
                iconKey = iconKey,
                colorKey = colorKey,
                customIconPath = normalizedCustomPath,
            ),
        )
        return TopicSaveResult.Saved(id)
    }

    override suspend fun deleteTopic(id: Long) {
        topicDao.deleteById(id)
    }

    private suspend fun validateTopic(
        trimmedName: String,
        iconKey: String,
        colorKey: String,
        customIconPath: String?,
        excludeId: Long?,
    ): TopicSaveResult? {
        if (trimmedName.isEmpty()) return TopicSaveResult.EmptyName
        if (trimmedName.length > TOPIC_NAME_MAX_LENGTH) return TopicSaveResult.NameTooLong
        val existing = topicDao.findByNameIgnoreCase(trimmedName)
        if (existing != null && existing.id != excludeId) return TopicSaveResult.DuplicateName
        if (iconKey !in TopicIconKeys.ALL) return TopicSaveResult.InvalidIcon
        if (iconKey == TopicIconKeys.CUSTOM && customIconPath.isNullOrBlank()) {
            return TopicSaveResult.InvalidIcon
        }
        if (colorKey !in TopicColorKeys.ALL) return TopicSaveResult.InvalidColor
        return null
    }

    override suspend fun ensureDefaultTopics() {
        for (topic in DefaultTopics.ALL) {
            if (topicDao.findByName(topic.name) == null) {
                topicDao.insert(
                    Topic(
                        name = topic.name,
                        createdAtUtc = clock.millis(),
                        iconKey = topic.iconKey,
                        colorKey = topic.colorKey,
                    ),
                )
            }
        }
    }
}
