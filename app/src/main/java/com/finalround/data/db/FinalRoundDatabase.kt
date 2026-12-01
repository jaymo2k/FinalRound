package com.finalround.data.db

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

/**
 * The single source of truth for persistent state.
 *
 * Schema changes need explicit migrations. Never add fallbackToDestructiveMigration:
 * it would delete user data (Req 6.2).
 */
@Database(
    entities = [
        ProfileEntity::class,
        ProfileCategoryEntity::class,
        SessionEntity::class,
        SessionCategoryEntity::class,
        SessionPlayerEntity::class,
        ScoreEntryEntity::class,
        AppStateEntity::class,
    ],
    version = 2,
    exportSchema = true,
    autoMigrations = [
        // v2: nullable sessions.session_name.
        AutoMigration(from = 1, to = 2),
    ],
)
@TypeConverters(Converters::class)
abstract class FinalRoundDatabase : RoomDatabase() {
    abstract fun profileDao(): ProfileDao

    abstract fun sessionDao(): SessionDao

    abstract fun appStateDao(): AppStateDao

    companion object {
        const val NAME = "finalround.db"

        /** File-backed database. Foreign keys are enforced by Room by default. */
        fun create(context: Context): FinalRoundDatabase =
            Room.databaseBuilder(context.applicationContext, FinalRoundDatabase::class.java, NAME).build()
    }
}
