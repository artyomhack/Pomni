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
