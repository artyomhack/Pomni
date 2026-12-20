package com.pomni.app.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(entities = [Reminder::class, Topic::class, CompletionVersion::class], version = 7, exportSchema = true)
@TypeConverters(Converters::class)
abstract class PomniDatabase : RoomDatabase() {
    abstract fun reminderDao(): ReminderDao

    abstract fun topicDao(): TopicDao

    abstract fun completionVersionDao(): CompletionVersionDao
}
