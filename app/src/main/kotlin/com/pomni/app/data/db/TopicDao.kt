package com.pomni.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface TopicDao {
    @Query("SELECT * FROM topics ORDER BY name ASC")
    fun observeAll(): Flow<List<Topic>>

    @Query("SELECT * FROM topics WHERE name = :name LIMIT 1")
    suspend fun findByName(name: String): Topic?

    @Query("SELECT * FROM topics WHERE LOWER(name) = LOWER(:name) LIMIT 1")
    suspend fun findByNameIgnoreCase(name: String): Topic?

    @Query("SELECT * FROM topics WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): Topic?

    @Query("SELECT * FROM topics ORDER BY id ASC")
    suspend fun getAll(): List<Topic>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(topic: Topic): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(topics: List<Topic>)

    @Update
    suspend fun update(topic: Topic)

    @Query("DELETE FROM topics WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM topics")
    suspend fun deleteAll()
}
