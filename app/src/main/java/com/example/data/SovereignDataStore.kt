package com.example.data

import android.content.Context
import android.os.SystemClock
import android.util.Log
import com.asyria.v4.BuildConfig
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.database.SovereigntyCipher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.util.Locale

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "sovereign_settings")

/** Temporary debug-only PIN timing metrics. No credentials or PIN material are included. */
private fun logAppPinTiming(stage: String, startedAtNanos: Long) {
    if (!BuildConfig.DEBUG) return
    val elapsedMs = (SystemClock.elapsedRealtimeNanos() - startedAtNanos) / 1_000_000.0
    Log.i(
        "ASYRIA_PIN_TIMING",
        "$stage=${String.format(Locale.US, "%.3f", elapsedMs)}"
    )
}

data class AppPinSettingsSnapshot(
    val hasCredential: Boolean,
    val enabled: Boolean,
    val failedAttempts: Int,
    val lockoutUntilMillis: Long
)

class SovereignDataStore(private val context: Context) {

    companion object {
        val OPERATOR_NAME       = stringPreferencesKey("operator_name")
        val NEURAL_ROLE         = stringPreferencesKey("neural_role")
        val GEMINI_API_KEY      = stringPreferencesKey("gemini_api_key")
        val GEMINI_SELECTED_MODEL = stringPreferencesKey("gemini_selected_model")
        val GEMINI_MODEL_FREE_VERIFIED = booleanPreferencesKey("gemini_model_free_verified")
        val GEMINI_VERIFIED_AT_MS = longPreferencesKey("gemini_verified_at_ms")
        val PROJECT_NAME        = stringPreferencesKey("project_name")
        val PROJECT_ID          = stringPreferencesKey("project_id")
        val PROJECT_NUMBER      = stringPreferencesKey("project_number")
        val IS_ARABIC           = booleanPreferencesKey("is_arabic")
        val STEALTH_MODE        = booleanPreferencesKey("stealth_mode")
        val LOCK_APP_ON_LAUNCH  = booleanPreferencesKey("lock_app_on_launch") // legacy; no longer used
        val APP_PIN_CREDENTIAL = stringPreferencesKey("app_pin_credential")
        val APP_PIN_ENABLED = booleanPreferencesKey("app_pin_enabled")
        val APP_PIN_FAILED_ATTEMPTS = intPreferencesKey("app_pin_failed_attempts")
        val APP_PIN_LOCKOUT_UNTIL = longPreferencesKey("app_pin_lockout_until")
        val CYBER_SCORE         = intPreferencesKey("cyber_score")
        val USER_LEVEL          = stringPreferencesKey("user_level")
        val USER_INTERESTS      = stringSetPreferencesKey("user_interests")
        val CALIBRATION_COMPLETED = booleanPreferencesKey("calibration_completed")
        val USER_GOAL           = stringPreferencesKey("user_goal")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val ACADEMY_POINTS      = intPreferencesKey("academy_points")
        val ACADEMY_STREAK      = intPreferencesKey("academy_streak")
        val LAST_QUIZ_DATE      = stringPreferencesKey("last_quiz_date")
        // User profile keys
        val USER_GENDER         = stringPreferencesKey("user_gender")
        val USER_BIRTH_YEAR     = intPreferencesKey("user_birth_year")
        val USER_PROFILE_ANALYSIS = stringPreferencesKey("user_profile_analysis")
        val PROFILE_COMPLETED   = booleanPreferencesKey("profile_completed")
    }

    val operatorName: Flow<String>  = context.dataStore.data.map { it[OPERATOR_NAME]  ?: "Sovereign_Operator" }
    val neuralRole: Flow<String>    = context.dataStore.data.map { it[NEURAL_ROLE]    ?: "Sovereign Node v5" }
    val geminiApiKey: Flow<String> = context.dataStore.data.map {
        // A Keystore key can be unavailable after a device restore or a secure-lock
        // reset. Treat that state as "not configured" instead of crashing every
        // collector of the settings flow; the user can enter the key again.
        runCatching { SovereigntyCipher.decryptSecret(it[GEMINI_API_KEY]) }
            .getOrDefault("")
    }
    val geminiSelectedModel: Flow<String> = context.dataStore.data.map { it[GEMINI_SELECTED_MODEL] ?: "" }
    val geminiModelFreeVerified: Flow<Boolean> = context.dataStore.data.map { it[GEMINI_MODEL_FREE_VERIFIED] ?: false }
    val geminiVerifiedAtMillis: Flow<Long> = context.dataStore.data.map { it[GEMINI_VERIFIED_AT_MS] ?: 0L }
    val projectName: Flow<String>   = context.dataStore.data.map { it[PROJECT_NAME]   ?: "" }
    val projectId: Flow<String>     = context.dataStore.data.map { it[PROJECT_ID]     ?: "" }
    val projectNumber: Flow<String> = context.dataStore.data.map { it[PROJECT_NUMBER] ?: "" }
    val isArabic: Flow<Boolean>     = context.dataStore.data.map { it[IS_ARABIC]      ?: true }
    val stealthMode: Flow<Boolean>  = context.dataStore.data.map { it[STEALTH_MODE]   ?: false }
    val lockAppOnLaunch: Flow<Boolean> = context.dataStore.data.map { it[LOCK_APP_ON_LAUNCH] ?: false }

    val appPinSettings: Flow<AppPinSettingsSnapshot> = context.dataStore.data.map { preferences ->
        val hasCredential = !preferences[APP_PIN_CREDENTIAL].isNullOrBlank()
        AppPinSettingsSnapshot(
            hasCredential = hasCredential,
            enabled = hasCredential && (preferences[APP_PIN_ENABLED] ?: false),
            failedAttempts = preferences[APP_PIN_FAILED_ATTEMPTS] ?: 0,
            lockoutUntilMillis = preferences[APP_PIN_LOCKOUT_UNTIL] ?: 0L
        )
    }
    val cyberScore: Flow<Int>       = context.dataStore.data.map { it[CYBER_SCORE]    ?: 0 }
    val userLevel: Flow<String>     = context.dataStore.data.map { it[USER_LEVEL]     ?: "Beginner" }
    val userInterests: Flow<Set<String>> = context.dataStore.data.map { it[USER_INTERESTS] ?: emptySet() }
    val calibrationCompleted: Flow<Boolean> = context.dataStore.data.map { it[CALIBRATION_COMPLETED] ?: false }
    val userGoal: Flow<String>      = context.dataStore.data.map { it[USER_GOAL]      ?: "" }
    val onboardingCompleted: Flow<Boolean>  = context.dataStore.data.map { it[ONBOARDING_COMPLETED] ?: false }
    val academyPoints: Flow<Int>    = context.dataStore.data.map { it[ACADEMY_POINTS] ?: 0 }
    val academyStreak: Flow<Int>    = context.dataStore.data.map { it[ACADEMY_STREAK] ?: 0 }
    val lastQuizDate: Flow<String>  = context.dataStore.data.map { it[LAST_QUIZ_DATE] ?: "" }
    // User profile flows
    val userGender: Flow<String>    = context.dataStore.data.map { it[USER_GENDER]   ?: "" }
    val userBirthYear: Flow<Int>    = context.dataStore.data.map { it[USER_BIRTH_YEAR] ?: 0 }
    val userProfileAnalysis: Flow<String> = context.dataStore.data.map { it[USER_PROFILE_ANALYSIS] ?: "" }
    val profileCompleted: Flow<Boolean>   = context.dataStore.data.map { it[PROFILE_COMPLETED] ?: false }

    suspend fun clearLegacyAiSettings() {
        context.dataStore.edit { preferences ->
            preferences.remove(stringPreferencesKey("groq_api_key"))
            preferences.remove(booleanPreferencesKey("neural_proxy"))
        }
    }

    suspend fun saveOperatorName(name: String) { context.dataStore.edit { it[OPERATOR_NAME] = name } }
    suspend fun saveNeuralRole(role: String)   { context.dataStore.edit { it[NEURAL_ROLE]   = role } }
     suspend fun saveGeminiApiKey(key: String) {
        context.dataStore.edit { it[GEMINI_API_KEY] = SovereigntyCipher.encryptSecret(key) }
    }

    suspend fun saveVerifiedGeminiConfig(
        apiKey: String,
        modelId: String,
        freeTierVerified: Boolean,
        verifiedAtMillis: Long
    ) {
        context.dataStore.edit { prefs ->
            prefs[GEMINI_API_KEY] = SovereigntyCipher.encryptSecret(apiKey)
            prefs[GEMINI_SELECTED_MODEL] = modelId
            prefs[GEMINI_MODEL_FREE_VERIFIED] = freeTierVerified
            prefs[GEMINI_VERIFIED_AT_MS] = verifiedAtMillis
        }
    }

    suspend fun saveVerifiedGeminiModelMeta(
        modelId: String,
        freeTierVerified: Boolean,
        verifiedAtMillis: Long
    ) {
        context.dataStore.edit { prefs ->
            prefs[GEMINI_SELECTED_MODEL] = modelId
            prefs[GEMINI_MODEL_FREE_VERIFIED] = freeTierVerified
            prefs[GEMINI_VERIFIED_AT_MS] = verifiedAtMillis
        }
    }

    suspend fun clearGeminiConfig() {
        context.dataStore.edit { prefs ->
            prefs.remove(GEMINI_API_KEY)
            prefs.remove(GEMINI_SELECTED_MODEL)
            prefs.remove(GEMINI_MODEL_FREE_VERIFIED)
            prefs.remove(GEMINI_VERIFIED_AT_MS)
        }
    }

    /** Encrypts a legacy plaintext API key once, without interrupting existing readers. */
    suspend fun migrateLegacyGeminiApiKey() {
        context.dataStore.edit { preferences ->
            val stored = preferences[GEMINI_API_KEY].orEmpty()
            if (stored.isNotBlank() && !SovereigntyCipher.isSecretEncrypted(stored)) {
                preferences[GEMINI_API_KEY] = SovereigntyCipher.encryptSecret(stored)
            }
        }
    }
    suspend fun saveProjectName(name: String)  { context.dataStore.edit { it[PROJECT_NAME]   = name } }
    suspend fun saveProjectId(id: String)      { context.dataStore.edit { it[PROJECT_ID]     = id } }
    suspend fun saveProjectNumber(n: String)   { context.dataStore.edit { it[PROJECT_NUMBER] = n } }
    suspend fun saveIsArabic(v: Boolean)       { context.dataStore.edit { it[IS_ARABIC]      = v } }
    suspend fun saveStealthMode(v: Boolean)    { context.dataStore.edit { it[STEALTH_MODE]   = v } }
    suspend fun saveLockAppOnLaunch(v: Boolean) { context.dataStore.edit { it[LOCK_APP_ON_LAUNCH] = v } }

    /** Saves only an encrypted, salted verifier; enabling is committed atomically with it. */
    suspend fun enableAppPin(pin: String) {
        val encryptedRecord = com.example.data.database.AppPinSecurity.createEncryptedRecord(pin)
        val writeStarted = SystemClock.elapsedRealtimeNanos()
        try {
            context.dataStore.edit { preferences ->
                preferences[APP_PIN_CREDENTIAL] = encryptedRecord
                preferences[APP_PIN_ENABLED] = true
                preferences[APP_PIN_FAILED_ATTEMPTS] = 0
                preferences[APP_PIN_LOCKOUT_UNTIL] = 0L
            }
        } finally {
            logAppPinTiming("datastore_enable_write_ms", writeStarted)
        }
    }

    suspend fun disableAppPin() {
        val writeStarted = SystemClock.elapsedRealtimeNanos()
        try {
            context.dataStore.edit { preferences ->
                preferences.remove(APP_PIN_CREDENTIAL)
                preferences[APP_PIN_ENABLED] = false
                preferences[APP_PIN_FAILED_ATTEMPTS] = 0
                preferences[APP_PIN_LOCKOUT_UNTIL] = 0L
            }
        } finally {
            logAppPinTiming("datastore_disable_write_ms", writeStarted)
        }
    }

    /** Counts failed attempts atomically and applies a persisted 30-second cooldown after five failures. */
    suspend fun verifyAppPin(pin: String): Boolean {
        var verified = false
        val now = System.currentTimeMillis()
        val transactionStarted = SystemClock.elapsedRealtimeNanos()
        try {
            context.dataStore.edit { preferences ->
            val lockoutUntil = preferences[APP_PIN_LOCKOUT_UNTIL] ?: 0L
            if (lockoutUntil > now) return@edit

            if (lockoutUntil != 0L) {
                preferences[APP_PIN_FAILED_ATTEMPTS] = 0
                preferences[APP_PIN_LOCKOUT_UNTIL] = 0L
            }

            val encryptedRecord = preferences[APP_PIN_CREDENTIAL].orEmpty()
            if (encryptedRecord.isBlank()) return@edit

            verified = com.example.data.database.AppPinSecurity.verify(pin, encryptedRecord)
            if (verified) {
                preferences[APP_PIN_FAILED_ATTEMPTS] = 0
                preferences[APP_PIN_LOCKOUT_UNTIL] = 0L
            } else {
                val attempts = (preferences[APP_PIN_FAILED_ATTEMPTS] ?: 0) + 1
                if (attempts >= 5) {
                    preferences[APP_PIN_FAILED_ATTEMPTS] = 5
                    preferences[APP_PIN_LOCKOUT_UNTIL] = now + 30_000L
                } else {
                    preferences[APP_PIN_FAILED_ATTEMPTS] = attempts
                }
            }
            }
        } finally {
            logAppPinTiming("datastore_verify_transaction_ms", transactionStarted)
        }
        return verified
    }
    suspend fun saveCyberScore(score: Int)     { context.dataStore.edit { it[CYBER_SCORE]    = score } }
    
    /** Atomic score increment; avoids lost updates from concurrent feature actions. */
    suspend fun addCyberScore(points: Int) {
        context.dataStore.edit { preferences ->
            preferences[CYBER_SCORE] = (preferences[CYBER_SCORE] ?: 0) + points
        }
    }
    suspend fun saveUserLevel(level: String)   { context.dataStore.edit { it[USER_LEVEL]     = level } }
    suspend fun saveUserInterests(s: Set<String>) { context.dataStore.edit { it[USER_INTERESTS] = s } }
    suspend fun saveCalibrationCompleted(v: Boolean) { context.dataStore.edit { it[CALIBRATION_COMPLETED] = v } }
    suspend fun saveUserGoal(goal: String)     { context.dataStore.edit { it[USER_GOAL]      = goal } }
    suspend fun saveUserGender(gender: String) { context.dataStore.edit { it[USER_GENDER]    = gender } }
    suspend fun saveUserBirthYear(year: Int)   { context.dataStore.edit { it[USER_BIRTH_YEAR] = year } }
    suspend fun saveUserProfileAnalysis(analysis: String) { context.dataStore.edit { it[USER_PROFILE_ANALYSIS] = analysis } }
    suspend fun setProfileCompleted()          { context.dataStore.edit { it[PROFILE_COMPLETED] = true } }

    suspend fun setOnboardingCompleted() { context.dataStore.edit { it[ONBOARDING_COMPLETED] = true } }

    suspend fun addAcademyPoints(pts: Int) {
        context.dataStore.edit { prefs ->
            prefs[ACADEMY_POINTS] = (prefs[ACADEMY_POINTS] ?: 0) + pts
        }
    }

    suspend fun updateAcademyStreak() {
        val today = LocalDate.now()
        val todayKey = today.toString()
        val yesterdayKey = today.minusDays(1).toString()
        context.dataStore.edit { prefs ->
            val lastDate = prefs[LAST_QUIZ_DATE] ?: ""
            val current = prefs[ACADEMY_STREAK] ?: 0
            prefs[LAST_QUIZ_DATE] = todayKey
            prefs[ACADEMY_STREAK] = when {
                lastDate == todayKey -> current
                lastDate == yesterdayKey -> current + 1
                else -> 1
            }
        }
    }
}
