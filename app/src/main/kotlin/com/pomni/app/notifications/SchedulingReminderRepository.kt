package com.pomni.app.notifications

import com.pomni.app.data.ReminderRepository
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
    override fun observeActive(): Flow<List<Reminder>> = TODO()

    override fun observeCompleted(): Flow<List<Reminder>> = TODO()

    override fun observeTopics(): Flow<List<Topic>> = TODO()

    override suspend fun getReminder(id: Long): Reminder? = TODO()

    override suspend fun getActiveReminders(): List<Reminder> = TODO()

    override suspend fun createReminder(
        text: String,
        dueAtUtc: Long,
        urgency: Urgency,
        topicId: Long?,
        recurrence: Recurrence,
        repeatDays: Set<DayOfWeek>,
        requirePhotoConfirmation: Boolean,
    ): Long = TODO()

    override suspend fun updateReminder(reminder: Reminder) = TODO()

    override suspend fun completeReminder(id: Long, photoPath: String?): Boolean = TODO()

    override suspend fun setCompleted(id: Long, completed: Boolean) = TODO()

    override suspend fun deleteReminder(id: Long) = TODO()

    override suspend fun getOrCreateTopic(name: String): Long = TODO()

    override suspend fun ensureDefaultTopics() = TODO()
}
