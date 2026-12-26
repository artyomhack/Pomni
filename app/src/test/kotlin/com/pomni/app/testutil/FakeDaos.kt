package com.pomni.app.testutil

import com.pomni.app.data.db.Reminder
import com.pomni.app.data.db.ReminderDao
import com.pomni.app.data.db.Topic
import com.pomni.app.data.db.TopicDao
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/** In-memory замена Room-DAO для тестов логики LocalReminderRepository (без Android/Room). */
class FakeReminderDao : ReminderDao {
    private val state = MutableStateFlow<List<Reminder>>(emptyList())
    private var nextId = 1L

    fun seed(reminder: Reminder): Long = insertSync(reminder)

    fun snapshot(): List<Reminder> = state.value

    private fun insertSync(reminder: Reminder): Long {
        val id = if (reminder.id != 0L) reminder.id else nextId
        if (id >= nextId) nextId = id + 1
        state.value = state.value + reminder.copy(id = id)
        return id
    }

    override fun observeActive(): Flow<List<Reminder>> =
        state.map { list -> list.filter { !it.isCompleted && it.deletedAtUtc == null }.sortedBy { it.dueAtUtc } }

    override fun observeCompleted(): Flow<List<Reminder>> =
        state.map { list -> list.filter { it.isCompleted && it.deletedAtUtc == null }.sortedBy { it.dueAtUtc } }

    override fun observeDeleted(): Flow<List<Reminder>> =
        state.map { list -> list.filter { it.deletedAtUtc != null }.sortedByDescending { it.deletedAtUtc } }

    override suspend fun getDeleted(): List<Reminder> =
        state.value.filter { it.deletedAtUtc != null }.sortedByDescending { it.deletedAtUtc }

    override suspend fun getById(id: Long): Reminder? = state.value.firstOrNull { it.id == id }

    override suspend fun getActive(): List<Reminder> = state.value.filter { !it.isCompleted && it.deletedAtUtc == null }

    override suspend fun getAll(): List<Reminder> = state.value.sortedBy { it.id }

    override suspend fun deleteExpiredDeleted(cutoff: Long) {
        state.value = state.value.filterNot { it.deletedAtUtc != null && it.deletedAtUtc < cutoff }
    }

    override suspend fun insert(reminder: Reminder): Long = insertSync(reminder)

    override suspend fun insertAll(reminders: List<Reminder>) {
        reminders.forEach { insertSync(it) }
    }

    override suspend fun update(reminder: Reminder) {
        state.value = state.value.map { if (it.id == reminder.id) reminder else it }
    }

    override suspend fun deleteById(id: Long) {
        state.value = state.value.filterNot { it.id == id }
    }

    override suspend fun deleteAll() {
        state.value = emptyList()
    }

    override suspend fun setCompleted(id: Long, completed: Boolean) {
        state.value = state.value.map { if (it.id == id) it.copy(isCompleted = completed) else it }
    }
}

/** In-memory замена Room-DAO тем же поведением, что @Insert(onConflict = IGNORE) + UNIQUE(name). */
class FakeTopicDao : TopicDao {
    private val state = MutableStateFlow<List<Topic>>(emptyList())
    private var nextId = 1L

    fun seed(topic: Topic): Long = insertSync(topic)

    fun snapshot(): List<Topic> = state.value

    private fun insertSync(topic: Topic): Long {
        if (state.value.any { it.name == topic.name }) return -1L
        val id = if (topic.id != 0L) topic.id else nextId
        if (id >= nextId) nextId = id + 1
        state.value = state.value + topic.copy(id = id)
        return id
    }

    override fun observeAll(): Flow<List<Topic>> = state.map { list -> list.sortedBy { it.name } }

    override suspend fun findByName(name: String): Topic? = state.value.firstOrNull { it.name == name }

    override suspend fun findByNameIgnoreCase(name: String): Topic? =
        state.value.firstOrNull { it.name.equals(name, ignoreCase = true) }

    override suspend fun getById(id: Long): Topic? = state.value.firstOrNull { it.id == id }

    override suspend fun getAll(): List<Topic> = state.value.sortedBy { it.id }

    override suspend fun insert(topic: Topic): Long = insertSync(topic)

    override suspend fun insertAll(topics: List<Topic>) {
        topics.forEach { topic ->
            state.value = state.value.filterNot { it.id == topic.id } + topic
        }
    }

    override suspend fun update(topic: Topic) {
        state.value = state.value.map { if (it.id == topic.id) topic else it }
    }

    override suspend fun deleteById(id: Long) {
        state.value = state.value.filterNot { it.id == id }
    }

    override suspend fun deleteAll() {
        state.value = emptyList()
    }
}

/** In-memory замена Room-DAO истории выполнения. */
class FakeCompletionVersionDao : com.pomni.app.data.db.CompletionVersionDao {
    private val state = MutableStateFlow<List<com.pomni.app.data.db.CompletionVersion>>(emptyList())
    private var nextId = 1L

    private fun sortedFor(reminderId: Long): List<com.pomni.app.data.db.CompletionVersion> =
        state.value.filter { it.reminderId == reminderId }
            .sortedWith(compareByDescending<com.pomni.app.data.db.CompletionVersion> { it.completedAtUtc }.thenByDescending { it.id })

    override fun observeForReminder(reminderId: Long): Flow<List<com.pomni.app.data.db.CompletionVersion>> =
        state.map { list ->
            list.filter { it.reminderId == reminderId }
                .sortedWith(compareByDescending<com.pomni.app.data.db.CompletionVersion> { it.completedAtUtc }.thenByDescending { it.id })
        }

    override fun observeAll(): Flow<List<com.pomni.app.data.db.CompletionVersion>> =
        state.map { list ->
            list.sortedWith(
                compareBy<com.pomni.app.data.db.CompletionVersion> { it.reminderId }
                    .thenByDescending { it.completedAtUtc }
                    .thenByDescending { it.id },
            )
        }

    override suspend fun getForReminder(reminderId: Long) = sortedFor(reminderId)

    override suspend fun getById(id: Long) = state.value.firstOrNull { it.id == id }

    override suspend fun getCurrentForReminder(reminderId: Long) =
        sortedFor(reminderId).firstOrNull { it.isCurrent }

    override suspend fun getAll(): List<com.pomni.app.data.db.CompletionVersion> = state.value.sortedBy { it.id }

    override suspend fun insert(version: com.pomni.app.data.db.CompletionVersion): Long {
        val id = if (version.id != 0L) version.id else nextId
        if (id >= nextId) nextId = id + 1
        state.value = state.value + version.copy(id = id)
        return id
    }

    override suspend fun insertAll(versions: List<com.pomni.app.data.db.CompletionVersion>) {
        versions.forEach { v ->
            state.value = state.value.filterNot { it.id == v.id } + v
            if (v.id >= nextId) nextId = v.id + 1
        }
    }

    override suspend fun update(version: com.pomni.app.data.db.CompletionVersion) {
        state.value = state.value.map { if (it.id == version.id) version else it }
    }

    override suspend fun deleteById(id: Long) {
        state.value = state.value.filterNot { it.id == id }
    }

    override suspend fun deleteByIds(ids: List<Long>) {
        state.value = state.value.filterNot { it.id in ids }
    }

    override suspend fun deleteByReminderId(reminderId: Long) {
        state.value = state.value.filterNot { it.reminderId == reminderId }
    }

    override suspend fun deleteAll() {
        state.value = emptyList()
    }

    override suspend fun clearCurrent(reminderId: Long) {
        state.value = state.value.map { if (it.reminderId == reminderId) it.copy(isCurrent = false) else it }
    }

    override suspend fun markCurrent(id: Long) {
        state.value = state.value.map { if (it.id == id) it.copy(isCurrent = true) else it }
    }
}
