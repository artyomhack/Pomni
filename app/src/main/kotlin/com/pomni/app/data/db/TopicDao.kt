package com.pomni.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import kotlinx.coroutines.flow.Flow

@Dao
interface TopicDao {
    fun observeAll(): Flow<List<Topic>>

    suspend fun findByName(name: String): Topic?

    suspend fun getById(id: Long): Topic?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(topic: Topic): Long
}
