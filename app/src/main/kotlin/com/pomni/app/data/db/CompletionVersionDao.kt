package com.pomni.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface CompletionVersionDao {
    @Query("SELECT * FROM completion_versions WHERE reminderId = :reminderId ORDER BY completedAtUtc DESC, id DESC")
    fun observeForReminder(reminderId: Long): Flow<List<CompletionVersion>>

    @Query("SELECT * FROM completion_versions ORDER BY reminderId ASC, completedAtUtc DESC, id DESC")
    fun observeAll(): Flow<List<CompletionVersion>>

    @Query("SELECT * FROM completion_versions WHERE reminderId = :reminderId ORDER BY completedAtUtc DESC, id DESC")
    suspend fun getForReminder(reminderId: Long): List<CompletionVersion>

    @Query("SELECT * FROM completion_versions WHERE id = :id")
    suspend fun getById(id: Long): CompletionVersion?

    @Query("SELECT * FROM completion_versions WHERE reminderId = :reminderId AND isCurrent = 1 ORDER BY completedAtUtc DESC, id DESC LIMIT 1")
    suspend fun getCurrentForReminder(reminderId: Long): CompletionVersion?

    @Query("SELECT * FROM completion_versions ORDER BY id ASC")
    suspend fun getAll(): List<CompletionVersion>

    @Insert
    suspend fun insert(version: CompletionVersion): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(versions: List<CompletionVersion>)

    @Update
    suspend fun update(version: CompletionVersion)

    @Query("DELETE FROM completion_versions WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM completion_versions WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)

    @Query("DELETE FROM completion_versions WHERE reminderId = :reminderId")
    suspend fun deleteByReminderId(reminderId: Long)

    @Query("DELETE FROM completion_versions")
    suspend fun deleteAll()

    @Query("UPDATE completion_versions SET isCurrent = 0 WHERE reminderId = :reminderId")
    suspend fun clearCurrent(reminderId: Long)

    @Query("UPDATE completion_versions SET isCurrent = 1 WHERE id = :id")
    suspend fun markCurrent(id: Long)
}
