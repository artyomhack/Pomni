package com.pomni.app.data.db

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

val MIGRATION_1_2: Migration = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE reminders ADD COLUMN completedAtUtc INTEGER")
        db.execSQL("ALTER TABLE reminders ADD COLUMN completionComment TEXT")
    }
}

val MIGRATION_2_3: Migration = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE topics ADD COLUMN iconKey TEXT NOT NULL DEFAULT 'other'")
        db.execSQL("ALTER TABLE topics ADD COLUMN colorKey TEXT NOT NULL DEFAULT 'blue'")
        db.execSQL("ALTER TABLE topics ADD COLUMN customIconPath TEXT")
        db.execSQL("ALTER TABLE reminders ADD COLUMN alarmEnabled INTEGER NOT NULL DEFAULT 0")
        db.execSQL("UPDATE topics SET iconKey = 'work', colorKey = 'blue' WHERE name = 'Работа'")
        db.execSQL("UPDATE topics SET iconKey = 'home', colorKey = 'green' WHERE name = 'Дом'")
        db.execSQL("UPDATE topics SET iconKey = 'personal', colorKey = 'amber' WHERE name = 'Личное'")
    }
}

val MIGRATION_3_4: Migration = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE reminders ADD COLUMN description TEXT")
        db.execSQL("ALTER TABLE reminders ADD COLUMN descriptionVoicePath TEXT")
        db.execSQL("ALTER TABLE reminders ADD COLUMN descriptionVoiceDurationMs INTEGER")
    }
}

val MIGRATION_4_5: Migration = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE reminders ADD COLUMN topicIds TEXT NOT NULL DEFAULT ''")
        db.execSQL("UPDATE reminders SET topicIds = CAST(topicId AS TEXT) WHERE topicId IS NOT NULL")
    }
}

val MIGRATION_5_6: Migration = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE reminders ADD COLUMN completionPhotoPaths TEXT NOT NULL DEFAULT ''")
        db.execSQL(
            "UPDATE reminders SET completionPhotoPaths = completionPhotoPath " +
                "WHERE completionPhotoPath IS NOT NULL AND completionPhotoPath != ''",
        )
    }
}

val MIGRATION_6_7: Migration = object : Migration(6, 7) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `completion_versions` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`reminderId` INTEGER NOT NULL, " +
                "`completedAtUtc` INTEGER NOT NULL, " +
                "`dueAtUtc` INTEGER NOT NULL, " +
                "`completionComment` TEXT, " +
                "`completionPhotoPaths` TEXT NOT NULL, " +
                "`isCurrent` INTEGER NOT NULL, " +
                "FOREIGN KEY(`reminderId`) REFERENCES `reminders`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_completion_versions_reminderId` " +
                "ON `completion_versions` (`reminderId`)",
        )
        // Текущие результаты уже выполненных напоминаний становятся первой версией истории.
        db.execSQL(
            "INSERT INTO completion_versions " +
                "(reminderId, completedAtUtc, dueAtUtc, completionComment, completionPhotoPaths, isCurrent) " +
                "SELECT id, COALESCE(completedAtUtc, dueAtUtc), dueAtUtc, completionComment, " +
                "CASE WHEN completionPhotoPaths != '' THEN completionPhotoPaths " +
                "ELSE COALESCE(completionPhotoPath, '') END, 1 " +
                "FROM reminders WHERE isCompleted = 1",
        )
    }
}

val MIGRATION_7_8: Migration = object : Migration(7, 8) {
    override fun migrate(db: SupportSQLiteDatabase) {
        // Мягкое удаление: NULL — обычное напоминание, время — лежит в корзине архива.
        db.execSQL("ALTER TABLE reminders ADD COLUMN deletedAtUtc INTEGER")
    }
}

val MIGRATION_8_9: Migration = object : Migration(8, 9) {
    override fun migrate(db: SupportSQLiteDatabase) {
        // Предупреждения заранее: NULL у старых задач — использовать значение из настроек.
        db.execSQL("ALTER TABLE reminders ADD COLUMN advanceReminderMinutes TEXT")
    }
}
