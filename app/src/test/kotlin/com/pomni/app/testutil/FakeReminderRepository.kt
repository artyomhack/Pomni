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
import com.pomni.app.data.db.Reminder
import com.pomni.app.data.db.Topic
import com.pomni.app.data.db.Urgency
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
    )

    private val reminders = MutableStateFlow<List<Reminder>>(emptyList())
    private val topics = MutableStateFlow<List<Topic>>(emptyList())
    private var nextReminderId = 1L
    private var nextTopicId = 1L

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
        reminders.map { list -> list.filter { !it.isCompleted }.sortedBy { it.dueAtUtc } }

    override fun observeCompleted(): Flow<List<Reminder>> =
        reminders.map { list -> list.filter { it.isCompleted }.sortedBy { it.dueAtUtc } }

    override fun observeTopics(): Flow<List<Topic>> = topics

    override suspend fun getReminder(id: Long): Reminder? = reminders.value.firstOrNull { it.id == id }

    override suspend fun getActiveReminders(): List<Reminder> = reminders.value.filter { !it.isCompleted }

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
        createCalls += CreateCall(text, dueAtUtc, urgency, resolvedTopics.firstOrNull(), resolvedTopics, recurrence, repeatDays, requirePhotoConfirmation, alarmEnabled, description, descriptionVoicePath, descriptionVoiceDurationMs)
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
        )
        return id
    }

    override suspend fun updateReminder(reminder: Reminder) {
        updateCalls += reminder
        reminders.value = reminders.value.map { if (it.id == reminder.id) reminder else it }
    }

    override suspend fun completeReminder(id: Long, photoPaths: List<String>): Boolean {
        val normalized = normalizeCompletionPhotoPaths(photoPaths)
        completeCalls += id to normalized
        val current = reminders.value.firstOrNull { it.id == id } ?: return false
        require(normalized.size <= MAX_COMPLETION_PHOTOS) {
            "Too many completion photos: ${normalized.size}"
        }
        if (current.requirePhotoConfirmation && normalized.isEmpty()) {
            throw PhotoRequiredException("photo confirmation required")
        }
        reminders.value = reminders.value.map {
            if (it.id == id) {
                it.copy(
                    isCompleted = true,
                    completionPhotoPath = normalized.firstOrNull(),
                    completionPhotoPaths = normalized,
                )
            } else {
                it
            }
        }
        return true
    }

    override suspend fun setCompleted(id: Long, completed: Boolean) {
        if (completed) {
            completeReminder(id, null)
        } else {
            reminders.value = reminders.value.map {
                if (it.id == id) {
                    it.copy(
                        isCompleted = false,
                        completionPhotoPath = null,
                        completionPhotoPaths = emptyList(),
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
    }

    override suspend fun deleteReminder(id: Long) {
        deleteCalls += id
        reminders.value = reminders.value.filterNot { it.id == id }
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
