package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ConversationEntity::class,
        MessageEntity::class,
        MemoryEntity::class,
        DocumentDraftEntity::class,
        UserProfileEntity::class,
        ActionLogEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class DiabloDatabase : RoomDatabase() {
    abstract fun diabloDao(): DiabloDao

    companion object {
        @Volatile
        private var INSTANCE: DiabloDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS action_logs (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        actionName TEXT NOT NULL,
                        encryptedSummary TEXT NOT NULL,
                        status TEXT NOT NULL,
                        requiresApproval INTEGER NOT NULL,
                        requiresBiometric INTEGER NOT NULL,
                        timestamp INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE memories ADD COLUMN approvedForAi INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE memories ADD COLUMN tag TEXT NOT NULL DEFAULT 'NOTE'")
                // Preserve prior opt-in only for Personal memories that were already authorized;
                // Business, Client, and unsynced Personal entries stay unapproved by default.
                db.execSQL("UPDATE memories SET approvedForAi = 1 WHERE category = 'PERSONAL' AND syncAllowed = 1")
            }
        }

        fun getInstance(context: Context): DiabloDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    DiabloDatabase::class.java,
                    "diablo_encrypted_vault.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
