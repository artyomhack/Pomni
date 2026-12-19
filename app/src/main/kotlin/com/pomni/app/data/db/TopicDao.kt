package com.pomni.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface TopicDao {
    @Query("SELECT * FROM topics ORDER BY name ASC")
    fun observeAll(): Flow<List<Topic>>

    @Query("SELECT * FROM topics WHERE name = :name LIMIT 1")
    suspend fun findByName(name: String): Topic?

    @Query("SELECT * FROM topics WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): Topic?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(topic: Topic): Long
}
