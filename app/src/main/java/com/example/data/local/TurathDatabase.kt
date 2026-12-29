package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        ChatSessionEntity::class,
        ChatMessageEntity::class,
        BookmarkedCitationEntity::class,
        CachedKitabEntryEntity::class,
        CachedPageTranslationEntity::class,
        CachedBookStructureEntity::class,
        SyncedJsonSourceEntity::class
    ],
    version = 6,
    exportSchema = false
)
abstract class TurathDatabase : RoomDatabase() {
    abstract fun turathDao(): TurathDao

    companion object {
        @Volatile
        private var INSTANCE: TurathDatabase? = null

        fun getInstance(context: Context): TurathDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    TurathDatabase::class.java,
                    "taut_hadis_database"
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
