package com.pomni.app.testutil

import com.pomni.app.data.PhotoRequiredException
import com.pomni.app.data.ReminderRepository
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
        val recurrence: Recurrence,
        val repeatDays: Set<DayOfWeek>,
        val requirePhotoConfirmation: Boolean,
    )

    private val reminders = MutableStateFlow<List<Reminder>>(emptyList())
    private val topics = MutableStateFlow<List<Topic>>(emptyList())
    private var nextReminderId = 1L

    val createCalls = mutableListOf<CreateCall>()
    val updateCalls = mutableListOf<Reminder>()
    val deleteCalls = mutableListOf<Long>()
    val completeCalls = mutableListOf<Pair<Long, String?>>()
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
    }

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
        recurrence: Recurrence,
        repeatDays: Set<DayOfWeek>,
        requirePhotoConfirmation: Boolean,
    ): Long {
        createCalls += CreateCall(text, dueAtUtc, urgency, topicId, recurrence, repeatDays, requirePhotoConfirmation)
        val id = nextReminderId++
        reminders.value = reminders.value + Reminder(
            id = id,
            text = text,
            dueAtUtc = dueAtUtc,
            urgency = urgency,
            topicId = topicId,
            recurrence = recurrence,
            repeatDays = repeatDays,
            requirePhotoConfirmation = requirePhotoConfirmation,
            createdAtUtc = clock.millis(),
        )
        return id
    }

    override suspend fun updateReminder(reminder: Reminder) {
        updateCalls += reminder
        reminders.value = reminders.value.map { if (it.id == reminder.id) reminder else it }
    }

    override suspend fun completeReminder(id: Long, photoPath: String?): Boolean {
        completeCalls += id to photoPath
        val current = reminders.value.firstOrNull { it.id == id } ?: return false
        if (current.requirePhotoConfirmation && photoPath.isNullOrBlank()) {
            throw PhotoRequiredException("photo confirmation required")
        }
        reminders.value = reminders.value.map {
            if (it.id == id) it.copy(isCompleted = true, completionPhotoPath = photoPath) else it
        }
        return true
    }

    override suspend fun setCompleted(id: Long, completed: Boolean) {
        if (completed) {
            completeReminder(id, null)
        } else {
            reminders.value = reminders.value.map {
                if (it.id == id) it.copy(isCompleted = false, completionPhotoPath = null) else it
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

    override suspend fun ensureDefaultTopics() {
        ensureDefaultTopicsCalled = true
    }
}
