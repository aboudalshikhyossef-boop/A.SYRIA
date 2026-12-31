package com.example.habit.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.habit.HabitConfig

@Database(
    entities = [
        SmokeEvent::class,
        GapAnswer::class,
        BlockedPeriod::class,
        DayNote::class,
        DelayOffer::class,
        HabitProfile::class
    ],
    version = 3,
    exportSchema = true
)
abstract class HabitDatabase : RoomDatabase() {
    abstract fun smokeEventDao(): SmokeEventDao
    abstract fun gapAnswerDao(): GapAnswerDao
    abstract fun blockedPeriodDao(): BlockedPeriodDao
    abstract fun dayNoteDao(): DayNoteDao
    abstract fun delayOfferDao(): DelayOfferDao
    abstract fun habitProfileDao(): HabitProfileDao

    companion object {
        @Volatile
        private var instance: HabitDatabase? = null

        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE habit_profile ADD COLUMN activePeriods TEXT")
                db.execSQL("ALTER TABLE habit_profile ADD COLUMN delayMinByPeriod TEXT")
                db.execSQL("ALTER TABLE habit_profile ADD COLUMN phaseEnteredAtEpochMs INTEGER")
                db.execSQL("ALTER TABLE habit_profile ADD COLUMN lowConfidence INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE habit_profile ADD COLUMN quitDateEpochDay INTEGER")
                db.execSQL("ALTER TABLE habit_profile ADD COLUMN lastAdjustedClosedDayStartMs INTEGER")
                db.execSQL("ALTER TABLE habit_profile ADD COLUMN lastExpandedClosedDayCount INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE habit_profile ADD COLUMN lastPredictedUrgeEpochMs INTEGER")
                db.execSQL("ALTER TABLE habit_profile ADD COLUMN lastSyncIntervalMs INTEGER")
                db.execSQL("ALTER TABLE habit_profile ADD COLUMN day7PromptSent INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE habit_profile ADD COLUMN lastQuitCheckInDay INTEGER")
                db.execSQL("ALTER TABLE habit_profile ADD COLUMN lastSlipTrigger TEXT")
            }
        }

        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE habit_profile ADD COLUMN ramadanStartEpochDay INTEGER")
                db.execSQL("ALTER TABLE habit_profile ADD COLUMN ramadanConfirmedAuto INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE habit_profile ADD COLUMN ramadanPromptAttempts INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE habit_profile ADD COLUMN ramadanLastPromptEpochDay INTEGER")
                db.execSQL("ALTER TABLE habit_profile ADD COLUMN eidPromptAttempts INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE habit_profile ADD COLUMN eidLastPromptEpochDay INTEGER")
                db.execSQL("ALTER TABLE habit_profile ADD COLUMN ramadanMaghribConfirmed INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE habit_profile ADD COLUMN preRamadanPhase TEXT")
                db.execSQL("ALTER TABLE habit_profile ADD COLUMN preRamadanBaselineMedian INTEGER")
                db.execSQL("ALTER TABLE habit_profile ADD COLUMN preRamadanDelayMinByPeriod TEXT")
                db.execSQL("ALTER TABLE habit_profile ADD COLUMN postRamadanStartEpochDay INTEGER")
                db.execSQL("ALTER TABLE habit_profile ADD COLUMN ramadanMidEntry INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE habit_profile ADD COLUMN ramadanHijriYear INTEGER")
            }
        }

        fun getInstance(context: Context): HabitDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    HabitDatabase::class.java,
                    HabitConfig.DATABASE_NAME
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
