package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        AlarmEntity::class,
        ScheduleEventEntity::class,
        WorldCityEntity::class,
        RecurringTaskEntity::class,
        FixedChimeEntity::class,
        IntervalReminderEntity::class,
        PlanExecutionEntity::class,
        FocusSessionEntity::class,
        RssFeedEntity::class
    ],
    version = 5,
    exportSchema = false
)
abstract class ChronosDatabase : RoomDatabase() {
    abstract fun alarmDao(): AlarmDao
    abstract fun scheduleEventDao(): ScheduleEventDao
    abstract fun worldCityDao(): WorldCityDao
    abstract fun recurringTaskDao(): RecurringTaskDao
    abstract fun fixedChimeDao(): FixedChimeDao
    abstract fun intervalReminderDao(): IntervalReminderDao
    abstract fun planExecutionDao(): PlanExecutionDao
    abstract fun focusSessionDao(): FocusSessionDao
    abstract fun rssFeedDao(): RssFeedDao

    companion object {
        @Volatile
        private var INSTANCE: ChronosDatabase? = null

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE recurring_tasks ADD COLUMN longBreakMinutes INTEGER NOT NULL DEFAULT 15")
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE recurring_tasks ADD COLUMN selfDisciplineMode INTEGER NOT NULL DEFAULT 0")
            }
        }

        fun getInstance(context: Context): ChronosDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ChronosDatabase::class.java,
                    "chronos_clock.db"
                )
                    .addMigrations(MIGRATION_3_4, MIGRATION_4_5)
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
