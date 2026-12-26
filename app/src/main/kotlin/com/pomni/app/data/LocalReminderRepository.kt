package com.pomni.app.data

import com.pomni.app.data.db.CompletionVersion
import com.pomni.app.data.db.CompletionVersionDao
import com.pomni.app.data.db.MAX_COMPLETION_VERSIONS
import com.pomni.app.data.db.Recurrence
import com.pomni.app.data.db.Reminder
import com.pomni.app.data.db.ReminderDao
import com.pomni.app.data.db.Topic
import com.pomni.app.data.db.TopicDao
import com.pomni.app.data.db.Urgency
import com.pomni.app.data.db.resolvedCompletionPhotoPaths
import kotlinx.coroutines.flow.Flow
import java.time.Clock
import java.time.DayOfWeek

class LocalReminderRepository(
    private val reminderDao: ReminderDao,
    private val topicDao: TopicDao,
    private val versionDao: CompletionVersionDao,
    private val clock: Clock,
    private val onDeletePhotoFiles: (List<String>) -> Unit = {},
) : ReminderRepository {
    override fun observeActive(): Flow<List<Reminder>> = reminderDao.observeActive()

    override fun observeCompleted(): Flow<List<Reminder>> = reminderDao.observeCompleted()

    override fun observeTopics(): Flow<List<Topic>> = topicDao.observeAll()

    override fun observeAllVersions(): Flow<List<CompletionVersion>> = versionDao.observeAll()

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
        advanceReminderMinutes: List<Int>?,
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
            advanceReminderMinutes = advanceReminderMinutes,
        ),
        )
    }

    override suspend fun updateReminder(reminder: Reminder) {
        val previous = reminderDao.getById(reminder.id)
        if (previous?.isCompleted == true && !reminder.isCompleted) {
            // Переход «выполнено → активно» вне setCompleted: сохраняем прежний результат как версию.
            syncCurrentVersion(previous)
        }
        reminderDao.update(reminder)
        if (reminder.isCompleted) {
            syncCurrentVersion(reminder)
        }
    }

    override suspend fun completeReminder(id: Long, photoPaths: List<String>): Boolean {
        val current = reminderDao.getById(id) ?: return false
        val normalized = normalizeCompletionPhotoPaths(photoPaths)
        require(normalized.size <= MAX_COMPLETION_PHOTOS) {
            "Too many completion photos: ${normalized.size}"
        }
        if (current.requirePhotoConfirmation && normalized.isEmpty() && current.urgency != Urgency.URGENT) {
            throw PhotoRequiredException("Photo confirmation is required to complete reminder $id")
        }
        val completedAt = clock.millis()
        reminderDao.update(
            current.copy(
                isCompleted = true,
                completionPhotoPath = normalized.firstOrNull(),
                completionPhotoPaths = normalized,
                completedAtUtc = completedAt,
                completionComment = null,
            ),
        )
        versionDao.clearCurrent(id)
        versionDao.insert(
            CompletionVersion(
                reminderId = id,
                completedAtUtc = completedAt,
                dueAtUtc = current.dueAtUtc,
                completionComment = null,
                completionPhotoPaths = normalized,
                isCurrent = true,
            ),
        )
        trimVersions(id)
        return true
    }

    override suspend fun setCompleted(id: Long, completed: Boolean) {
        if (completed) {
            completeReminder(id, null)
            return
        }
        val current = reminderDao.getById(id) ?: return
        if (current.isCompleted) {
            // Отмена выполнения не стирает результат: он остаётся текущей версией в истории.
            syncCurrentVersion(current)
        }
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
        val updated = current.copy(
            completionComment = comment?.trim()?.takeIf { it.isNotEmpty() },
        )
        reminderDao.update(updated)
        if (updated.isCompleted) {
            syncCurrentVersion(updated)
        }
    }

    override suspend fun deleteReminder(id: Long) {
        val current = reminderDao.getById(id)
        val versions = versionDao.getForReminder(id)
        val candidateFiles = versions.flatMap { it.completionPhotoPaths } +
            current?.resolvedCompletionPhotoPaths.orEmpty()
        // Удаляем версии явно, чтобы это работало и с in-memory DAO без каскада.
        versionDao.deleteByReminderId(id)
        reminderDao.deleteById(id)
        cleanupUnreferencedFiles(candidateFiles)
    }

    override suspend fun softDeleteReminder(id: Long) {
        val current = reminderDao.getById(id) ?: return
        if (current.deletedAtUtc != null) return
        reminderDao.update(current.copy(deletedAtUtc = clock.millis()))
    }

    override fun observeDeleted(): kotlinx.coroutines.flow.Flow<List<Reminder>> = reminderDao.observeDeleted()

    override suspend fun restoreDeletedReminder(id: Long) {
        val current = reminderDao.getById(id) ?: return
        if (current.deletedAtUtc == null) return
        reminderDao.update(current.copy(deletedAtUtc = null))
    }

    override suspend fun deleteReminderPermanently(id: Long) = deleteReminder(id)

    override suspend fun clearDeletedReminders(): Int {
        val deleted = reminderDao.getDeleted()
        deleted.forEach { deleteReminder(it.id) }
        return deleted.size
    }

    override suspend fun purgeExpiredDeleted(retentionDays: Int, nowMillis: Long): Int {
        val cutoff = nowMillis - retentionDays.coerceAtLeast(1) * DAY_MS
        val expired = reminderDao.getDeleted().filter { (it.deletedAtUtc ?: Long.MAX_VALUE) < cutoff }
        expired.forEach { deleteReminder(it.id) }
        return expired.size
    }

    private companion object {
        const val DAY_MS = 24L * 60L * 60L * 1000L
    }

    override suspend fun getVersions(reminderId: Long): List<CompletionVersion> =
        versionDao.getForReminder(reminderId)

    override suspend fun getVersion(versionId: Long): CompletionVersion? = versionDao.getById(versionId)

    override suspend fun restoreVersion(versionId: Long): Boolean {
        val version = versionDao.getById(versionId) ?: return false
        val current = reminderDao.getById(version.reminderId) ?: return false
        if (current.isCompleted) {
            // Текущий результат тоже сохраняется как версия перед заменой.
            syncCurrentVersion(current)
        }
        versionDao.clearCurrent(current.id)
        versionDao.markCurrent(version.id)
        reminderDao.update(
            current.copy(
                isCompleted = true,
                completionPhotoPath = version.completionPhotoPaths.firstOrNull(),
                completionPhotoPaths = version.completionPhotoPaths,
                completedAtUtc = version.completedAtUtc,
                completionComment = version.completionComment,
            ),
        )
        return true
    }

    override suspend fun restoreLatestVersion(reminderId: Long): Boolean {
        val version = versionDao.getCurrentForReminder(reminderId)
            ?: versionDao.getForReminder(reminderId).firstOrNull()
            ?: return false
        return restoreVersion(version.id)
    }

    override suspend fun deleteVersion(versionId: Long): Boolean {
        val version = versionDao.getById(versionId) ?: return false
        val reminder = reminderDao.getById(version.reminderId)
        versionDao.deleteById(versionId)
        if (version.isCurrent && reminder != null) {
            if (reminder.isCompleted) {
                reminderDao.update(
                    reminder.copy(
                        isCompleted = false,
                        completionPhotoPath = null,
                        completionPhotoPaths = emptyList(),
                        completedAtUtc = null,
                        completionComment = null,
                    ),
                )
            }
            versionDao.getForReminder(version.reminderId).firstOrNull()?.let {
                versionDao.markCurrent(it.id)
            }
        }
        cleanupUnreferencedFiles(version.completionPhotoPaths)
        return true
    }

    override suspend fun clearVersionHistory(reminderId: Long): Int {
        val versions = versionDao.getForReminder(reminderId)
        if (versions.isEmpty()) return 0
        val current = versions.firstOrNull { it.isCurrent } ?: versions.first()
        if (!current.isCurrent) versionDao.markCurrent(current.id)
        val toDelete = versions.filter { it.id != current.id }
        if (toDelete.isEmpty()) return 0
        versionDao.deleteByIds(toDelete.map { it.id })
        cleanupUnreferencedFiles(toDelete.flatMap { it.completionPhotoPaths })
        return toDelete.size
    }

    /** Обновляет текущую версию выполненного напоминания или создаёт её при отсутствии. */
    private suspend fun syncCurrentVersion(reminder: Reminder) {
        if (!reminder.isCompleted) return
        val photos = normalizeCompletionPhotoPaths(reminder.resolvedCompletionPhotoPaths)
        val completedAt = reminder.completedAtUtc ?: reminder.dueAtUtc
        val existing = versionDao.getCurrentForReminder(reminder.id)
        if (existing == null) {
            versionDao.clearCurrent(reminder.id)
            versionDao.insert(
                CompletionVersion(
                    reminderId = reminder.id,
                    completedAtUtc = completedAt,
                    dueAtUtc = reminder.dueAtUtc,
                    completionComment = reminder.completionComment,
                    completionPhotoPaths = photos,
                    isCurrent = true,
                ),
            )
            trimVersions(reminder.id)
        } else {
            versionDao.update(
                existing.copy(
                    completedAtUtc = completedAt,
                    dueAtUtc = reminder.dueAtUtc,
                    completionComment = reminder.completionComment,
                    completionPhotoPaths = photos,
                    isCurrent = true,
                ),
            )
        }
    }

    private suspend fun trimVersions(reminderId: Long) {
        val versions = versionDao.getForReminder(reminderId)
        if (versions.size <= MAX_COMPLETION_VERSIONS) return
        val keep = versions.take(MAX_COMPLETION_VERSIONS).toMutableList()
        val current = versions.firstOrNull { it.isCurrent }
        if (current != null && keep.none { it.id == current.id }) keep.add(current)
        val keepIds = keep.map { it.id }.toSet()
        val toDelete = versions.filter { it.id !in keepIds }
        if (toDelete.isEmpty()) return
        versionDao.deleteByIds(toDelete.map { it.id })
        cleanupUnreferencedFiles(toDelete.flatMap { it.completionPhotoPaths })
    }

    private suspend fun cleanupUnreferencedFiles(candidates: Collection<String>) {
        if (candidates.isEmpty()) return
        val referenced = mutableSetOf<String>()
        reminderDao.getAll().forEach { reminder ->
            referenced.addAll(reminder.resolvedCompletionPhotoPaths)
        }
        versionDao.getAll().forEach { version ->
            referenced.addAll(version.completionPhotoPaths)
        }
        val toDelete = candidates.filter { it.isNotBlank() && it !in referenced }.distinct()
        if (toDelete.isNotEmpty()) onDeletePhotoFiles(toDelete)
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
