package com.pomni.app.data

import com.pomni.app.data.db.CompletionVersion
import com.pomni.app.data.db.Recurrence
import com.pomni.app.data.db.Reminder
import com.pomni.app.data.db.Topic
import com.pomni.app.data.db.Urgency
import kotlinx.coroutines.flow.Flow
import java.time.DayOfWeek

interface ReminderRepository {
    fun observeActive(): Flow<List<Reminder>>

    fun observeCompleted(): Flow<List<Reminder>>

    fun observeTopics(): Flow<List<Topic>>

    suspend fun getReminder(id: Long): Reminder?

    suspend fun getActiveReminders(): List<Reminder>

    suspend fun createReminder(
        text: String,
        dueAtUtc: Long,
        urgency: Urgency,
        topicId: Long?,
        topicIds: List<Long> = emptyList(),
        recurrence: Recurrence,
        repeatDays: Set<DayOfWeek>,
        requirePhotoConfirmation: Boolean,
        alarmEnabled: Boolean = false,
        description: String? = null,
        descriptionVoicePath: String? = null,
        descriptionVoiceDurationMs: Long? = null,
        advanceReminderMinutes: List<Int>? = null,
    ): Long

    suspend fun updateReminder(reminder: Reminder)

    suspend fun completeReminder(id: Long, photoPaths: List<String>): Boolean

    suspend fun completeReminder(id: Long, photoPath: String?): Boolean =
        completeReminder(id, listOfNotNull(photoPath?.takeIf { it.isNotBlank() }))

    suspend fun setCompleted(id: Long, completed: Boolean)

    suspend fun updateCompletionComment(id: Long, comment: String?)

    suspend fun deleteReminder(id: Long)

    /** Мягкое удаление: напоминание уходит в корзину архива и может быть восстановлено. */
    suspend fun softDeleteReminder(id: Long)

    fun observeDeleted(): Flow<List<Reminder>>

    suspend fun restoreDeletedReminder(id: Long)

    /** Полное удаление из корзины (или активного) вместе с версиями и файлами. */
    suspend fun deleteReminderPermanently(id: Long)

    /** Очищает корзину целиком; возвращает число удалённых. */
    suspend fun clearDeletedReminders(): Int

    /** Удаляет из корзины записи старше retentionDays дней; возвращает число удалённых. */
    suspend fun purgeExpiredDeleted(retentionDays: Int, nowMillis: Long): Int

    /** История результатов выполнения по всем напоминаниям (для чипа «Есть результат» и шторки деталей). */
    fun observeAllVersions(): Flow<List<CompletionVersion>>

    suspend fun getVersions(reminderId: Long): List<CompletionVersion>

    suspend fun getVersion(versionId: Long): CompletionVersion?

    /** Возвращает версию как текущий результат (сохраняя предыдущий текущий как версию). */
    suspend fun restoreVersion(versionId: Long): Boolean

    /** Возвращает текущую сохранённую версию (отмена отмены выполнения). */
    suspend fun restoreLatestVersion(reminderId: Long): Boolean

    suspend fun deleteVersion(versionId: Long): Boolean

    /** Удаляет все версии, кроме текущей; возвращает число удалённых. */
    suspend fun clearVersionHistory(reminderId: Long): Int

    suspend fun getOrCreateTopic(name: String): Long

    suspend fun createTopic(
        name: String,
        iconKey: String,
        colorKey: String,
        customIconPath: String?,
    ): TopicSaveResult

    suspend fun updateTopic(
        id: Long,
        name: String,
        iconKey: String,
        colorKey: String,
        customIconPath: String?,
    ): TopicSaveResult

    suspend fun deleteTopic(id: Long)

    suspend fun ensureDefaultTopics()
}
