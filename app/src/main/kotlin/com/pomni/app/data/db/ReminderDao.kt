package com.pomni.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ReminderDao {
    @Query("SELECT * FROM reminders WHERE isCompleted = 0 AND deletedAtUtc IS NULL ORDER BY dueAtUtc ASC")
    fun observeActive(): Flow<List<Reminder>>

    @Query("SELECT * FROM reminders WHERE isCompleted = 1 AND deletedAtUtc IS NULL ORDER BY dueAtUtc ASC")
    fun observeCompleted(): Flow<List<Reminder>>

    @Query("SELECT * FROM reminders WHERE deletedAtUtc IS NOT NULL ORDER BY deletedAtUtc DESC")
    fun observeDeleted(): Flow<List<Reminder>>

    @Query("SELECT * FROM reminders WHERE deletedAtUtc IS NOT NULL ORDER BY deletedAtUtc DESC")
    suspend fun getDeleted(): List<Reminder>

    @Query("SELECT * FROM reminders WHERE id = :id")
    suspend fun getById(id: Long): Reminder?

    @Query("SELECT * FROM reminders WHERE isCompleted = 0 AND deletedAtUtc IS NULL")
    suspend fun getActive(): List<Reminder>

    @Query("SELECT * FROM reminders ORDER BY id ASC")
    suspend fun getAll(): List<Reminder>

    @Query("DELETE FROM reminders WHERE deletedAtUtc IS NOT NULL AND deletedAtUtc < :cutoff")
    suspend fun deleteExpiredDeleted(cutoff: Long)

    @Insert
    suspend fun insert(reminder: Reminder): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(reminders: List<Reminder>)

    @Update
    suspend fun update(reminder: Reminder)

    @Query("DELETE FROM reminders WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM reminders")
    suspend fun deleteAll()

    @Query("UPDATE reminders SET isCompleted = :completed WHERE id = :id")
    suspend fun setCompleted(id: Long, completed: Boolean)
}
