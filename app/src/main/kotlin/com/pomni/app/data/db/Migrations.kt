package com.pomni.app.data.db

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

val MIGRATION_1_2: Migration = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE reminders ADD COLUMN completedAtUtc INTEGER")
        db.execSQL("ALTER TABLE reminders ADD COLUMN completionComment TEXT")
    }
}
