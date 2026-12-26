package com.pomni.app.testutil

import com.pomni.app.data.MAX_COMPLETION_PHOTOS
import com.pomni.app.data.PhotoRequiredException
import com.pomni.app.data.normalizeCompletionPhotoPaths
import com.pomni.app.data.ReminderRepository
import com.pomni.app.data.TOPIC_NAME_MAX_LENGTH
import com.pomni.app.data.TopicColorKeys
import com.pomni.app.data.TopicIconKeys
import com.pomni.app.data.TopicSaveResult
import com.pomni.app.data.db.Recurrence
import com.pomni.app.data.db.CompletionVersion
import com.pomni.app.data.db.MAX_COMPLETION_VERSIONS
import com.pomni.app.data.db.Reminder
import com.pomni.app.data.db.Topic
import com.pomni.app.data.db.Urgency
import com.pomni.app.data.db.resolvedCompletionPhotoPaths
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import java.time.Clock
import java.time.DayOfWeek

class FakeReminderRepository(
    private val clock: Clock = Clock.systemUTC(),
) : ReminderRepository {

    data class CreateCall(
        val text: String,
        val dueAtUtc: Long,
        val urgency: Urgency,
        val topicId: Long?,
        val topicIds: List<Long> = emptyList(),
        val recurrence: Recurrence,
        val repeatDays: Set<DayOfWeek>,
        val requirePhotoConfirmation: Boolean,
        val alarmEnabled: Boolean = false,
        val description: String? = null,
        val descriptionVoicePath: String? = null,
        val descriptionVoiceDurationMs: Long? = null,
        val advanceReminderMinutes: List<Int>? = null,
    )

    private val reminders = MutableStateFlow<List<Reminder>>(emptyList())
    private val topics = MutableStateFlow<List<Topic>>(emptyList())
    private val versions = MutableStateFlow<List<CompletionVersion>>(emptyList())
    private var nextReminderId = 1L
    private var nextTopicId = 1L
    private var nextVersionId = 1L

    val createCalls = mutableListOf<CreateCall>()
    val updateCalls = mutableListOf<Reminder>()
    val deleteCalls = mutableListOf<Long>()
    val completeCalls = mutableListOf<Pair<Long, List<String>>>()
    val getOrCreateTopicCalls = mutableListOf<String>()
    val updateCompletionCommentCalls = mutableListOf<Pair<Long, String?>>()
    var ensureDefaultTopicsCalled = false

    /** Какой id вернёт [getOrCreateTopic] для новой темы (настраивается тестом). */
    var nextCreatedTopicId: Long = 900L

    fun seed(vararg items: Reminder) {
        reminders.value = items.toList()
    }

    fun seedTopics(vararg items: Topic) {
        topics.value = items.toList()
        nextTopicId = (items.maxOfOrNull { it.id } ?: 0L) + 1
    }

    fun currentTopics(): List<Topic> = topics.value

    fun currentReminders(): List<Reminder> = reminders.value

    override fun observeActive(): Flow<List<Reminder>> =
        reminders.map { list -> list.filter { !it.isCompleted && it.deletedAtUtc == null }.sortedBy { it.dueAtUtc } }

    override fun observeCompleted(): Flow<List<Reminder>> =
        reminders.map { list -> list.filter { it.isCompleted && it.deletedAtUtc == null }.sortedBy { it.dueAtUtc } }

    override fun observeDeleted(): Flow<List<Reminder>> =
        reminders.map { list -> list.filter { it.deletedAtUtc != null }.sortedByDescending { it.deletedAtUtc } }

    override fun observeTopics(): Flow<List<Topic>> = topics

    override fun observeAllVersions(): Flow<List<CompletionVersion>> = versions

    override suspend fun getReminder(id: Long): Reminder? = reminders.value.firstOrNull { it.id == id }

    override suspend fun getActiveReminders(): List<Reminder> =
        reminders.value.filter { !it.isCompleted && it.deletedAtUtc == null }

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
        createCalls += CreateCall(text, dueAtUtc, urgency, resolvedTopics.firstOrNull(), resolvedTopics, recurrence, repeatDays, requirePhotoConfirmation, alarmEnabled, description, descriptionVoicePath, descriptionVoiceDurationMs, advanceReminderMinutes)
        val id = nextReminderId++
        reminders.value = reminders.value + Reminder(
            id = id,
            text = text,
            dueAtUtc = dueAtUtc,
            urgency = urgency,
            topicId = resolvedTopics.firstOrNull(),
            topicIds = resolvedTopics,
            recurrence = recurrence,
            repeatDays = repeatDays,
            requirePhotoConfirmation = requirePhotoConfirmation,
            alarmEnabled = alarmEnabled,
            description = description,
            descriptionVoicePath = descriptionVoicePath,
            descriptionVoiceDurationMs = descriptionVoiceDurationMs,
            createdAtUtc = clock.millis(),
            advanceReminderMinutes = advanceReminderMinutes,
        )
        return id
    }

    override suspend fun updateReminder(reminder: Reminder) {
        updateCalls += reminder
        val previous = reminders.value.firstOrNull { it.id == reminder.id }
        if (previous?.isCompleted == true && !reminder.isCompleted) {
            syncCurrentVersion(previous)
        }
        reminders.value = reminders.value.map { if (it.id == reminder.id) reminder else it }
        if (reminder.isCompleted) {
            syncCurrentVersion(reminder)
        }
    }

    private fun syncCurrentVersion(reminder: Reminder) {
        if (!reminder.isCompleted) return
        val photos = normalizeCompletionPhotoPaths(reminder.resolvedCompletionPhotoPaths)
        val completedAt = reminder.completedAtUtc ?: reminder.dueAtUtc
        val existing = versions.value.firstOrNull { it.reminderId == reminder.id && it.isCurrent }
        if (existing == null) {
            versions.value = versions.value.map {
                if (it.reminderId == reminder.id) it.copy(isCurrent = false) else it
            }
            insertVersion(
                CompletionVersion(
                    reminderId = reminder.id,
                    completedAtUtc = completedAt,
                    dueAtUtc = reminder.dueAtUtc,
                    completionComment = reminder.completionComment,
                    completionPhotoPaths = photos,
                    isCurrent = true,
                ),
            )
        } else {
            versions.value = versions.value.map {
                if (it.id == existing.id) {
                    existing.copy(
                        completedAtUtc = completedAt,
                        dueAtUtc = reminder.dueAtUtc,
                        completionComment = reminder.completionComment,
                        completionPhotoPaths = photos,
                        isCurrent = true,
                    )
                } else {
                    it
                }
            }
        }
    }

    override suspend fun completeReminder(id: Long, photoPaths: List<String>): Boolean {
        val normalized = normalizeCompletionPhotoPaths(photoPaths)
        completeCalls += id to normalized
        val current = reminders.value.firstOrNull { it.id == id } ?: return false
        require(normalized.size <= MAX_COMPLETION_PHOTOS) {
            "Too many completion photos: ${normalized.size}"
        }
        if (current.requirePhotoConfirmation && normalized.isEmpty() && current.urgency != Urgency.URGENT) {
            throw PhotoRequiredException("photo confirmation required")
        }
        val completedAt = clock.millis()
        reminders.value = reminders.value.map {
            if (it.id == id) {
                it.copy(
                    isCompleted = true,
                    completionPhotoPath = normalized.firstOrNull(),
                    completionPhotoPaths = normalized,
                    completedAtUtc = completedAt,
                    completionComment = null,
                )
            } else {
                it
            }
        }
        versions.value = versions.value.map { if (it.reminderId == id) it.copy(isCurrent = false) else it }
        insertVersion(
            CompletionVersion(
                reminderId = id,
                completedAtUtc = completedAt,
                dueAtUtc = current.dueAtUtc,
                completionPhotoPaths = normalized,
                isCurrent = true,
            ),
        )
        return true
    }

    override suspend fun setCompleted(id: Long, completed: Boolean) {
        if (completed) {
            completeReminder(id, null)
        } else {
            val existing = reminders.value.firstOrNull { it.id == id }
            if (existing != null && existing.isCompleted) {
                syncCurrentVersion(existing)
            }
            reminders.value = reminders.value.map {
                if (it.id == id) {
                    it.copy(
                        isCompleted = false,
                        completionPhotoPath = null,
                        completionPhotoPaths = emptyList(),
                        completedAtUtc = null,
                        completionComment = null,
                    )
                } else {
                    it
                }
            }
        }
    }

    override suspend fun updateCompletionComment(id: Long, comment: String?) {
        updateCompletionCommentCalls += id to comment
        val normalized = comment?.trim()?.takeIf { it.isNotEmpty() }
        reminders.value = reminders.value.map {
            if (it.id == id) it.copy(completionComment = normalized) else it
        }
        val reminder = reminders.value.firstOrNull { it.id == id }
        if (reminder?.isCompleted == true) {
            versions.value = versions.value.map {
                if (it.reminderId == id && it.isCurrent) it.copy(completionComment = normalized) else it
            }
        }
    }

    override suspend fun deleteReminder(id: Long) {
        deleteCalls += id
        reminders.value = reminders.value.filterNot { it.id == id }
        versions.value = versions.value.filterNot { it.reminderId == id }
    }

    val softDeleteCalls: MutableList<Long> = mutableListOf()

    override suspend fun softDeleteReminder(id: Long) {
        softDeleteCalls += id
        val timestamp = clock.millis()
        reminders.value = reminders.value.map {
            if (it.id == id && it.deletedAtUtc == null) it.copy(deletedAtUtc = timestamp) else it
        }
    }

    override suspend fun restoreDeletedReminder(id: Long) {
        reminders.value = reminders.value.map {
            if (it.id == id && it.deletedAtUtc != null) it.copy(deletedAtUtc = null) else it
        }
    }

    override suspend fun deleteReminderPermanently(id: Long) = deleteReminder(id)

    override suspend fun clearDeletedReminders(): Int {
        val deleted = reminders.value.filter { it.deletedAtUtc != null }
        deleted.forEach { deleteReminder(it.id) }
        return deleted.size
    }

    override suspend fun purgeExpiredDeleted(retentionDays: Int, nowMillis: Long): Int {
        val cutoff = nowMillis - retentionDays.coerceAtLeast(1) * 24L * 60L * 60L * 1000L
        val expired = reminders.value.filter { (it.deletedAtUtc ?: Long.MAX_VALUE) < cutoff }
        expired.forEach { deleteReminder(it.id) }
        return expired.size
    }

    private fun insertVersion(version: CompletionVersion): Long {
        val id = if (version.id != 0L) version.id else nextVersionId
        if (id >= nextVersionId) nextVersionId = id + 1
        versions.value = versions.value + version.copy(id = id)
        val forReminder = versions.value.filter { it.reminderId == version.reminderId }
            .sortedWith(compareByDescending<CompletionVersion> { it.completedAtUtc }.thenByDescending { it.id })
        val keep = forReminder.take(MAX_COMPLETION_VERSIONS).map { it.id }.toSet()
        versions.value = versions.value.filter { it.reminderId != version.reminderId || it.id in keep }
        return id
    }

    override suspend fun getVersions(reminderId: Long): List<CompletionVersion> =
        versions.value.filter { it.reminderId == reminderId }
            .sortedWith(compareByDescending<CompletionVersion> { it.completedAtUtc }.thenByDescending { it.id })

    override suspend fun getVersion(versionId: Long): CompletionVersion? = versions.value.firstOrNull { it.id == versionId }

    override suspend fun restoreVersion(versionId: Long): Boolean {
        val version = versions.value.firstOrNull { it.id == versionId } ?: return false
        val current = reminders.value.firstOrNull { it.id == version.reminderId } ?: return false
        versions.value = versions.value.map {
            if (it.reminderId == current.id) it.copy(isCurrent = it.id == version.id) else it
        }
        reminders.value = reminders.value.map {
            if (it.id == current.id) {
                it.copy(
                    isCompleted = true,
                    completionPhotoPath = version.completionPhotoPaths.firstOrNull(),
                    completionPhotoPaths = version.completionPhotoPaths,
                    completedAtUtc = version.completedAtUtc,
                    completionComment = version.completionComment,
                )
            } else {
                it
            }
        }
        return true
    }

    override suspend fun restoreLatestVersion(reminderId: Long): Boolean {
        val version = getVersions(reminderId).firstOrNull { it.isCurrent }
            ?: getVersions(reminderId).firstOrNull()
            ?: return false
        return restoreVersion(version.id)
    }

    override suspend fun deleteVersion(versionId: Long): Boolean {
        val version = versions.value.firstOrNull { it.id == versionId } ?: return false
        versions.value = versions.value.filterNot { it.id == versionId }
        if (version.isCurrent) {
            val reminder = reminders.value.firstOrNull { it.id == version.reminderId }
            if (reminder?.isCompleted == true) {
                reminders.value = reminders.value.map {
                    if (it.id == reminder.id) {
                        it.copy(
                            isCompleted = false,
                            completionPhotoPath = null,
                            completionPhotoPaths = emptyList(),
                            completedAtUtc = null,
                            completionComment = null,
                        )
                    } else {
                        it
                    }
                }
            }
            getVersions(version.reminderId).firstOrNull()?.let { next ->
                versions.value = versions.value.map { if (it.id == next.id) it.copy(isCurrent = true) else it }
            }
        }
        return true
    }

    override suspend fun clearVersionHistory(reminderId: Long): Int {
        val versionsFor = getVersions(reminderId)
        if (versionsFor.isEmpty()) return 0
        val current = versionsFor.firstOrNull { it.isCurrent } ?: versionsFor.first()
        val toDelete = versionsFor.filter { it.id != current.id }
        versions.value = versions.value.filterNot { it.id in toDelete.map { v -> v.id } }
        return toDelete.size
    }

    override suspend fun getOrCreateTopic(name: String): Long {
        getOrCreateTopicCalls += name
        val trimmed = name.trim()
        require(trimmed.isNotEmpty()) { "topic name must not be blank" }
        return topics.value.firstOrNull { it.name == trimmed }?.id ?: nextCreatedTopicId
    }

    override suspend fun createTopic(
        name: String,
        iconKey: String,
        colorKey: String,
        customIconPath: String?,
    ): TopicSaveResult {
        val trimmed = name.trim()
        validateTopic(trimmed, iconKey, colorKey, customIconPath, excludeId = null)?.let { return it }
        val id = nextTopicId++
        topics.value = topics.value + Topic(
            id = id,
            name = trimmed,
            createdAtUtc = clock.millis(),
            iconKey = iconKey,
            colorKey = colorKey,
            customIconPath = if (iconKey == TopicIconKeys.CUSTOM) customIconPath else null,
        )
        return TopicSaveResult.Saved(id)
    }

    override suspend fun updateTopic(
        id: Long,
        name: String,
        iconKey: String,
        colorKey: String,
        customIconPath: String?,
    ): TopicSaveResult {
        val current = topics.value.firstOrNull { it.id == id } ?: return TopicSaveResult.NotFound
        val trimmed = name.trim()
        validateTopic(trimmed, iconKey, colorKey, customIconPath, excludeId = id)?.let { return it }
        topics.value = topics.value.map {
            if (it.id == id) {
                current.copy(
                    name = trimmed,
                    iconKey = iconKey,
                    colorKey = colorKey,
                    customIconPath = if (iconKey == TopicIconKeys.CUSTOM) customIconPath else null,
                )
            } else {
                it
            }
        }
        return TopicSaveResult.Saved(id)
    }

    override suspend fun deleteTopic(id: Long) {
        topics.value = topics.value.filterNot { it.id == id }
        reminders.value = reminders.value.map { if (it.topicId == id) it.copy(topicId = null) else it }
    }

    override suspend fun ensureDefaultTopics() {
        ensureDefaultTopicsCalled = true
    }

    private fun validateTopic(
        trimmedName: String,
        iconKey: String,
        colorKey: String,
        customIconPath: String?,
        excludeId: Long?,
    ): TopicSaveResult? {
        if (trimmedName.isEmpty()) return TopicSaveResult.EmptyName
        if (trimmedName.length > TOPIC_NAME_MAX_LENGTH) return TopicSaveResult.NameTooLong
        val existing = topics.value.firstOrNull { it.name.equals(trimmedName, ignoreCase = true) }
        if (existing != null && existing.id != excludeId) return TopicSaveResult.DuplicateName
        if (iconKey !in TopicIconKeys.ALL) return TopicSaveResult.InvalidIcon
        if (iconKey == TopicIconKeys.CUSTOM && customIconPath.isNullOrBlank()) return TopicSaveResult.InvalidIcon
        if (colorKey !in TopicColorKeys.ALL) return TopicSaveResult.InvalidColor
        return null
    }
}
