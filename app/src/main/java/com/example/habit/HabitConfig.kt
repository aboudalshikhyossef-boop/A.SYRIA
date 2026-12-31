package com.example.habit

/**
 * Single source of tunable constants for the optional "إيقاعي" habit rhythm feature.
 * Contains no runtime state and performs no I/O.
 */
object HabitConfig {
    const val DEDUPE_WINDOW_MS: Long = 60_000L
    const val UNDO_WINDOW_MS: Long = 60_000L
    const val EVENING_CHECK_OFFSET_MIN: Int = 60
    const val DEFAULT_OFF_DAY_WAKE_SHIFT_MIN: Int = 120
    val MAX_RECENT_BACKDATE_OPTIONS_MIN: List<Int> = listOf(5, 10, 30)

    const val DATABASE_NAME: String = "habit.db"
    const val PROFILE_SINGLETON_ID: Int = 1

    const val CHANNEL_ID: String = "habit_pace"
    const val NOTIFICATION_TAG: String = "habit"
    const val NOTIFICATION_ID_LOGGER: Int = 7101
    const val NOTIFICATION_ID_EVENING: Int = 7102
    const val ALARM_REQUEST_CODE_EVENING: Int = 71001
    const val TILE_SUBTITLE_REVERT_MS: Long = 3_000L

    const val DEFAULT_SLEEP_START_MIN: Int = 23 * 60 + 30
    const val DEFAULT_SLEEP_END_MIN: Int = 7 * 60 + 30
    // Friday (bit 4) and Saturday (bit 5) using DayOfWeek.value - 1
    const val DEFAULT_OFF_DAYS_BITMASK: Int = (1 shl 4) or (1 shl 5)
    const val DEFAULT_BASELINE_PROGRESS_PERCENT: Int = 0

    // Phase 2 — BioDay resolution & pacing constants
    const val MIN_SLEEP_GAP_MS: Long = 4 * 3600_000L
    const val MIN_WINDOW_OVERLAP_MS: Long = 3 * 3600_000L
    const val FORGOTTEN_LOG_GAP_MS: Long = 24 * 3600_000L
    const val AWAKE_GAP_ASK_THRESHOLD_MS: Long = 6 * 3600_000L
    const val MAX_DAY_LENGTH_MS: Long = 30 * 3600_000L
    const val MIN_DAY_AGE_MS: Long = 6 * 3600_000L
    const val MIN_NIGHTS_FOR_SLEEP_UPDATE: Int = 3
    const val SLEEP_UPDATE_LOOKBACK_NIGHTS: Int = 7
    const val BASELINE_REQUIRED_GOOD_DAYS: Int = 5
    const val BASELINE_FALLBACK_CALENDAR_DAYS: Int = 10
    const val BASELINE_FALLBACK_MIN_GOOD_DAYS: Int = 3
    const val MIN_SAMPLES_FOR_PERIOD_MEDIAN: Int = 6
    val TTFC_MEDIAN_MIN: Map<String, Int> = mapOf(
        "<5" to 3,
        "5-30" to 18,
        "31-60" to 45,
        ">60" to 75
    )
    const val DEFAULT_TTFC_MEDIAN_MIN: Int = 18

    // Phase 3 — SYNC, PROBE, ADAPT, QUIT pacing constants
    const val SYNC_DURATION_DAYS: Int = 1
    const val PROBE_DURATION_DAYS: Int = 3
    const val PROBE_DELAY_MIN: Int = 5
    const val SYNC_ACCURACY_MIN_MS: Long = 10 * 60_000L
    const val SYNC_ACCURACY_RATIO: Double = 0.25
    const val DELAY_SUCCESS_GRACE_MS: Long = 60_000L
    const val DELAY_NOSMOKE_WINDOW_MS: Long = 60 * 60_000L
    const val ADAPT_EXPAND_EVERY_DAYS: Int = 2
    const val ADAPT_EXPAND_RATE_DEFAULT: Double = 0.50
    const val ADAPT_EXPAND_RATE_LOW_TOLERANCE: Double = 0.60
    const val STEP_MIN_SAMPLES: Int = 3
    const val STEP_LOOKBACK_OFFERS: Int = 5
    const val STEP_UP_THRESHOLD: Double = 0.70
    const val STEP_HOLD_MIN_THRESHOLD: Double = 0.40
    const val DELAY_STEP_GENTLE_MIN: Int = 3
    const val DELAY_STEP_STEADY_MIN: Int = 5
    const val MIN_DELAY_MIN: Int = 5
    const val MAX_DELAY_MIN: Int = 60
    const val QUIT_MIN_DAYS_AHEAD: Int = 7
    const val QUIT_MAX_DAYS_AHEAD: Int = 28
    const val QUIT_DEFAULT_DAYS_AHEAD: Int = 21
    const val QUIT_HIGH_SLIP_COUNT: Int = 3
    val QUIT_CHECKIN_DAYS: List<Int> = listOf(1, 3, 7, 30)

    const val NOTIFICATION_ID_PROMPT: Int = 7103
    const val ALARM_REQUEST_CODE_PROMPT: Int = 71002
    const val ALARM_REQUEST_CODE_NOSMOKE: Int = 71003
    const val ALARM_REQUEST_CODE_DAY7: Int = 71004

    // Phase 4 — Ramadan & Post-Ramadan constants
    const val RAMADAN_CONFIRM_HOUR_LOCAL: Int = 21
    const val RAMADAN_CONFIRM_MINUTE_LOCAL: Int = 0
    const val RAMADAN_CONFIRM_MAX_ATTEMPTS: Int = 3
    const val RAMADAN_SILENT_NIGHTS: Int = 3
    const val POST_RAMADAN_DAYS: Int = 3
    const val RAMADAN_R1_END_MS: Long = 2 * 3600_000L
    const val RAMADAN_R2_END_MS: Long = 5 * 3600_000L
    const val NOTIFICATION_ID_RAMADAN: Int = 7104
    const val ALARM_REQUEST_CODE_RAMADAN: Int = 71005
}

object HabitSource {
    const val TILE = "TILE"
    const val NOTIFICATION = "NOTIFICATION"
    const val APP = "APP"
    const val WIDGET = "WIDGET"
}

object HabitMode {
    const val NORMAL = "NORMAL"
    const val RAMADAN = "RAMADAN"
    const val POST_RAMADAN = "POST_RAMADAN"
}

object HabitScheduleType {
    const val FIXED = "FIXED"
    const val SHIFTING = "SHIFTING"
    const val NIGHT = "NIGHT"
}

object HabitOffDaySleepMode {
    const val SAME = "SAME"
    const val LATER_2H = "LATER_2H"
    const val CUSTOM = "CUSTOM"
}

object HabitPaceStyle {
    const val GENTLE_3 = "GENTLE_3"
    const val STEADY_5 = "STEADY_5"
}

object HabitPhase {
    const val BASELINE = "BASELINE"
    const val SYNC = "SYNC"
    const val PROBE = "PROBE"
    const val ADAPT = "ADAPT"
    const val QUIT = "QUIT"
}

object HabitOutcome {
    const val SUCCESS = "SUCCESS"
    const val SUCCESS_NOSMOKE = "SUCCESS_NOSMOKE"
    const val EARLY = "EARLY"
    const val REFUSED = "REFUSED"
}

object HabitRamadanState {
    const val NONE = "NONE"
    const val RAMADAN = "RAMADAN"
    const val POST_RAMADAN = "POST_RAMADAN"
    const val OPT_OUT_PREFIX = "OPT_OUT_"

    fun optOutForYear(hijriYear: Int): String = "$OPT_OUT_PREFIX$hijriYear"

    fun isOptedOutForYear(state: String?, hijriYear: Int): Boolean {
        return state == optOutForYear(hijriYear)
    }

    fun isOverlayActive(state: String?): Boolean {
        return state == RAMADAN || state == POST_RAMADAN
    }
}
