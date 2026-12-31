package com.example.habit.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.habit.HabitConfig
import com.example.habit.HabitOffDaySleepMode
import com.example.habit.HabitPaceStyle
import com.example.habit.HabitPhase
import com.example.habit.HabitRamadanState
import com.example.habit.HabitScheduleType

@Entity(
    tableName = "smoke_events",
    indices = [Index(value = ["atEpochMs"])]
)
data class SmokeEvent(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val atEpochMs: Long,
    val zoneOffsetSec: Int,
    val source: String,
    val estimated: Boolean,
    val mode: String
)

@Entity(
    tableName = "gap_answers",
    primaryKeys = ["prevEventId", "nextEventId"]
)
data class GapAnswer(
    val prevEventId: Long,
    val nextEventId: Long,
    val slept: Boolean
)

@Entity(tableName = "blocked_periods")
data class BlockedPeriod(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val startEpochMs: Long,
    val endEpochMs: Long? = null
)

@Entity(tableName = "day_notes")
data class DayNote(
    @PrimaryKey val firstEventId: Long,
    val missedBucket: String,
    val ttfcBucket: String? = null
)

@Entity(tableName = "delay_offers")
data class DelayOffer(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val urgeAtEpochMs: Long,
    val delayMin: Int,
    val period: String,
    val phase: String,
    val outcome: String? = null,
    val resolvedAtEpochMs: Long? = null
)

@Entity(tableName = "habit_profile")
data class HabitProfile(
    @PrimaryKey val id: Int = HabitConfig.PROFILE_SINGLETON_ID,
    val sleepStartMin: Int = HabitConfig.DEFAULT_SLEEP_START_MIN,
    val sleepEndMin: Int = HabitConfig.DEFAULT_SLEEP_END_MIN,
    val scheduleType: String = HabitScheduleType.FIXED,
    val offDaysBitmask: Int = HabitConfig.DEFAULT_OFF_DAYS_BITMASK,
    val offDaySleepMode: String = HabitOffDaySleepMode.LATER_2H,
    val offDaySleepStartMin: Int? = null,
    val offDaySleepEndMin: Int? = null,
    val paceStyle: String = HabitPaceStyle.GENTLE_3,
    val waitTolerance: String? = null,
    val calmPeriod: String? = null,
    val copingChoices: String? = null,
    val reason: String? = null,
    val phase: String = HabitPhase.BASELINE,
    val ramadanState: String = HabitRamadanState.NONE,
    val manualCityKey: String? = null,
    val manualLat: Double? = null,
    val manualLon: Double? = null,
    val paused: Boolean = false,
    val reducedNotifications: Boolean = false,
    val onboardingCompleted: Boolean = false,
    // Phase 3 fields (persisted in habit.db v2 via explicit MIGRATION_1_2)
    val activePeriods: String? = null,
    val delayMinByPeriod: String? = null,
    val phaseEnteredAtEpochMs: Long? = null,
    val lowConfidence: Boolean = false,
    val quitDateEpochDay: Long? = null,
    val lastAdjustedClosedDayStartMs: Long? = null,
    val lastExpandedClosedDayCount: Int = 0,
    val lastPredictedUrgeEpochMs: Long? = null,
    val lastSyncIntervalMs: Long? = null,
    val day7PromptSent: Boolean = false,
    val lastQuitCheckInDay: Int? = null,
    val lastSlipTrigger: String? = null,
    // Phase 4 fields (persisted in habit.db v3 via explicit MIGRATION_2_3)
    val ramadanStartEpochDay: Long? = null,
    val ramadanConfirmedAuto: Boolean = false,
    val ramadanPromptAttempts: Int = 0,
    val ramadanLastPromptEpochDay: Long? = null,
    val eidPromptAttempts: Int = 0,
    val eidLastPromptEpochDay: Long? = null,
    val ramadanMaghribConfirmed: Boolean = false,
    val preRamadanPhase: String? = null,
    val preRamadanBaselineMedian: Int? = null,
    val preRamadanDelayMinByPeriod: String? = null,
    val postRamadanStartEpochDay: Long? = null,
    val ramadanMidEntry: Boolean = false,
    val ramadanHijriYear: Int? = null
)
