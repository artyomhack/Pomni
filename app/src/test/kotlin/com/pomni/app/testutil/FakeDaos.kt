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
        state.map { list -> list.filter { !it.isCompleted }.sortedBy { it.dueAtUtc } }

    override fun observeCompleted(): Flow<List<Reminder>> =
        state.map { list -> list.filter { it.isCompleted }.sortedBy { it.dueAtUtc } }

    override suspend fun getById(id: Long): Reminder? = state.value.firstOrNull { it.id == id }

    override suspend fun getActive(): List<Reminder> = state.value.filter { !it.isCompleted }

    override suspend fun insert(reminder: Reminder): Long = insertSync(reminder)

    override suspend fun update(reminder: Reminder) {
        state.value = state.value.map { if (it.id == reminder.id) reminder else it }
    }

    override suspend fun deleteById(id: Long) {
        state.value = state.value.filterNot { it.id == id }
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

    override suspend fun insert(topic: Topic): Long = insertSync(topic)

    override suspend fun update(topic: Topic) {
        state.value = state.value.map { if (it.id == topic.id) topic else it }
    }

    override suspend fun deleteById(id: Long) {
        state.value = state.value.filterNot { it.id == id }
    }
}
